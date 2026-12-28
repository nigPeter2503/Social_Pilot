package com.socialpilot.app.domain.report;
import com.google.gson.Gson;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
/** Stable source-set identity excludes request/session IDs while frozenKey continues to pin the full request. */
public final class WeeklySourceManifest {
    private WeeklySourceManifest(){}
    public static String hash(WeeklySource source){
        WeeklyReportEnvelope.requireTyped(source);List<String> included=new ArrayList<>(),excluded=new ArrayList<>();Gson gson=new Gson();
        for(var sample:source.included)included.add(sample(sample,gson));
        for(var item:source.excluded)excluded.add(gson.toJson(Arrays.asList(item.reason,sample(item.source,gson))));
        Collections.sort(included);Collections.sort(excluded);
        String canonical=gson.toJson(Arrays.asList("sp050-source-set/0.1",source.typedScope,source.query.start,source.query.end,source.query.zone,new TreeMap<>(source.rows),included,excluded));
        try{return okio.ByteString.of(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8))).hex();}catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    private static String sample(WeeklySource.Sample sample,Gson gson){return gson.toJson(Arrays.asList(sample.identity==null?null:sample.identity.canonicalJson(),sample.id,sample.definition,sample.version,sample.unit,sample.kind,
        sample.value==null?null:sample.value.stripTrailingZeros().toPlainString(),sample.eventAt,sample.actualStart,sample.actualEnd,sample.collectedAt,sample.stale,sample.full));}
}
