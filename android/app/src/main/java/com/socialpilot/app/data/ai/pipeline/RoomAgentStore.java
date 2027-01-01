package com.socialpilot.app.data.ai.pipeline;

import androidx.room.RoomDatabase;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.CheckpointPolicy;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.StageResult;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.logging.Logger;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * The Room transaction executor serializes snapshot writes outside the pipeline lock. Readers,
 * recovery, deletion and disconnect run on I/O workers. A queued save is not a durability receipt.
 * This adapter requires an explicit Schema binding. It never creates or upgrades tables itself.
 */
public final class RoomAgentStore implements CheckpointStore {
    // Leave headroom for the other columns and the platform cursor window. Never truncate a retry input.
    private static final int MAX_PAYLOAD_BYTES = 512 * 1024;
    private static final long RETIRED_MARKER_MILLIS = 30L * 86_400_000;
    private static final Logger LOG = Logger.getLogger(RoomAgentStore.class.getName());
    private final RoomDatabase db;
    private final AgentDao dao;
    private final Executor writer;
    private final String owner;
    private final BudgetLedger ledger;
    private final long briefRevision;
    private final Map<String, String> parents;
    private final String topic;
    private final PipelineInput input;

    public static RoomAgentStore bind(RoomDatabase db, BudgetLedger ledger) {
        if (!(db instanceof AgentDao.Schema)) return null;
        return new RoomAgentStore(db, ledger, UUID.randomUUID().toString(), 0, Collections.emptyMap(), null, null);
    }

    private RoomAgentStore(RoomDatabase db, BudgetLedger ledger, String owner, long briefRevision,
                           Map<String, String> parents, String topic, PipelineInput input) {
        this.input = input;
        this.db = db;
        this.dao = ((AgentDao.Schema) db).agentDao();
        this.writer = db.getTransactionExecutor();
        this.ledger = ledger;
        this.owner = owner;
        this.briefRevision = briefRevision;
        this.parents = new HashMap<>(parents);
        this.topic = topic != null && topic.length() > 4096 ? null : AgentText.display(topic);
    }

    /** Freeze the editor parents when the user starts the session, never on a late callback. */
    public RoomAgentStore forBrief(long revision, Map<String, String> parents, String topic) {
        return new RoomAgentStore(db, ledger, owner, revision, parents, topic, null);
    }

    public RoomAgentStore forInput(long revision, Map<String, String> parents, PipelineInput input) {
        return new RoomAgentStore(db, ledger, owner, revision, parents, input.topic, input);
    }

    @Override public CheckpointPolicy.Write save(PipelineSnapshot snapshot) {
        if (snapshot.branches.isEmpty()) return CheckpointPolicy.Write.INVALIDATED;
        writer.execute(() -> {
            try {
                db.runInTransaction(() -> write(snapshot));
            } catch (RuntimeException failed) {
                LOG.warning("Unable to persist an agent checkpoint");
            }
        });
        return CheckpointPolicy.Write.ACCEPTED;
    }

    private void write(PipelineSnapshot snapshot) {
        AgentDao.Session row = dao.session(snapshot.sessionId);
        if (row != null && (row.payload == null || !owner.equals(row.owner)
                || !snapshot.briefId.equals(row.briefId) || row.briefRevision != briefRevision)) return;
        if (CheckpointPolicy.check(decode(row), snapshot) != CheckpointPolicy.Write.ACCEPTED) return;
        PipelineSnapshot kept = snapshot;
        for (ChannelBranch branch : snapshot.branches) {
            Long through = dao.through(branch.target.channelId);
            if ((through != null && branch.target.connectionRevision <= through) || !owned(branch)) {
                kept = CheckpointPolicy.withoutChannel(kept, branch.target.channelId);
                if (kept == null) return;
            }
        }
        if (row == null) {
            row = new AgentDao.Session();
            row.sessionId = kept.sessionId;
            row.briefId = kept.briefId;
            row.briefRevision = briefRevision;
            row.topic = topic;
            row.owner = owner;
            row.parents = "{}";
            try {
                JSONObject ids = new JSONObject();
                for (ChannelBranch branch : kept.branches) {
                    String id = branch.target.channelId;
                    ids.put(id, parents.get(id) == null ? JSONObject.NULL : parents.get(id));
                }
                row.parents = ids.toString();
            } catch (JSONException malformed) {
                throw new IllegalArgumentException("Invalid parent map");
            }
        }
        store(row, kept);
    }

    /** Runs in the write transaction, so a disconnect cannot commit between this check and the write. */
    private boolean owned(ChannelBranch branch) {
        return ((AgentDao.Schema) db).ownsAgentRevision(branch.target.channelId, branch.target.connectionRevision);
    }

    private void store(AgentDao.Session row, PipelineSnapshot snapshot) {
        String payload = CheckpointCodec.encode(snapshot);
        // Never silently resume using a modified prompt or an incomplete unsafe payload.
        if (payload.length() > MAX_PAYLOAD_BYTES || payload.getBytes(StandardCharsets.UTF_8).length > MAX_PAYLOAD_BYTES
                || AgentText.sensitive(payload.replace("\\/", "/"))) {
            erase(snapshot.sessionId);
            return;
        }
        row.payload = payload;
        row.updatedAt = System.currentTimeMillis();
        dao.put(row);
        for (ChannelBranch branch : snapshot.branches) {
            for (StageResult result : branch.stages) {
                if (result.attempt <= 0) continue;
                AgentDao.Step step = new AgentDao.Step();
                step.sessionId = row.sessionId;
                step.channelId = branch.target.channelId;
                step.connectionRevision = branch.target.connectionRevision;
                step.stepId = result.stage.stepId;
                step.attempt = result.attempt;
                step.requestId = result.requestId;
                step.status = result.status.name();
                step.reason = result.error == null ? result.rejection : result.error.code.name();
                step.startedAt = result.startedAtMillis;
                step.finishedAt = result.finishedAtMillis;
                boolean changed = dao.record(step) != -1 || dao.advance(step.sessionId, step.channelId,
                        step.stepId, step.attempt, step.requestId, step.status, step.reason, step.finishedAt) == 1;
                if (changed && result.status != StageResult.Status.RUNNING) {
                    AgentDao.Content content = new AgentDao.Content();
                    content.sessionId = step.sessionId;
                    content.channelId = step.channelId;
                    content.stepId = step.stepId;
                    content.attempt = step.attempt;
                    content.input = displayInput(snapshot, branch, result.stage);
                    content.output = bounded(result.text);
                    dao.putContent(content);
                }
            }
        }
    }

    private static String bounded(String text) {
        return text == null || text.length() > 8192 ? null : AgentText.display(text);
    }

    // Project only user data and the stage dependency. Never persist system instructions.
    private String displayInput(PipelineSnapshot snapshot, ChannelBranch branch, PipelineStage stage) {
        if (input == null || !input.briefId.equals(snapshot.briefId)
                || !input.briefFingerprint.equals(snapshot.briefFingerprint)) return null;
        boolean matched = false;
        for (var target : input.targets) {
            if (target.channelId.equals(branch.target.channelId)
                    && target.connectionRevision == branch.target.connectionRevision
                    && target.platform == branch.target.platform) matched = true;
        }
        if (!matched || stage == PipelineStage.PACKAGE) return null;
        if (stage == PipelineStage.IMAGE) return bounded(branch.stage(PipelineStage.IMAGE_PROMPT).text);
        StringBuilder user = new StringBuilder(input.topic).append("\n").append(input.goal)
                .append("\n").append(input.audience).append("\n").append(input.tone)
                .append("\n").append(input.language);
        for (var source : input.sources) user.append("\n").append(source.value);
        if (stage == PipelineStage.DRAFT) user.append("\n").append(branch.stage(PipelineStage.OUTLINE).text);
        if (stage == PipelineStage.RULE_CHECK || stage == PipelineStage.IMAGE_PROMPT)
            user.append("\n").append(branch.stage(PipelineStage.DRAFT).text);
        return bounded(user.toString());
    }

    public static String versionId(String sessionId, String channelId) {
        return UUID.nameUUIDFromBytes((sessionId + "\n" + channelId)
                .getBytes(StandardCharsets.UTF_8)).toString();
    }

    @Override public PipelineSnapshot claimRecovery(PipelineInput input, PipelineSnapshot expected, long now) {
        return db.runInTransaction(() -> {
            AgentDao.Session row = dao.session(expected.sessionId);
            PipelineSnapshot stored = decode(row);
            if (stored == null || stored.revision != expected.revision || owner.equals(row.owner)
                    || row.briefRevision != briefRevision || !parentsMatch(row, stored)) {
                throw new IllegalArgumentException("Missing, active or stale session");
            }
            for (ChannelBranch branch : stored.branches) {
                if (!owned(branch)) throw new IllegalArgumentException("Channel connection has changed");
            }
            PipelineSnapshot recovered = CheckpointPolicy.recoverFor(input, stored, now);
            row.owner = owner;
            store(row, recovered);
            return recovered;
        });
    }

    private boolean parentsMatch(AgentDao.Session row, PipelineSnapshot snapshot) {
        try {
            JSONObject ids = new JSONObject(row.parents);
            for (ChannelBranch branch : snapshot.branches) {
                String id = branch.target.channelId;
                if (!ids.has(id) || !parents.containsKey(id)) return false;
                String original = ids.isNull(id) ? null : ids.getString(id);
                if (!Objects.equals(parents.get(id), original)
                        && !(branch.status == ChannelBranch.Status.COMPLETE
                        && versionId(row.sessionId, id).equals(parents.get(id)))) return false;
            }
            return true;
        } catch (JSONException malformed) {
            return false;
        }
    }

    /** Choose only the latest run for this brief. Never search backwards for a stale paid task. */
    public PipelineSnapshot interrupted(PipelineInput input, String expectedId) {
        return db.runInTransaction(() -> {
            List<String> ids = dao.ids(input.briefId);
            if (ids.isEmpty() || (expectedId != null && !expectedId.equals(ids.get(0)))) return null;
            AgentDao.Session row = dao.session(ids.get(0));
            PipelineSnapshot latest = decode(row);
            if (latest == null || owner.equals(row.owner) || row.briefRevision != briefRevision
                    || !parentsMatch(row, latest) || CheckpointPolicy.mismatch(input, latest) != null) return null;
            for (ChannelBranch branch : latest.branches) {
                if (branch.status == ChannelBranch.Status.RUNNING || branch.status == ChannelBranch.Status.INTERRUPTED
                        || expectedId != null) return latest;
            }
            return null;
        });
    }

    private static PipelineSnapshot decode(AgentDao.Session row) {
        return row == null || row.payload == null ? null : CheckpointCodec.decode(row.sessionId, row.payload);
    }

    @Override public PipelineSnapshot load(String id) {
        return decode(dao.session(id));
    }

    @Override public List<PipelineSnapshot> all() {
        List<PipelineSnapshot> result = new ArrayList<>();
        for (AgentDao.Session row : dao.active()) result.add(decode(row));
        return result;
    }

    public List<String> sessions(String briefId) {
        return dao.ids(briefId);
    }

    public static final class History {
        public final PipelineSnapshot snapshot;
        public final String topic;
        public final List<AgentDao.Step> steps;
        public final Map<String, UsageRecord> charges = new HashMap<>();

        private History(AgentDao.Session row, List<AgentDao.Step> steps) {
            snapshot = decode(row);
            topic = row.topic;
            this.steps = steps;
        }
    }

    public History history(String id) {
        History history = db.runInTransaction(() -> {
            AgentDao.Session row = dao.session(id);
            if (row == null || row.payload == null) return null;
            List<AgentDao.Step> steps = dao.steps(id);
            for (AgentDao.Step step : steps) {
                step.content = dao.content(id, step.channelId, step.stepId, step.attempt);
            }
            return new History(row, steps);
        });
        if (history != null && ledger != null) {
            for (AgentDao.Step step : history.steps) {
                if (step.requestId == null) continue;
                UsageRecord charge = ledger.usageForStep(step.requestId, id, step.channelId,
                        step.connectionRevision, step.stepId);
                if (charge != null) history.charges.put(step.requestId, charge);
            }
        }
        return history;
    }

    @Override public void forgetChannel(String channelId, long through) {
        forgetChannel(channelId, through, null);
    }

    /**
     * The first disconnect fixes the retention period; reconnecting never extends it. Without a
     * trusted UTC reading pass null: the revision is still retired at once and the marker stays.
     */
    public void forgetChannel(String channelId, long through, Instant trustedDisconnect) {
        if (channelId == null || channelId.trim().isEmpty() || through <= 0) {
            throw new IllegalArgumentException("Invalid retirement scope");
        }
        db.runInTransaction(() -> {
            AgentDao.Retirement previous = dao.retired(channelId);
            if (previous != null && previous.throughRevision >= through) return;
            AgentDao.Retirement marker = new AgentDao.Retirement();
            marker.channelId = channelId;
            marker.throughRevision = through;
            // A later reading cannot reconstruct an unknown first disconnect time.
            marker.firstDisconnectUtcMs = previous != null ? previous.firstDisconnectUtcMs
                    : trustedDisconnect == null ? null : Long.valueOf(trustedDisconnect.toEpochMilli());
            dao.retire(marker);
            dao.clearThrough(channelId, through);
            for (AgentDao.Session row : dao.active()) {
                PipelineSnapshot stored = decode(row);
                ChannelBranch branch = stored.branch(channelId);
                if (branch == null || branch.target.connectionRevision > through) continue;
                PipelineSnapshot kept = CheckpointPolicy.withoutChannel(stored, channelId);
                if (kept == null) erase(row.sessionId);
                else {
                    try {
                        JSONObject ids = new JSONObject(row.parents);
                        ids.remove(channelId);
                        row.parents = ids.toString();
                    } catch (JSONException invalid) {
                        throw new IllegalArgumentException("Invalid checkpoint parents");
                    }
                    row.payload = CheckpointCodec.encode(kept);
                    dao.put(row);
                }
            }
        });
    }

    /** False while no marker can ever expire, so cleanup need not ask for the time. */
    public boolean hasTimedRetirement() { return dao.hasTimedRetirement(); }

    /** Removes markers 30 days after the first disconnect. Needs trusted UTC, never the device clock. */
    public int pruneRetired(Instant trustedNow) {
        long cutoff = Objects.requireNonNull(trustedNow).toEpochMilli() - RETIRED_MARKER_MILLIS;
        return db.runInTransaction(() -> dao.pruneRetired(cutoff));
    }

    private void erase(String sessionId) {
        AgentDao.Session tombstone = new AgentDao.Session();
        tombstone.sessionId = sessionId;
        dao.put(tombstone);
        dao.clear(sessionId);
    }

    @Override public void delete(String sessionId) {
        db.runInTransaction(() -> erase(sessionId));
    }
}
