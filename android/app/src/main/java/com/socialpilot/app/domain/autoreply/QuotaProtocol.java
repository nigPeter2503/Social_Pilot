package com.socialpilot.app.domain.autoreply;

import com.google.gson.Gson;
import com.socialpilot.app.domain.contract.social.*;
import java.time.*;
import java.util.*;

/** Unbound quota owner/settlement protocol. Apply plans atomically with shared SP043 claim.
 * No bucket store, clock authority, claim, FAQ/evaluation approval or dispatch is supplied. */
public final class QuotaProtocol {
    public record Owner(String namespace,Platform platform,AccountType accountType,String canonicalAccountId,String zoneId) {}
    public record Bucket(Owner owner,String localDate) {
        public String canonicalJson(){return new Gson().toJson(Arrays.asList(owner.namespace,owner.platform.name(),
                owner.accountType.name(),owner.canonicalAccountId,localDate,owner.zoneId));}
    }
    public enum Unavailable { MISSING_CONTEXT, CONTINUITY_UNVERIFIED, OWNER_CHANGED, ZONE_CHANGED, INVALID_ZONE }
    public record Resolution(Bucket bucket,Unavailable unavailable) {}
    public enum Reservation { RESERVED, USED, RELEASED, UNKNOWN }
    public enum Outcome { SUCCESS, DEFINITELY_NOT_DISPATCHED, UNCERTAIN }
    public record Settlement(Reservation expected,Reservation replacement,int reservedDelta,int usedDelta) {}
    private QuotaProtocol() {}
    private static boolean text(String s){return s!=null&&!s.trim().isEmpty();}
    public static Resolution resolve(Owner requested,Owner pinned,Instant trustedNow,boolean continuityVerified) {
        if(requested==null||trustedNow==null||!text(requested.namespace)||requested.platform==null
                ||requested.accountType==null||!text(requested.canonicalAccountId)||!text(requested.zoneId))
            return new Resolution(null,Unavailable.MISSING_CONTEXT);
        if(!continuityVerified)return new Resolution(null,Unavailable.CONTINUITY_UNVERIFIED);
        if(pinned!=null){
            if(!Objects.equals(requested.namespace,pinned.namespace)||requested.platform!=pinned.platform
                    ||requested.accountType!=pinned.accountType||!Objects.equals(requested.canonicalAccountId,pinned.canonicalAccountId))
                return new Resolution(null,Unavailable.OWNER_CHANGED);
            if(!Objects.equals(requested.zoneId,pinned.zoneId))return new Resolution(null,Unavailable.ZONE_CHANGED);
        }
        try {
            if(!ZoneId.getAvailableZoneIds().contains(requested.zoneId))throw new DateTimeException("IANA zone required");
            return new Resolution(new Bucket(requested,trustedNow.atZone(ZoneId.of(requested.zoneId)).toLocalDate().toString()),null);
        } catch(DateTimeException invalid){return new Resolution(null,Unavailable.INVALID_ZONE);}
    }
    /** The store must recheck this predicate in the claim+reservation CAS transaction. */
    public static boolean canReserve(long used,long reserved,int limit) {
        return limit>=0&&limit<=10&&used>=0&&reserved>=0&&used<limit&&reserved<limit-used;
    }
    /** expected-state CAS required; UNKNOWN cannot be released by timeout/cancel/reconnect. */
    public static Settlement settle(Reservation current,Outcome outcome,boolean authoritativeUndispatchedProof) {
        Objects.requireNonNull(current);Objects.requireNonNull(outcome);
        if(current!=Reservation.RESERVED)return null;
        switch(outcome){
            case SUCCESS:return new Settlement(current,Reservation.USED,-1,1);
            case UNCERTAIN:return new Settlement(current,Reservation.UNKNOWN,0,0);
            case DEFINITELY_NOT_DISPATCHED:return authoritativeUndispatchedProof
                    ?new Settlement(current,Reservation.RELEASED,-1,0):new Settlement(current,Reservation.UNKNOWN,0,0);
            default:throw new IllegalArgumentException("Outcome");
        }
    }
}
