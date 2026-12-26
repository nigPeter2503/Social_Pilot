package com.socialpilot.app.data.ai.pipeline;

import com.socialpilot.app.domain.agent.ChannelBranch;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.ImageAsset;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.agent.PipelineStage;
import com.socialpilot.app.domain.agent.RuleCheck;
import com.socialpilot.app.domain.agent.StageResult;
import com.socialpilot.app.domain.contract.ai.AiError;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Versioned checkpoint projection shared by Room and the device fixtures. The ledger owns cost and settlement. */
final class CheckpointCodec {
    private static final int FORMAT = 1;

    private CheckpointCodec() {}

    static String encode(PipelineSnapshot snapshot) {
        try {
            JSONArray branches = new JSONArray();
            for (ChannelBranch branch : snapshot.branches) {
                JSONArray stages = new JSONArray();
                for (StageResult stage : branch.stages) stages.put(encodeStage(stage));
                JSONObject row = new JSONObject()
                        .put("channelId", branch.target.channelId)
                        .put("platform", branch.target.platform.name())
                        .put("connectionRevision", branch.target.connectionRevision)
                        .put("status", branch.status.name())
                        .put("failedStage", name(branch.failedStage))
                        .put("stages", stages);
                if (branch.ruleCheck != null) row.put("ruleCheck", encodeRule(branch.ruleCheck));
                branches.put(row);
            }
            return new JSONObject().put("format", FORMAT)
                    .put("briefId", snapshot.briefId)
                    .put("briefFingerprint", snapshot.briefFingerprint)
                    .put("revision", snapshot.revision)
                    .put("branches", branches).toString();
        } catch (JSONException invalid) {
            throw new IllegalArgumentException("invalid pipeline checkpoint");
        }
    }

    static PipelineSnapshot decode(String sessionId, String payload) {
        try {
            JSONObject row = new JSONObject(payload);
            if (row.getInt("format") != FORMAT) throw new JSONException("unknown format");
            JSONArray encoded = row.getJSONArray("branches");
            List<ChannelBranch> branches = new ArrayList<>();
            for (int i = 0; i < encoded.length(); i++) branches.add(decodeBranch(encoded.getJSONObject(i)));
            List<ChannelTarget> targets = new ArrayList<>();
            for (ChannelBranch branch : branches) {
                targets.add(branch.target);
                ImageAsset image = branch.stage(PipelineStage.IMAGE).image;
                if (image != null && (!branch.target.channelId.equals(image.channelId)
                        || branch.target.connectionRevision != image.connectionRevision)) {
                    throw new JSONException("invalid image scope");
                }
            }
            if (com.socialpilot.app.domain.agent.PipelineInput.check(targets) != null
                    || row.getLong("revision") <= 0) throw new JSONException("invalid checkpoint scope");
            return new PipelineSnapshot(sessionId, row.getString("briefId"), optional(row, "briefFingerprint"),
                    row.getLong("revision"), branches);
        } catch (JSONException | IllegalArgumentException invalid) {
            throw new IllegalArgumentException("invalid pipeline checkpoint");
        }
    }

    private static JSONObject encodeStage(StageResult stage) throws JSONException {
        JSONObject row = new JSONObject().put("step", stage.stage.name()).put("status", stage.status.name())
                .put("attempt", stage.attempt).put("requestId", stage.requestId).put("text", stage.text)
                .put("rejection", stage.rejection).put("block", stage.block)
                .put("error", stage.error == null ? null : stage.error.code.name())
                .put("retryAfter", stage.error == null ? null : stage.error.retryAfterSeconds)
                .put("budgetStopped", stage.budgetStopped)
                .put("startedAt", stage.startedAtMillis).put("finishedAt", stage.finishedAtMillis);
        if (stage.stage == PipelineStage.IMAGE) {
            row.put("imageReason", stage.imageReason).put("ledgerWriteFailed", stage.ledgerWriteFailed);
            if (stage.image != null) row.put("image", encodeImage(stage.image));
        }
        return row;
    }

    private static ChannelBranch decodeBranch(JSONObject row) throws JSONException {
        ChannelTarget target = new ChannelTarget(row.getString("channelId"),
                ChannelPlatform.valueOf(row.getString("platform")), row.getLong("connectionRevision"));
        JSONArray encoded = row.getJSONArray("stages");
        PipelineStage[] expected = PipelineStage.values();
        if (encoded.length() != expected.length) throw new JSONException("invalid stage count");
        boolean includeImages = !StageResult.Status.NOT_IMPLEMENTED.name().equals(
                encoded.getJSONObject(PipelineStage.IMAGE.ordinal()).getString("status"));
        ChannelBranch initial = ChannelBranch.initial(target, includeImages);
        List<StageResult> stages = new ArrayList<>();
        for (int i = 0; i < expected.length; i++) {
            JSONObject stage = encoded.getJSONObject(i);
            if (!expected[i].name().equals(stage.getString("step"))) throw new JSONException("invalid stage order");
            stages.add(decodeStage(initial.stage(expected[i]), stage));
        }
        String failed = optional(row, "failedStage");
        JSONObject rule = row.optJSONObject("ruleCheck");
        return new ChannelBranch(target, ChannelBranch.Status.valueOf(row.getString("status")), stages,
                failed == null ? null : PipelineStage.valueOf(failed), rule == null ? null : decodeRule(rule));
    }

    private static StageResult decodeStage(StageResult result, JSONObject row) throws JSONException {
        StageResult.Status status = StageResult.Status.valueOf(row.getString("status"));
        if (status == result.status) return result;
        if (status == StageResult.Status.NOT_STARTED || status == StageResult.Status.NOT_IMPLEMENTED) {
            throw new JSONException("invalid initial status");
        }
        String requestId = optional(row, "requestId");
        StageResult active = result.running(row.getInt("attempt"), row.getLong("startedAt"))
                .accepted(requestId).streaming(row.getString("text"));
        if (status == StageResult.Status.RUNNING) return active;
        long finishedAt = row.getLong("finishedAt");
        if (status == StageResult.Status.REJECTED) {
            return active.rejected(requestId, row.getString("rejection"), optional(row, "block"), finishedAt);
        }
        if (status == StageResult.Status.INTERRUPTED) return active.interrupted(finishedAt);
        String code = optional(row, "error");
        Long retryAfter = row.isNull("retryAfter") ? null : row.getLong("retryAfter");
        AiError error = code == null ? null : new AiError(AiError.Code.valueOf(code), retryAfter);
        if (result.stage == PipelineStage.IMAGE) {
            JSONObject image = row.optJSONObject("image");
            return active.imageFinished(status, requestId, image == null ? null : decodeImage(image),
                    optional(row, "imageReason"), error, null, null, row.getBoolean("budgetStopped"),
                    row.optBoolean("ledgerWriteFailed"), finishedAt);
        }
        return active.finished(status, requestId, active.text, error, null, row.getBoolean("budgetStopped"), finishedAt);
    }

    private static JSONObject encodeImage(ImageAsset image) throws JSONException {
        return new JSONObject().put("channelId", image.channelId).put("connectionRevision", image.connectionRevision)
                .put("kind", image.kind.name()).put("ref", image.ref).put("mimeType", image.mimeType)
                .put("widthPx", image.widthPx).put("heightPx", image.heightPx).put("byteSize", image.byteSize)
                .put("sha256", image.sha256).put("specVerified", image.specVerified).put("requestId", image.requestId)
                .put("templateId", image.templateId).put("fallbackReason", image.fallbackReason);
    }

    private static ImageAsset decodeImage(JSONObject image) throws JSONException {
        return new ImageAsset(image.getString("channelId"), image.getLong("connectionRevision"),
                ImageAsset.Kind.valueOf(image.getString("kind")), image.getString("ref"), image.getString("mimeType"),
                image.getInt("widthPx"), image.getInt("heightPx"), image.getLong("byteSize"), image.getString("sha256"),
                image.getBoolean("specVerified"), optional(image, "requestId"), optional(image, "templateId"),
                optional(image, "fallbackReason"));
    }

    private static JSONObject encodeRule(RuleCheck rule) throws JSONException {
        JSONArray local = new JSONArray();
        for (RuleCheck.LocalIssue issue : rule.localIssues) local.put(issue.name());
        return new JSONObject().put("verdict", rule.verdict.name()).put("localIssues", local)
                .put("modelIssues", new JSONArray(rule.modelIssues)).put("unknownLinks", new JSONArray(rule.unknownLinks));
    }

    private static RuleCheck decodeRule(JSONObject rule) throws JSONException {
        List<RuleCheck.LocalIssue> local = new ArrayList<>();
        for (String issue : strings(rule.getJSONArray("localIssues"))) local.add(RuleCheck.LocalIssue.valueOf(issue));
        return RuleCheck.fromCheckpoint(RuleCheck.Verdict.valueOf(rule.getString("verdict")),
                strings(rule.getJSONArray("modelIssues")), local, strings(rule.getJSONArray("unknownLinks")));
    }

    private static List<String> strings(JSONArray array) throws JSONException {
        List<String> result = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) result.add(array.getString(i));
        return result;
    }

    private static String optional(JSONObject row, String key) throws JSONException {
        return row.isNull(key) ? null : row.getString(key);
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }
}
