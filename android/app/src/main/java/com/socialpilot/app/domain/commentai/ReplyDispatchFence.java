package com.socialpilot.app.domain.commentai;

import java.util.Objects;

/** Pure CAS transition plan from M2; storage must apply under the SAME scope lock as revoke.
 * No storage, ticket issuer, transport, retry authorization or lifecycle binding is provided. */
public final class ReplyDispatchFence {
    public enum State { RESERVED, DISPATCHING, REVOKED, UNKNOWN, SUCCESS }
    public enum Event { DISPATCH, REVOKE, LOST_RESULT, CONFIRMED_SUCCESS }
    public record Ticket(String actionKey,String attemptId,long generation,long revision,String approvedHash) {
        public Ticket {
            for(String s:new String[]{actionKey,attemptId,approvedHash})if(s==null||s.trim().isEmpty())throw new IllegalArgumentException("Missing ticket");
            if(generation<0||revision<1)throw new IllegalArgumentException("Invalid ticket revision");
        }
    }
    public record Stored(Ticket ticket,long casVersion,State state) {
        public Stored {Objects.requireNonNull(ticket);Objects.requireNonNull(state);if(casVersion<1)throw new IllegalArgumentException("CAS version");}
    }
    public record Plan(Stored expected,Stored replacement,boolean dispatchAfterCommit) {}
    private ReplyDispatchFence() {}
    /** Caller supplies a freshly rechecked gate in the transaction. False can never dispatch. */
    public static Plan plan(Stored current,Ticket expectedTicket,long expectedCas,Event event,boolean freshGate) {
        Objects.requireNonNull(current);Objects.requireNonNull(event);
        if(!current.ticket.equals(expectedTicket)||current.casVersion!=expectedCas||expectedCas==Long.MAX_VALUE)return null;
        State next=null;boolean dispatch=false;
        switch(event) {
            case DISPATCH:if(current.state==State.RESERVED && freshGate){next=State.DISPATCHING;dispatch=true;}break;
            case REVOKE:if(current.state==State.RESERVED)next=State.REVOKED;break;
            case LOST_RESULT:if(current.state==State.RESERVED||current.state==State.DISPATCHING)next=State.UNKNOWN;break;
            case CONFIRMED_SUCCESS:if(current.state==State.DISPATCHING)next=State.SUCCESS;break;
        }
        return next==null?null:new Plan(current,new Stored(current.ticket,expectedCas+1,next),dispatch);
    }
}
