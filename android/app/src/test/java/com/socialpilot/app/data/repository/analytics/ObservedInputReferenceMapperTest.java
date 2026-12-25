package com.socialpilot.app.data.repository.analytics;

import static org.junit.Assert.*;
import com.google.gson.Gson;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.FollowerRequest;
import com.socialpilot.app.data.remote.social.FollowerResult.Source;
import com.socialpilot.app.domain.contract.social.Platform;
import java.util.*;
import org.junit.Test;

/** Synthetic existing raw producer records; no observed collector/store or Room binding. */
public class ObservedInputReferenceMapperTest {
    private final Snapshot.Scope scope=new Snapshot.Scope(Platform.FACEBOOK,FollowerRequest.Account.FACEBOOK_PAGE,"A","account",7);
    private final Snapshot.Key key=new Snapshot.Key("A",Snapshot.Subject.POST,"local-post","collection");
    private final MetricDefinition definition=new MetricDefinition("raw-opaque","REACTION_COUNT","COUNT","POST","CUMULATIVE","SUM","reactions",null,null,false,List.of());
    private final MetricSample sample=new MetricSample(definition,2L,null,1000,"COLLECTION",1000,null,null,null,null,null,"v27.0",Source.MO_PHONG,"synthetic/source");
    private final Snapshot snapshot=new Snapshot("snapshot",key,scope,Source.MO_PHONG,900,1100,List.of(sample));
    private CollectionAttempt attempt(Snapshot.Key key,Snapshot.Scope s,List<MetricSample> samples){
        return new CollectionAttempt("raw-attempt",key,s,Source.MO_PHONG,900,1100,CollectionAttempt.Status.SUCCESS,
                List.of(new CollectionAttempt.Outcome("READ_POST_METRICS","SUCCESS",null,null,null,samples)));
    }
    private SnapshotRows.Sample row(){SnapshotRows.Sample r=new SnapshotRows.Sample();r.snapshotId="snapshot";r.definitionId=definition.definitionId();r.periodKey="opaque-stored-period";r.observedAt=1000;r.payload=new Gson().toJson(sample);return r;}
    @Test public void exactRawAttemptAndSampleKeysComeFromExistingRowsWithoutRebuildingPeriodKey() {
        var result=ObservedInputReferenceMapper.map(snapshot,row(),attempt(key,scope,List.of(sample)),scope);
        assertNull(result.unavailable());var ref=result.reference();
        assertEquals(new ObservedInputReferenceMapper.RawAttemptKey("MO_PHONG","A","POST","local-post","collection","raw-attempt"),ref.attempt());
        assertEquals(new ObservedInputReferenceMapper.SampleKey("snapshot","raw-opaque","opaque-stored-period"),ref.sample());
    }
    @Test public void wrongRawChannelSubjectCollectionOrRevisionCannotSupplyForeignKey() {
        var wrongScope=new Snapshot.Scope(Platform.FACEBOOK,FollowerRequest.Account.FACEBOOK_PAGE,"B","account",7);
        assertEquals(ObservedInputReferenceMapper.Unavailable.SCOPE_MISMATCH,ObservedInputReferenceMapper.map(snapshot,row(),attempt(key,wrongScope,List.of(sample)),scope).unavailable());
        for(Snapshot.Key other:List.of(new Snapshot.Key("A",Snapshot.Subject.CHANNEL,"local-post","collection"),new Snapshot.Key("A",Snapshot.Subject.POST,"other","collection"),new Snapshot.Key("A",Snapshot.Subject.POST,"local-post","other")))
            assertEquals(ObservedInputReferenceMapper.Unavailable.SOURCE_MISMATCH,ObservedInputReferenceMapper.map(snapshot,row(),attempt(other,scope,List.of(sample)),scope).unavailable());
        var next=new Snapshot.Scope(scope.platform(),scope.account(),scope.channelId(),scope.externalAccountId(),8);
        assertEquals(ObservedInputReferenceMapper.Unavailable.SCOPE_MISMATCH,ObservedInputReferenceMapper.map(snapshot,row(),attempt(key,scope,List.of(sample)),next).unavailable());
    }
    @Test public void missingAttemptMembershipAndCorruptRowsStayAttemptLevelUnavailable() {
        assertEquals(ObservedInputReferenceMapper.Unavailable.MISSING_METADATA,ObservedInputReferenceMapper.map(snapshot,row(),null,scope).unavailable());
        assertEquals(ObservedInputReferenceMapper.Unavailable.SAMPLE_NOT_IN_ATTEMPT,ObservedInputReferenceMapper.map(snapshot,row(),attempt(key,scope,List.of()),scope).unavailable());
        var row=row();row.observedAt=999;
        assertEquals(ObservedInputReferenceMapper.Unavailable.INVALID_RAW_ROW,ObservedInputReferenceMapper.map(snapshot,row,attempt(key,scope,List.of(sample)),scope).unavailable());
        row=row();row.payload="{";
        assertEquals(ObservedInputReferenceMapper.Unavailable.INVALID_RAW_ROW,ObservedInputReferenceMapper.map(snapshot,row,attempt(key,scope,List.of(sample)),scope).unavailable());
    }
}
