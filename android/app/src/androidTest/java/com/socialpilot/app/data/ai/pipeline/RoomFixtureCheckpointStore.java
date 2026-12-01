package com.socialpilot.app.data.ai.pipeline;

import com.socialpilot.app.data.ai.pipeline.CheckpointTestDatabase.CheckpointDao;
import com.socialpilot.app.data.ai.pipeline.CheckpointTestDatabase.RetiredRow;
import com.socialpilot.app.data.ai.pipeline.CheckpointTestDatabase.SessionRow;
import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.CheckpointPolicy;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import java.util.ArrayList;
import java.util.List;

/** Executes on the fixture worker. An app integration needs a serial I/O writer. */
final class RoomFixtureCheckpointStore implements CheckpointStore {
    private final CheckpointTestDatabase database;
    private final CheckpointDao dao;

    RoomFixtureCheckpointStore(CheckpointTestDatabase database) {
        this.database = database;
        dao = database.checkpoints();
    }

    @Override public CheckpointPolicy.Write save(PipelineSnapshot snapshot) {
        return database.runInTransaction(() -> {
            SessionRow existing = dao.session(snapshot.sessionId);
            if ((existing != null && existing.payload == null) || snapshot.branches.isEmpty()) {
                return CheckpointPolicy.Write.INVALIDATED;
            }
            CheckpointPolicy.Write outcome = CheckpointPolicy.check(decode(existing), snapshot);
            if (outcome != CheckpointPolicy.Write.ACCEPTED) return outcome;
            PipelineSnapshot kept = snapshot;
            for (ChannelBranch branch : snapshot.branches) {
                Long retired = dao.retired(branch.target.channelId);
                if (retired != null && branch.target.connectionRevision <= retired) {
                    kept = CheckpointPolicy.withoutChannel(kept, branch.target.channelId);
                    if (kept == null) return CheckpointPolicy.Write.INVALIDATED;
                }
            }
            put(kept);
            return CheckpointPolicy.Write.ACCEPTED;
        });
    }

    @Override public PipelineSnapshot claimRecovery(PipelineInput input, PipelineSnapshot expected, long now) {
        return database.runInTransaction(() -> {
            PipelineSnapshot stored = load(expected.sessionId);
            if (stored == null || stored.revision != expected.revision) {
                throw new IllegalArgumentException("checkpoint missing or stale");
            }
            PipelineSnapshot recovered = CheckpointPolicy.recoverFor(input, stored, now);
            put(recovered);
            return recovered;
        });
    }

    @Override public PipelineSnapshot load(String sessionId) {
        return decode(dao.session(sessionId));
    }

    @Override public List<PipelineSnapshot> all() {
        List<PipelineSnapshot> sessions = new ArrayList<>();
        for (SessionRow row : dao.active()) sessions.add(decode(row));
        return sessions;
    }

    @Override public void forgetChannel(String channelId, long retiredConnectionRevision) {
        if (channelId == null || channelId.trim().isEmpty() || retiredConnectionRevision <= 0) {
            throw new IllegalArgumentException("channel and positive revision required");
        }
        database.runInTransaction(() -> {
            Long previous = dao.retired(channelId);
            if (previous != null && previous >= retiredConnectionRevision) return;
            dao.putRetirement(new RetiredRow(channelId, retiredConnectionRevision));
            for (PipelineSnapshot stored : all()) {
                ChannelBranch branch = stored.branch(channelId);
                if (branch == null || branch.target.connectionRevision > retiredConnectionRevision) continue;
                PipelineSnapshot kept = CheckpointPolicy.withoutChannel(stored, channelId);
                if (kept == null) delete(stored.sessionId);
                else put(kept);
            }
        });
    }

    @Override public void delete(String sessionId) {
        dao.put(new SessionRow(sessionId, null));
    }

    private void put(PipelineSnapshot snapshot) {
        dao.put(new SessionRow(snapshot.sessionId, CheckpointFixtureCodec.encode(snapshot)));
    }

    private static PipelineSnapshot decode(SessionRow row) {
        return row == null || row.payload == null ? null : CheckpointFixtureCodec.decode(row.sessionId, row.payload);
    }
}
