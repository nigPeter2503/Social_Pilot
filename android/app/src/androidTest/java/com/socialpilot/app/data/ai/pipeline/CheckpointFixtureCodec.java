package com.socialpilot.app.data.ai.pipeline;

import com.socialpilot.app.domain.agent.PipelineSnapshot;

/** Runs the existing format-1 compatibility fixtures through the app codec. */
final class CheckpointFixtureCodec {
    private CheckpointFixtureCodec() {}

    static String encode(PipelineSnapshot snapshot) {
        return CheckpointCodec.encode(snapshot);
    }

    static PipelineSnapshot decode(String sessionId, String payload) {
        return CheckpointCodec.decode(sessionId, payload);
    }
}
