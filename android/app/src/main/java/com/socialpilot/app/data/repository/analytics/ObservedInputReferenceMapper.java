package com.socialpilot.app.data.repository.analytics;

import com.google.gson.Gson;
import com.socialpilot.app.data.local.snapshot.*;
import java.util.Objects;

/** Unbound adapter for M2's existing raw FK tuples. Reads must share the current-scope transaction.
 * Missing source evidence yields an attempt-level error, never a fabricated metric/input row. */
public final class ObservedInputReferenceMapper {
    public enum Unavailable { MISSING_METADATA, SCOPE_MISMATCH, SOURCE_MISMATCH, INVALID_RAW_ROW, INVALID_TIME, SAMPLE_NOT_IN_ATTEMPT }
    public record RawAttemptKey(String source,String rawChannelId,String subjectType,String subjectId,String collectionId,String sourceAttemptId) {}
    public record SampleKey(String snapshotId,String rawDefinitionId,String rawPeriodKey) {}
    public record Reference(RawAttemptKey attempt,SampleKey sample) {}
    public record Result(Reference reference,Unavailable unavailable) {}
    private ObservedInputReferenceMapper() {}
    private static boolean text(String s){return s!=null&&!s.trim().isEmpty();}
    private static Result no(Unavailable why){return new Result(null,why);}
    public static Result map(Snapshot snapshot,SnapshotRows.Sample row,CollectionAttempt attempt,Snapshot.Scope currentScope) {
        if(snapshot==null||snapshot.scope()==null||snapshot.key()==null||row==null||attempt==null
                ||attempt.scope()==null||attempt.key()==null||currentScope==null||snapshot.source()==null
                ||attempt.source()==null||currentScope.platform()==null||currentScope.account()==null
                ||!text(currentScope.channelId())||!text(currentScope.externalAccountId())||currentScope.connectionRevision()<1
                ||currentScope.account().platform!=currentScope.platform()||!text(attempt.attemptId())||!text(row.snapshotId)||!text(row.definitionId)
                ||!text(row.periodKey)||!text(row.payload)||!text(snapshot.key().collectionId())
                ||!text(snapshot.key().subjectId())||snapshot.key().subjectType()==null)return no(Unavailable.MISSING_METADATA);
        if(!currentScope.equals(snapshot.scope())||!currentScope.equals(attempt.scope())
                ||!Objects.equals(currentScope.channelId(),snapshot.key().channelId())
                ||!Objects.equals(currentScope.channelId(),attempt.key().channelId()))return no(Unavailable.SCOPE_MISMATCH);
        if(!snapshot.key().equals(attempt.key())||snapshot.source()!=attempt.source()
                ||!row.snapshotId.equals(snapshot.snapshotId()))return no(Unavailable.SOURCE_MISMATCH);
        MetricSample sample;
        try{sample=new Gson().fromJson(row.payload,MetricSample.class);}catch(RuntimeException bad){return no(Unavailable.INVALID_RAW_ROW);}
        if(sample==null||sample.definition()==null||!row.definitionId.equals(sample.definition().definitionId())
                ||row.observedAt!=sample.observedAt()||sample.source()!=snapshot.source()
                ||!snapshot.samples().contains(sample))return no(Unavailable.INVALID_RAW_ROW);
        if(!text(sample.sourceRef())||!text(sample.providerApiVersion())||!text(sample.observedAtBasis()))return no(Unavailable.MISSING_METADATA);
        if(sample.observedAt()<0||sample.collectedAt()<sample.observedAt()
                ||sample.collectedAt()<snapshot.collectionStartedAt()||sample.collectedAt()>snapshot.collectedAt()
                ||sample.collectedAt()<attempt.collectionStartedAt()||sample.collectedAt()>attempt.completedAt())return no(Unavailable.INVALID_TIME);
        if(attempt.outcomes().stream().noneMatch(o->o.samples().contains(sample)))return no(Unavailable.SAMPLE_NOT_IN_ATTEMPT);
        RawAttemptKey a=new RawAttemptKey(attempt.source().name(),attempt.key().channelId(),attempt.key().subjectType().name(),
                attempt.key().subjectId(),attempt.key().collectionId(),attempt.attemptId());
        return new Result(new Reference(a,new SampleKey(row.snapshotId,row.definitionId,row.periodKey)),null);
    }
}
