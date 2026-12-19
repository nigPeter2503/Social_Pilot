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
    /** A result paired with the exact request used to calculate it, including unavailable results. */
    public static final class Calculation {
        private final Request request;
        private final GoalReadEnvelope.Result result;

        private Calculation(Request request,GoalReadEnvelope.Result result) {
            this.request=request;
            this.result=result;
        }

        public GoalReadEnvelope.Result result(){return result;}
    }
    private final SqlGoalStore store;private final Producer producer;
    private long generation;private String selected;
    private GoalReadEnvelope.Result value=new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.NO_PROGRESS);
    public PersistedGoalReader(SqlGoalStore store,Producer producer){this.store=Objects.requireNonNull(store);this.producer=Objects.requireNonNull(producer);}
    public synchronized void select(String goalId){generation++;selected=goalId;value=new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.NO_PROGRESS);}
    /** Run on IO. Request generation is checked again when delivering. */
    public Request prepare(){
        final String goalId;final long operation;synchronized(this){goalId=selected;operation=++generation;}
        if(goalId==null)return null;GoalDefinition goal=store.current(goalId);if(goal==null)return null;
        Sources sources=producer.read(goal);return sources==null?null:new Request(operation,goal,sources);
    }
    public Calculation calculate(Request request,String currentScope,long currentRevision,long now){
        if(request==null)return new Calculation(null,new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.MISSING_METADATA));
        var sources=request.sources();var progress=GoalCalculator.calculate(request.goal(),currentScope,currentRevision,sources.baselines(),sources.observations(),now);
        return new Calculation(request,GoalReadEnvelope.map(progress,sources.metadata(),sources.provenance()));
    }
    /** Recheck persisted goal and scope authority before accepting a sync result. */
    public synchronized boolean deliver(Request request,Calculation calculation){
        if(request==null||calculation==null||calculation.request!=request
                ||request.generation()!=generation||!Objects.equals(selected,request.goal().goalId))return false;
        var result=calculation.result();
        GoalDefinition current=store.current(selected);if(current==null||!current.sameRevision(request.goal()))return false;
        if(result.value()!=null&&(!Objects.equals(result.value().metadata.goalId(),current.goalId)||result.value().metadata.revision()!=current.revision))return false;
        if(result.value()!=null){
            try{
                String query=queryKey(request),set=sourceSetHash(request);if(query==null||set==null)return false;
                Map<String,List<String>> roles=new LinkedHashMap<>();
                roles.put("BASELINE",ids(result.value().baselineSources));roles.put("ACTUAL",ids(result.value().actualSources));
                if(!store.cacheProgress(current,query,set,result,roles))return false;
                if(store.current(selected)==null)return false;
            }catch(RuntimeException unavailable){return false;}
        }
        value=result;return true;
    }
    /** Restore the exact source-set AS-OF result after guarded prepare; calculatedAt stays historical.
     * Consumers must revalidate time/quality with calculate before treating completion as current. */
    public synchronized boolean restore(Request request){
        if(request==null||request.generation()!=generation||!Objects.equals(selected,request.goal().goalId))return false;
        GoalDefinition current=store.current(selected);if(current==null||!current.sameRevision(request.goal()))return false;
        String query=queryKey(request),set=sourceSetHash(request);if(query==null||set==null)return false;
        try{String payload=store.cached(current,query,set);if(payload==null)return false;
            var restored=new com.google.gson.Gson().fromJson(payload,GoalReadEnvelope.Result.class);
            if(restored==null||restored.value()==null||!GoalReadEnvelope.CONTRACT.equals(restored.value().contractVersion)||!request.sources().metadata().equals(restored.value().metadata)||store.current(selected)==null)return false;
            value=restored;return true;
        }catch(RuntimeException invalid){return false;}
    }
    private static List<String> ids(List<GoalReadEnvelope.Source> sources){List<String> ids=new ArrayList<>();for(var s:sources)ids.add(s.sample().id);return ids;}
    public static String queryKey(Request request){return request==null||request.sources()==null||request.sources().metadata()==null?null:new com.google.gson.Gson().toJson(request.goal());}
    /** This is cache identity, never a substitute for source authority. Missing metadata yields no key. */
    public static String sourceSetHash(Request request){
        if(request==null||request.sources()==null||request.sources().metadata()==null)return null;
        var gson=new com.google.gson.Gson();List<String> rows=new ArrayList<>();
        for(var entry:request.sources().provenance().entrySet()){
            var source=entry.getValue();if(source==null||source.sample()==null||source.scope()==null||source.sourceRef()==null||source.snapshotId()==null||source.collectionId()==null)return null;
            rows.add(entry.getKey()+"\n"+gson.toJson(source));
        }
        Collections.sort(rows);List<String> actuals=new ArrayList<>();for(var sample:request.sources().observations())actuals.add(gson.toJson(sample));Collections.sort(actuals);
        Map<String,GoalSample> baselines=new TreeMap<>(request.sources().baselines());
        String canonical=gson.toJson(Arrays.asList(request.sources().metadata(),baselines,actuals,rows));
        try{return okio.ByteString.of(java.security.MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(java.nio.charset.StandardCharsets.UTF_8))).hex();}catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    public synchronized GoalReadEnvelope.Result value(){return value;}
    public synchronized void cancel(){generation++;selected=null;value=new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.NO_PROGRESS);}
}
