package com.socialpilot.app.core;

import com.socialpilot.app.core.Sp046ObservedPolicyProposal.*;
import java.util.*;

/** Test-only 0.2.0 draft. No production registration, persistence, network or approval side effects. */
public final class Sp046ObservedConsumerDraft {
    public static final String VERSION="0.2.0";
    public static final boolean PRODUCTION_ENABLED=false;
    public enum Status { AVAILABLE, PARTIAL, UNAVAILABLE }
    public record Metric(String definitionId,int definitionVersion,String unit,String labelVi,String labelEn,
            Number value,Reason nullReason,Status status,Window observationWindow,List<Observation> provenance) {
        public Metric {
            provenance=List.copyOf(provenance);
            if(definitionVersion!=1||status==Status.PARTIAL||(value==null)!=(nullReason!=null)
                    ||(value!=null)!=(status==Status.AVAILABLE))throw new IllegalArgumentException("Metric state");
        }
    }
    public record Snapshot(String contractVersion,Context context,Status status,Metric engagement,Metric rate,
            boolean providerAtomicSnapshot,String observedAtBasis,String contractDecision) {}
    private Sp046ObservedConsumerDraft() {}
    public static Optional<Snapshot> preview(boolean explicitlyOptedIn,Context context,List<Observation> counters,Observation follower) {
        if(!explicitlyOptedIn)return Optional.empty();
        Candidate candidate=Sp046ObservedPolicyProposal.calculate(context,counters,follower);
        Metric engagement=new Metric(candidate.engagementDefinitionId(),1,"COUNT","Tổng tương tác quan sát","Observed engagement total",
                candidate.observedEngagement(),candidate.engagementReason(),candidate.observedEngagement()==null?Status.UNAVAILABLE:Status.AVAILABLE,
                candidate.engagementObservationWindow(),List.copyOf(counters));
        Metric rate=new Metric(candidate.rateDefinitionId(),1,"PERCENT","Tỷ lệ tương tác quan sát / follower Page hiện tại",
                "Observed engagement / current Page followers",candidate.perCurrentFollowerPercent(),candidate.rateReason(),
                candidate.perCurrentFollowerPercent()==null?Status.UNAVAILABLE:Status.AVAILABLE,candidate.rateObservationWindow(),candidate.inputs());
        Status state=engagement.value()==null?Status.UNAVAILABLE:rate.value()==null?Status.PARTIAL:Status.AVAILABLE;
        return Optional.of(new Snapshot(VERSION,context,state,engagement,rate,false,"COLLECTION","DRAFT_CONSUMER_SEMANTICS_ACK_ONLY"));
    }
}
