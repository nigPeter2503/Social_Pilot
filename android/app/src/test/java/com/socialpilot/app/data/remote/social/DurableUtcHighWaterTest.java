package com.socialpilot.app.data.remote.social;

import static org.junit.Assert.*;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;

public final class DurableUtcHighWaterTest {
    private static final Instant NOW=Instant.parse("2026-12-27T00:00:00Z");
    private static final class Disk implements DurableUtcHighWater.Store {
        DurableUtcHighWater.State durable;
        int writes,failAt;
        public DurableUtcHighWater.State read(){return durable;}
        public void commit(DurableUtcHighWater.State state){
            if(++writes==failAt)throw new IllegalStateException("fixture disk failure");
            durable=state;
        }
    }
    @Test public void missingStateIsNotFirstInstallAndDeniedProofDoesNotWrite(){
        var disk=new Disk();var water=new DurableUtcHighWater(disk,()->true);
        assertThrows(IllegalStateException.class,water::load);
        assertThrows(IllegalStateException.class,()->water.initializeFirstInstall(()->false));
        assertEquals(0,disk.writes);
        water.initializeFirstInstall(()->true);assertNull(water.load());
    }
    @Test public void twoDurableCommitsSurviveReopenAndRejectRollback(){
        var disk=new Disk();var water=new DurableUtcHighWater(disk,()->true);
        water.initializeFirstInstall(()->true);water.save(NOW);
        assertEquals(3,disk.writes);
        var reopened=new DurableUtcHighWater(disk,()->true);assertEquals(NOW,reopened.load());
        assertThrows(IllegalStateException.class,()->reopened.save(NOW.minusMillis(1)));
        assertEquals(3,disk.writes);
    }
    @Test public void crashBetweenWritingAndReadyRequiresReconciliationAfterRestart(){
        var disk=new Disk();var water=new DurableUtcHighWater(disk,()->true);
        water.initializeFirstInstall(()->true);disk.failAt=3;
        assertThrows(IllegalStateException.class,()->water.save(NOW));
        assertEquals(DurableUtcHighWater.Phase.WRITING,disk.durable.phase());
        assertThrows(IllegalStateException.class,water::load);
        assertThrows(IllegalStateException.class,()->new DurableUtcHighWater(disk,()->true).load());
    }
    @Test public void restoreOrLostContinuityNeverResetsOrExposesCachedTime(){
        var disk=new Disk();var continuity=new AtomicBoolean(true);
        var water=new DurableUtcHighWater(disk,continuity::get);
        water.initializeFirstInstall(()->true);water.save(NOW);continuity.set(false);
        assertThrows(IllegalStateException.class,water::load);
        assertThrows(IllegalStateException.class,()->water.save(NOW.plusSeconds(1)));
        assertThrows(IllegalStateException.class,()->water.initializeFirstInstall(()->true));
        assertEquals(NOW,disk.durable.utc());assertEquals(3,disk.writes);
    }
    @Test public void clockWithholdsConsumerAfterSaveFailureWithoutRetry(){
        var disk=new Disk();var water=new DurableUtcHighWater(disk,()->true);
        water.initializeFirstInstall(()->true);disk.failAt=3;
        int[] requests={0},consumers={0};
        var clock=new BackendReplyClock(id->{requests[0]++;return new BackendReplyClock.Reading(
                BackendReplyClock.PROPOSED_CONTRACT,id,NOW,0);},water,()->"id",()->0,(p,n)->true);
        assertEquals(BackendReplyClock.Status.STORAGE_UNAVAILABLE,clock.withTrustedTime(t->consumers[0]++));
        assertEquals(1,requests[0]);assertEquals(0,consumers[0]);
        assertEquals(BackendReplyClock.Status.STORAGE_UNAVAILABLE,clock.withTrustedTime(t->consumers[0]++));
        assertEquals(1,requests[0]);
    }
}
