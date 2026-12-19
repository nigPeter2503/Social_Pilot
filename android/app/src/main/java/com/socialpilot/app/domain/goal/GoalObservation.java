package com.socialpilot.app.domain.goal;
import java.util.*;

/** Generation guard for a future observeProgress port; no runtime store or scheduler. */
public final class GoalObservation {
    public static final class Ticket {
        private final long generation;
        private final GoalDefinition goal;
        Ticket(long generation, GoalDefinition goal) { this.generation = generation; this.goal = goal; }
    }
    private long generation;
    private GoalDefinition selected;
    private GoalCalculator.Progress value;
    public synchronized Ticket select(GoalDefinition goal) { selected = goal; value = null; return new Ticket(++generation, goal); }
    public synchronized void cancel() { generation++; selected = null; value = null; }
    public synchronized boolean deliver(Ticket ticket, GoalDefinition current, GoalCalculator.Progress result) {
        if (selected == null || ticket.generation != generation || !selected.sameRevision(ticket.goal)
                || !selected.sameRevision(current) || result == null || !selected.sameRevision(result.goal)) return false;
        value = result; return true;
    }
    /** Maps only the currently delivered generation; cancel/select immediately remove its read value. */
    public synchronized GoalReadEnvelope.Result envelope(GoalReadEnvelope.Metadata metadata,
            Map<String, GoalReadEnvelope.Source> sources) {
        return GoalReadEnvelope.map(value, metadata, sources);
    }
    public synchronized GoalCalculator.Progress value() { return value; }
}
