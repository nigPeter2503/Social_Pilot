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
    record SavedGoal(String goalId, long revision, GoalDefinition.Kind kind, java.math.BigDecimal target) {}
    record Listing(boolean available, java.util.List<SavedGoal> goals, int unavailableCount) {
        public Listing { goals = java.util.List.copyOf(goals); }
        public Listing(boolean available, java.util.List<SavedGoal> goals) { this(available, goals, 0); }
    }
    default Listing list(Selection selection) { return new Listing(false, java.util.List.of()); }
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
            public Listing list(Selection selection) {
                if (selection == null || selection.channelId() == null) return new Listing(false, java.util.List.of());
                var current = access.inputs().authority().current();
                if (current == null || current.connectionRevision() != selection.connectionRevision())
                    return new Listing(false, java.util.List.of());
                var heads = access.store().currentInScope(current.scope(), current.connectionRevision());
                if (heads == null) return new Listing(false, java.util.List.of());
                var listed = new java.util.ArrayList<SavedGoal>();
                int unavailable = 0;
                for (var goal : heads) {
                    PersistedGoalReader.Sources sources;
                    try {
                        sources = access.inputs().producer().read(goal);
                    } catch (SecurityException denied) {
                        return new Listing(false, java.util.List.of());
                    } catch (RuntimeException failedRead) {
                        unavailable++;
                        continue;
                    }
                    var metadata = sources == null ? null : sources.metadata();
                    var scope = metadata == null ? null : metadata.scope();
                    // Missing producer data belongs to this goal. Known identity mismatches
                    // still invalidate the whole listing rather than hiding an authority fault.
                    if (goal.target == null || metadata != null && (
                            !goal.goalId.equals(metadata.goalId()) || goal.revision != metadata.revision())
                            || scope != null && !goal.scope.equals(scope.scopeKey())
                            || scope != null && scope.channel() != null && (
                            !selection.channelId().equals(scope.channel().channelId())
                            || selection.connectionRevision() != scope.channel().connectionRevision()))
                        return new Listing(false, java.util.List.of());
                    if (scope == null || scope.channel() == null) { unavailable++; continue; }
                    listed.add(new SavedGoal(goal.goalId, goal.revision, goal.kind, goal.target));
                }
                var after = access.inputs().authority().current();
                if (after == null || !current.scope().equals(after.scope())
                        || current.connectionRevision() != after.connectionRevision())
                    return new Listing(false, java.util.List.of());
                return new Listing(true, listed, unavailable);
            }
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
