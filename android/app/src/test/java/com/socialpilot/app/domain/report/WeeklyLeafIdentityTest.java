package com.socialpilot.app.domain.report;

import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class WeeklyLeafIdentityTest {
    private WeeklyLeafIdentity.Scope scope(long revision){return new WeeklyLeafIdentity.Scope("opaque",new ChannelScope(Platform.FACEBOOK,"channel",revision),AccountType.PAGE,"account");}
    private WeeklySource.Metric metric(String id,String version){return new WeeklySource.Metric(id,id,version,"COUNT",WeeklySource.Kind.LEVEL,null,null);}
    private WeeklyLeafIdentity leaf(WeeklySource.Metric m,String subject,long revision){return new WeeklyLeafIdentity("producer",scope(revision),"snapshot","collection",subject,"local","native",m.definition,m.version,m.unit,m.kind);}
    private WeeklySource.Query query(){return new WeeklySource.Query("report","logical","opaque","channel",1,"vi",1704067200000L,"UTC");}
    private WeeklySource.Reading reading(WeeklyLeafIdentity id,WeeklySource.Metric m){long at=query().start+1000;return new WeeklySource.Reading(id,m,new BigDecimal("0"),at,at,at,at+10,false,true);}
    @Test public void canonicalTupleHasIndependentKnownHashAndRetainsOriginalIdentity(){
        WeeklyLeafIdentity id=leaf(metric("likes","v1"),"post",1);
        assertEquals("[\"producer\",\"opaque\",\"FACEBOOK\",\"PAGE\",\"account\",\"channel\",1,\"snapshot\",\"collection\",\"post\",\"local\",\"native\",\"likes\",\"v1\",\"COUNT\",\"LEVEL\"]",id.canonicalJson());
        assertEquals("b275150de2b2127b09bcb4b93c81a7af0935844785f819f41d6642d8585bc650",id.key());
        assertNotEquals(id.key(),leaf(metric("comments","v1"),"post",1).key());
        assertNotEquals(id.key(),leaf(metric("likes","v2"),"post",1).key());
        assertNotEquals(id.key(),leaf(metric("likes","v1"),"other",1).key());
        assertNotEquals(id.key(),leaf(metric("likes","v1"),"post",2).key());
    }
    @Test public void typedFreezePreservesTwoMetricsSameSnapshotAndStableKeyAcrossInputOrder(){
        WeeklySource.Metric a=metric("likes","v1"),b=metric("comments","v1");
        WeeklySource.Reading ra=reading(leaf(a,"post",1),a),rb=reading(leaf(b,"post",1),b);
        WeeklySource x=WeeklySource.freeze(query(),scope(1),Arrays.asList(a,b),Arrays.asList(ra,rb));
        WeeklySource y=WeeklySource.freeze(query(),scope(1),Arrays.asList(b,a),Arrays.asList(rb,ra));
        assertEquals(x.key(),y.key());assertEquals(2,x.included.size());assertEquals(0,x.excluded.size());
        assertEquals("NONE",x.rows.get("likes").reason);assertEquals(BigDecimal.ZERO,x.rows.get("likes").value);
        assertNotNull(x.included.get(0).identity);
        WeeklyReportEnvelope e=WeeklyReportEnvelope.map(x,new WeeklyReportEnvelope.Trace("report","logical",null),null,"ADMISSION_EXCEPTION");
        assertNull(e.trace.gatewayRequestId());assertNull(e.validatedJson);assertEquals(x.key(),e.frozenKey);assertSame(x,e.source);
    }
    @Test public void sameFullIdentityStillConflictsAndMissingMetadataFailsClosed(){
        WeeklySource.Metric m=metric("likes","v1");WeeklySource.Reading r=reading(leaf(m,"post",1),m);
        WeeklySource x=WeeklySource.freeze(query(),scope(1),Arrays.asList(m),Arrays.asList(r,r));
        assertEquals("CONFLICT",x.rows.get("likes").reason);assertNull(x.rows.get("likes").value);assertEquals(2,x.excluded.size());
        assertEquals(r.identity(),x.excluded.get(0).source.identity);
        assertEquals(query().start+1010,x.excluded.get(0).source.collectedAt);
        assertThrows(IllegalArgumentException.class,()->leaf(m,null,1));
        assertThrows(IllegalArgumentException.class,()->WeeklySource.freeze(query(),scope(2),Arrays.asList(m),Arrays.asList(r)));
        assertThrows(IllegalArgumentException.class,()->WeeklySource.freeze(query(),scope(1),Arrays.asList(m),Arrays.asList(new WeeklySource.Reading(null,m,null,0,0,0,0,false,false))));
        WeeklySource legacy=WeeklySource.freeze(query(),Arrays.asList(m),Collections.emptyList());
        assertThrows(IllegalArgumentException.class,()->WeeklyReportEnvelope.map(legacy,new WeeklyReportEnvelope.Trace("report","logical",null),null,null));
        assertThrows(IllegalArgumentException.class,()->WeeklyReportEnvelope.map(x,new WeeklyReportEnvelope.Trace("other","logical",null),null,null));
        assertThrows(IllegalArgumentException.class,()->WeeklyReportEnvelope.map(x,new WeeklyReportEnvelope.Trace("report","logical",null),"<script>bad</script>",null));
    }
}
