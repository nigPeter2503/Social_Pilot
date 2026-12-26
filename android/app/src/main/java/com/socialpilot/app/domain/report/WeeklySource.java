package com.socialpilot.app.domain.report;

import com.google.gson.Gson;
import java.math.*;
import java.util.*;

/** Single-channel frozen source draft v0.1. Unbound to producer/persistence. */
public final class WeeklySource {
    public enum Kind { LEVEL, DELTA, RATE }
    public static final class Query {
        public final String reportId, requestId, scope, channelId, language, zone;
        public final long revision, start, end;
        public Query(String reportId, String requestId, String scope, String channel, long revision,
                String language, long mondayStart, String zone) {
            if (empty(reportId) || empty(requestId) || empty(scope) || empty(channel) || revision < 1
                    || !("vi".equals(language) || "en".equals(language))
                    || !Arrays.asList(TimeZone.getAvailableIDs()).contains(zone)) throw new IllegalArgumentException("query");
            Calendar c=Calendar.getInstance(TimeZone.getTimeZone(zone),Locale.ROOT);c.setTimeInMillis(mondayStart);
            if(c.get(Calendar.DAY_OF_WEEK)!=Calendar.MONDAY||c.get(Calendar.HOUR_OF_DAY)!=0||c.get(Calendar.MINUTE)!=0
                    ||c.get(Calendar.SECOND)!=0||c.get(Calendar.MILLISECOND)!=0)throw new IllegalArgumentException("Monday00:00 required");
            this.reportId=reportId;this.requestId=requestId;this.scope=scope;channelId=channel;this.revision=revision;
            this.language=language;this.zone=zone;start=mondayStart;c.add(Calendar.DAY_OF_MONTH,7);end=c.getTimeInMillis();
        }
        public String key(){return new Gson().toJson(Arrays.asList(reportId,requestId,scope,channelId,revision,language,start,end,zone));}
    }
    public static final class Metric {
        public final String id, definition, version, unit, numerator, denominator;
        public final Kind kind;
        public Metric(String id,String definition,String version,String unit,Kind kind,String numerator,String denominator){
            if(empty(id)||empty(definition)||empty(version)||empty(unit)||kind==null
                    ||kind==Kind.RATE&&(empty(numerator)||empty(denominator)||!"PERCENT".equals(unit)))throw new IllegalArgumentException("metric");
            this.id=id;this.definition=definition;this.version=version;this.unit=unit;this.kind=kind;
            this.numerator=numerator;this.denominator=denominator;
        }
    }
    public static final class Sample {
        public final String id, scope, metric, definition, version, unit, collectionId;
        public final WeeklyLeafIdentity identity;
        public final long revision, eventAt, actualStart, actualEnd, collectedAt;
        public final Kind kind;
        public final BigDecimal value;
        public final boolean stale, full;
        public Sample(String id,String scope,long revision,Metric metric,BigDecimal value,long eventAt,
                long start,long end,long collectedAt,String collectionId,boolean stale,boolean full){
            this(id, scope, revision, metric, value, eventAt, start, end, collectedAt, collectionId, stale, full, null);
        }
        private Sample(String id,String scope,long revision,Metric metric,BigDecimal value,long eventAt,
                long start,long end,long collectedAt,String collectionId,boolean stale,boolean full,WeeklyLeafIdentity identity){
            this.identity=identity;
            if(empty(id)||empty(collectionId)||metric.kind==Kind.RATE)throw new IllegalArgumentException("sample");
            this.id=id;this.scope=scope;this.revision=revision;this.metric=metric.id;definition=metric.definition;
            version=metric.version;unit=metric.unit;kind=metric.kind;this.value=value;this.eventAt=eventAt;
            actualStart=start;actualEnd=end;this.collectedAt=collectedAt;this.collectionId=collectionId;this.stale=stale;this.full=full;
        }
    }
    /** Producer mapper; all duplicate identities reach freeze unchanged for CONFLICT handling. */
    public record Reading(WeeklyLeafIdentity identity, Metric metric, BigDecimal value, long eventAt,
                          long actualStart, long actualEnd, long collectedAt, boolean stale, boolean full) {
        Sample sample() {
            if(identity==null || metric==null || !identity.definitionId().equals(metric.definition)
                    || !identity.definitionVersion().equals(metric.version) || !identity.unit().equals(metric.unit)
                    || identity.kind()!=metric.kind) throw new IllegalArgumentException("Leaf/metric mismatch");
            return new Sample(identity.key(),identity.scope().scopeKey(),identity.scope().channel().connectionRevision(),
                    metric,value,eventAt,actualStart,actualEnd,collectedAt,identity.collectionId(),stale,full,identity);
        }
    }
    public static final class Row {
        public final Metric metric;
        public final BigDecimal value;
        public final String reason;
        public final long actualStart, actualEnd;
        public final List<String> sourceIds, collectionIds;
        Row(Metric metric,BigDecimal value,String reason,long start,long end,List<String> sources,List<String> collections){
            this.metric=metric;this.value=value;this.reason=reason;actualStart=start;actualEnd=end;
            sourceIds=immutable(sources);collectionIds=immutable(collections);
        }
    }
    public static final class Exclusion {
        public final String sampleId, metricId, collectionId, reason;
        public final Sample source;
        Exclusion(Sample sample, String reason) {
            source = sample;
            sampleId = sample.id;
            metricId = sample.metric;
            collectionId = sample.collectionId;
            this.reason = reason;
        }
    }
    public final WeeklyLeafIdentity.Scope typedScope;
    public final Query query;
    public final Map<String,Row> rows;
    public final List<Exclusion> excluded;
    public final List<Sample> included;
    private WeeklySource(Query query,Map<String,Row> rows,List<Exclusion> excluded,List<Sample> included){
        this(query,rows,excluded,included,null);
    }
    private WeeklySource(Query query,Map<String,Row> rows,List<Exclusion> excluded,List<Sample> included,WeeklyLeafIdentity.Scope scope){
        typedScope=scope;
        this.query=query;this.rows=Collections.unmodifiableMap(new LinkedHashMap<>(rows));this.excluded=immutable(excluded);this.included=immutable(included);
    }
    public String key(){
        try{return okio.ByteString.of(java.security.MessageDigest.getInstance("SHA-256")
                .digest(new Gson().toJson(this).getBytes(java.nio.charset.StandardCharsets.UTF_8))).hex();}
        catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    private static boolean empty(String s){return s==null||s.trim().isEmpty();}
    private static <T> List<T> immutable(List<T> values){return Collections.unmodifiableList(new ArrayList<>(values));}
    /** Opt-in typed freeze, independent of the unmerged producer and shared registry. */
    public static WeeklySource freeze(Query q,WeeklyLeafIdentity.Scope scope,List<Metric> metrics,List<Reading> readings){
        if(scope==null || !q.scope.equals(scope.scopeKey()) || !q.channelId.equals(scope.channel().channelId())
                || q.revision!=scope.channel().connectionRevision()) throw new IllegalArgumentException("Query/scope mismatch");
        List<Sample> samples=new ArrayList<>();
        for(Reading reading:readings){
            if(reading==null || reading.identity()==null || !scope.equals(reading.identity().scope()))
                throw new IllegalArgumentException("Missing/mismatched leaf scope");
            samples.add(reading.sample());
        }
        // Metric selection order must not change the frozen key.
        List<Metric> ordered=new ArrayList<>(metrics);
        Collections.sort(ordered,(a,b)->a.id.compareTo(b.id));
        WeeklySource frozen=freeze(q,ordered,samples);
        return new WeeklySource(q,frozen.rows,frozen.excluded,frozen.included,scope);
    }
    public static WeeklySource freeze(Query q,List<Metric> metrics,List<Sample> samples){
        if(metrics.isEmpty())throw new IllegalArgumentException("empty metric selection");
        Map<String,Metric> definitions=new LinkedHashMap<>();for(Metric m:metrics)if(definitions.put(m.id,m)!=null)throw new IllegalArgumentException("duplicate metric");
        Map<String,List<Sample>> groups = new HashMap<>();
        List<Exclusion> excluded = new ArrayList<>();
        List<Sample> included = new ArrayList<>();
        Set<String> seen = new HashSet<>(), duplicates = new HashSet<>(), conflicted = new HashSet<>();
        // Sample IDs are unique across this freeze, even for identical replays.
        for (Sample sample : samples) {
            if (!seen.add(sample.id)) duplicates.add(sample.id);
        }
        for(Sample s:samples){Metric m=definitions.get(s.metric);String reason=null;
            if (duplicates.contains(s.id)) {
                reason = "DUPLICATE_SOURCE";
                conflicted.add(s.metric);
            } else if(!q.scope.equals(s.scope)||s.revision!=q.revision)reason="SCOPE_REVISION";
            else if(m==null||!m.definition.equals(s.definition)||!m.version.equals(s.version)||!m.unit.equals(s.unit)||m.kind!=s.kind)reason="DEFINITION_UNIT";
            else if(s.eventAt<q.start||s.eventAt>=q.end)reason="OUTSIDE_WEEK";
            else if(s.actualStart<q.start||s.actualEnd>q.end||s.actualEnd<s.actualStart||m.kind==Kind.DELTA&&s.actualEnd==s.actualStart||s.collectedAt<s.eventAt)reason="INVALID_BOUNDS";
            if(reason!=null){excluded.add(new Exclusion(s,reason));continue;}
            included.add(s);
            List<Sample> list=groups.get(s.metric);if(list==null){list=new ArrayList<>();groups.put(s.metric,list);}list.add(s);
        }
        // Canonicalize audit lists too: the frozen key covers more than the rows.
        Collections.sort(included, (a, b) -> a.id.compareTo(b.id));
        Collections.sort(excluded, (a, b) -> {
            int order = a.sampleId.compareTo(b.sampleId);
            if (order == 0) order = a.metricId.compareTo(b.metricId);
            if (order == 0) order = a.collectionId.compareTo(b.collectionId);
            // Full excluded evidence is frozen too; conflicting payloads need a deterministic tie-break.
            return order != 0 ? order : new Gson().toJson(a.source).compareTo(new Gson().toJson(b.source));
        });
        Map<String,Row> rows=new LinkedHashMap<>();
        for(Metric m:metrics){if(m.kind==Kind.RATE)continue;
            if (conflicted.contains(m.id)) {
                rows.put(m.id, missing(m, "CONFLICT"));
                continue;
            }
            List<Sample> group=groups.get(m.id);if(group==null||group.isEmpty()){rows.put(m.id,missing(m,"MISSING"));continue;}
            Collections.sort(group,(a,b)->{int order=Long.compare(a.eventAt,b.eventAt);return order==0?a.id.compareTo(b.id):order;});
            if(m.kind==Kind.LEVEL)group=Collections.singletonList(group.get(group.size()-1));
            List<String> sources=new ArrayList<>(),collections=new ArrayList<>();BigDecimal value=BigDecimal.ZERO;
            long first=group.get(0).actualStart,last=first;String reason="NONE";
            for(Sample s:group){sources.add(s.id);collections.add(s.collectionId);
                if(s.value==null){reason="MISSING";value=null;}
                else if(s.value.signum()<0){reason="COUNTER_RESET";value=null;}
                else if(value!=null)value=m.kind==Kind.LEVEL?s.value:value.add(s.value);
                if(m.kind==Kind.DELTA){if(s.actualStart<last){reason="OVERLAP";value=null;}else if(s.actualStart>last&&reason.equals("NONE"))reason="PARTIAL";}
                if(s.stale&&reason.equals("NONE"))reason="STALE";else if(!s.full&&reason.equals("NONE"))reason="PARTIAL";
                last=s.actualEnd;
            }
            if(m.kind==Kind.DELTA&&(first!=q.start||last!=q.end)&&reason.equals("NONE"))reason="PARTIAL";
            rows.put(m.id,new Row(m,value,reason,first,last,sources,collections));
        }
        for(Metric m:metrics){if(m.kind!=Kind.RATE)continue;Row a=rows.get(m.numerator),b=rows.get(m.denominator);
            String reason="NONE";BigDecimal value=null;List<String> sources=new ArrayList<>(),collections=new ArrayList<>();
            if ((a != null && "CONFLICT".equals(a.reason)) || (b != null && "CONFLICT".equals(b.reason))) {
                reason = "CONFLICT";
            } else if(a==null||b==null||a.value==null||b.value==null)reason="MISSING_DENOMINATOR_OR_NUMERATOR";
            else if(b.value.signum()==0)reason="ZERO_DENOMINATOR";
            else if(a.actualStart!=b.actualStart||a.actualEnd!=b.actualEnd)reason="INCOMPATIBLE_WINDOW";
            else {value=a.value.multiply(new BigDecimal("100")).divide(b.value,MathContext.DECIMAL128);
                if(!a.reason.equals("NONE")||!b.reason.equals("NONE"))reason="PARTIAL";
            }
            if(a!=null){sources.addAll(a.sourceIds);collections.addAll(a.collectionIds);}if(b!=null){sources.addAll(b.sourceIds);collections.addAll(b.collectionIds);}
            rows.put(m.id,new Row(m,value,reason,a==null?q.start:a.actualStart,a==null?q.start:a.actualEnd,sources,collections));
        }
        return new WeeklySource(q,rows,excluded,included);
    }
    private static Row missing(Metric m,String reason){return new Row(m,null,reason,0,0,Collections.emptyList(),Collections.emptyList());}
}
