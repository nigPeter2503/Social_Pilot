package com.socialpilot.app.domain.autoreply;

import static org.junit.Assert.*;
import static com.socialpilot.app.domain.autoreply.QuotaProtocol.*;
import com.socialpilot.app.domain.contract.social.*;
import java.time.Instant;
import org.junit.Test;

/** Pure synthetic owner/transition values. No durable quota or shared claim store. */
public class QuotaProtocolTest {
    private final Owner owner=new Owner("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"account","Asia/Ho_Chi_Minh");
    @Test public void bucketUsesPinnedAccountAndTrustedLocalDayNeverConfigOrReconnectRevision() {
        var before=resolve(owner,owner,Instant.parse("2026-12-17T16:59:59Z"),true).bucket();
        var after=resolve(owner,owner,Instant.parse("2026-12-17T17:00:00Z"),true).bucket();
        assertEquals("2026-12-17",before.localDate());assertEquals("2026-12-18",after.localDate());
        assertNotEquals(before.canonicalJson(),after.canonicalJson());
        assertEquals(before,resolve(owner,owner,Instant.parse("2026-12-17T16:59:59Z"),true).bucket());
        assertFalse(before.canonicalJson().contains("channelId"));
    }
    @Test public void unknownContinuityMissingZoneAndZoneSwitchCannotOpenFreshBucket() {
        Instant now=Instant.parse("2026-12-17T16:59:59Z");
        assertEquals(Unavailable.CONTINUITY_UNVERIFIED,resolve(owner,owner,now,false).unavailable());
        assertEquals(Unavailable.MISSING_CONTEXT,resolve(new Owner("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"account",null),owner,now,true).unavailable());
        assertEquals(Unavailable.ZONE_CHANGED,resolve(new Owner("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"account","UTC"),owner,now,true).unavailable());
        assertEquals(Unavailable.OWNER_CHANGED,resolve(new Owner("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"other",owner.zoneId()),owner,now,true).unavailable());
        assertEquals(Unavailable.INVALID_ZONE,resolve(new Owner("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"account","bogus/zone"),null,now,true).unavailable());
    }
    @Test public void reducedLimitAndReservedUnknownHoldsCountWithoutOverflow() {
        assertTrue(canReserve(8,1,10));assertFalse(canReserve(8,2,10));
        assertFalse(canReserve(2,0,2));assertFalse(canReserve(0,0,0));
        assertFalse(canReserve(Long.MAX_VALUE,Long.MAX_VALUE,10));assertFalse(canReserve(-1,0,10));
        var unknown=settle(Reservation.RESERVED,Outcome.UNCERTAIN,false);
        assertEquals(Reservation.UNKNOWN,unknown.replacement());assertEquals(0,unknown.reservedDelta());
        assertNull(settle(unknown.replacement(),Outcome.DEFINITELY_NOT_DISPATCHED,true));
    }
    @Test public void settleSuccessAndConfirmedUndispatchedAreSingleCasTransitions() {
        var success=settle(Reservation.RESERVED,Outcome.SUCCESS,false);
        assertEquals(-1,success.reservedDelta());assertEquals(1,success.usedDelta());
        assertNull(settle(success.replacement(),Outcome.SUCCESS,false));
        var cancel=settle(Reservation.RESERVED,Outcome.DEFINITELY_NOT_DISPATCHED,true);
        assertEquals(Reservation.RELEASED,cancel.replacement());assertEquals(-1,cancel.reservedDelta());
        assertNull(settle(cancel.replacement(),Outcome.DEFINITELY_NOT_DISPATCHED,true));
        assertEquals(Reservation.UNKNOWN,settle(Reservation.RESERVED,Outcome.DEFINITELY_NOT_DISPATCHED,false).replacement());
    }
}
