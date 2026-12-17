package com.socialpilot.app.data.repository.goal;
import com.socialpilot.app.data.local.goal.SqlGoalStore;
import com.socialpilot.app.domain.goal.*;
import java.util.*;

/** Sync consumers call refresh after their committed source update. Missing producer proof remains unavailable. */
public final class PersistedGoalReader {
    public record Sources(GoalReadEnvelope.Metadata metadata,Map<String,GoalSample> baselines,
                          List<GoalSample> observations,Map<String,GoalReadEnvelope.Source> provenance) {
        public Sources { baselines=Collections.unmodifiableMap(new HashMap<>(baselines));observations=Collections.unmodifiableList(new ArrayList<>(observations));provenance=Collections.unmodifiableMap(new HashMap<>(provenance)); }
    }
    public interface Producer { Sources read(GoalDefinition goal); }
    public record Request(long generation,GoalDefinition goal,Sources sources) {}
    private final SqlGoalStore store;private final Producer producer;
    private long generation;private String selected;
    private GoalReadEnvelope.Result value=new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.NO_PROGRESS);
    public PersistedGoalReader(SqlGoalStore store,Producer producer){this.store=Objects.requireNonNull(store);this.producer=Objects.requireNonNull(producer);}
    public synchronized void select(String goalId){generation++;selected=goalId;value=new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.NO_PROGRESS);}
    /** Run on IO. Request generation is checked again when delivering. */
    public Request prepare(){
        final String goalId;final long operation;synchronized(this){goalId=selected;operation=generation;}
        if(goalId==null)return null;GoalDefinition goal=store.current(goalId);if(goal==null)return null;
        Sources sources=producer.read(goal);return sources==null?null:new Request(operation,goal,sources);
    }
    public GoalReadEnvelope.Result calculate(Request request,String currentScope,long currentRevision,long now){
        if(request==null)return new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.MISSING_METADATA);
        var sources=request.sources();var progress=GoalCalculator.calculate(request.goal(),currentScope,currentRevision,sources.baselines(),sources.observations(),now);
        return GoalReadEnvelope.map(progress,sources.metadata(),sources.provenance());
    }
    /** Recheck persisted goal and scope authority before accepting a sync result. */
    public synchronized boolean deliver(Request request,GoalReadEnvelope.Result result){
        if(request==null||result==null||request.generation()!=generation||!Objects.equals(selected,request.goal().goalId))return false;
        GoalDefinition current=store.current(selected);if(current==null||!current.sameRevision(request.goal()))return false;
        if(result.value()!=null&&(!Objects.equals(result.value().metadata.goalId(),current.goalId)||result.value().metadata.revision()!=current.revision))return false;
        value=result;return true;
    }
    public synchronized GoalReadEnvelope.Result value(){return value;}
    public synchronized void cancel(){generation++;selected=null;value=new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.NO_PROGRESS);}
}
