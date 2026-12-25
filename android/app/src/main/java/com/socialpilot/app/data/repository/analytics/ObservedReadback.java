package com.socialpilot.app.data.repository.analytics;
import com.socialpilot.app.data.local.analytics.SqlObservedStore;
import java.util.*;
/** Explicitly opted-in candidate 0.2 read projection. No registry, collector or schema side effects. */
public final class ObservedReadback {
 public record Spec(String definition,int version,String unit,String labelVi,String labelEn){public Spec{Objects.requireNonNull(labelVi);Objects.requireNonNull(labelEn);}}
 public record Value(String attemptId,long order,String value,String reason,String status,Long windowStart,Long windowEnd,Long completedAt,boolean stale,List<Map<String,Object>> provenance){}
 public record Metric(Spec definition,Value latest,Value lastGood){}
 public record Snapshot(String contractVersion,SqlObservedStore.Scope context,String status,String latestAttemptId,String attemptState,String attemptError,List<Metric> metrics,boolean providerAtomicSnapshot,String observedAtBasis,boolean productionEnabled){}
 private final SqlObservedStore store;
 public ObservedReadback(SqlObservedStore store){this.store=Objects.requireNonNull(store);}
 public Optional<Snapshot> read(boolean explicitlyOptedIn,SqlObservedStore.Scope scope,List<Spec> definitions){
  if(!explicitlyOptedIn)return Optional.empty();if(!"0.2.0".equals(scope.contractVersion()))throw new IllegalArgumentException("Explicit0.2.0 scope required");
  List<SqlObservedStore.Key> keys=new ArrayList<>();for(var d:definitions)keys.add(new SqlObservedStore.Key(d.definition(),d.version(),d.unit()));
  var bundle=store.bundle(scope,keys);if(bundle==null)return Optional.empty();List<Metric> metrics=new ArrayList<>();int available=0;
  for(int i=0;i<definitions.size();i++){var pair=bundle.metrics().get(keys.get(i));var latest=value(pair.latest(),bundle.error());if("AVAILABLE".equals(latest.status()))available++;metrics.add(new Metric(definitions.get(i),latest,pair.lastGood()==null?null:value(pair.lastGood(),null)));}
  String status=available==0?"UNAVAILABLE":available==metrics.size()?"AVAILABLE":"PARTIAL";
  return Optional.of(new Snapshot("0.2.0",scope,status,bundle.attemptId(),bundle.state(),bundle.error(),Collections.unmodifiableList(metrics),false,"COLLECTION",false));
 }
 private static Value value(SqlObservedStore.StoredMetric metric,String attemptError){
  if(metric==null)return new Value(null,0,null,attemptError==null?"MISSING_COMPONENT":attemptError,"UNAVAILABLE",null,null,null,false,Collections.emptyList());
  var r=metric.reading();return new Value(r.attemptId(),r.order(),r.value(),r.nullReason(),r.status(),metric.start(),metric.end(),r.completedAt(),r.stale(),metric.inputs());
 }
}
