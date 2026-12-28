package com.socialpilot.app.data.repository.goal;

import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.goal.*;
import java.util.Map;
import java.util.function.Consumer;

/** UI boundary: producer owns all metadata/reference IDs; the form owns count text only. */
public interface GoalFormAccess {
    record Selection(String channelId, long connectionRevision, String goalId) {}
    record Prepared(GoalDefinition metadata, Map<String, GoalSample> baselines, long previousRevision) {
        public Prepared { baselines = Map.copyOf(baselines); }
    }
    Prepared prepare(Selection selection);
    GoalRevisionEditor.Result save(Prepared prepared, String baseline, String target);
    Cancelable observe(String goalId, Consumer<GoalReadEnvelope.Result> changed);
    static GoalFormAccess unavailable() {
        return new GoalFormAccess() {
            public Prepared prepare(Selection s) { return null; }
            public GoalRevisionEditor.Result save(Prepared p, String b, String t) {
                throw new IllegalStateException("GOAL_INPUTS_UNAVAILABLE");
            }
            public Cancelable observe(String id, Consumer<GoalReadEnvelope.Result> changed) { return () -> {}; }
        };
    }
    /** Explicit production binding after schema/source release; never manufactures a baseline. */
    static GoalFormAccess bind(GoalRuntimeFactory.Access access,
            java.util.function.Function<Selection, Prepared> drafts) {
        if (access == null || !access.available() || drafts == null) return unavailable();
        return new GoalFormAccess() {
            public Prepared prepare(Selection selection) {
                if (selection == null || selection.channelId() == null || selection.connectionRevision() < 1) return null;
                Prepared prepared = drafts.apply(selection);
                return prepared != null && prepared.metadata() != null
                        && (selection.goalId() == null || selection.goalId().equals(prepared.metadata().goalId))
                        && prepared.metadata().connectionRevision == selection.connectionRevision()
                        ? prepared : null;
            }
            public GoalRevisionEditor.Result save(Prepared prepared, String baseline, String target) {
                var current = access.inputs().authority().current();
                if (current == null) throw new IllegalStateException("GOAL_AUTHORITY_UNAVAILABLE");
                return access.editor().saveRevision(new GoalRevisionEditor.Input(prepared.metadata(), baseline, target),
                        prepared.previousRevision(), current.scope(), current.connectionRevision(),
                        prepared.baselines(), current.now());
            }
            public Cancelable observe(String id, Consumer<GoalReadEnvelope.Result> changed) {
                var subscription = access.subscription();
                subscription.observeProgress(id, changed);
                return subscription;
            }
        };
    }
}
