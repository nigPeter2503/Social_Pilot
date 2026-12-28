package com.socialpilot.app.domain.commentai;

import static org.junit.Assert.*;
import static com.socialpilot.app.domain.commentai.ReplyDispatchFence.*;
import com.google.gson.*;
import com.socialpilot.app.domain.contract.social.*;
import org.junit.Test;

/** Synthetic immutable protocol values only; no in-memory claim store or restart claim. */
public class ReplyProtocolTest {
    private ReplyActionIdentity identity(String post,String thread,CommentContext.Parent parent,String parentId) {
        return new ReplyActionIdentity("MO_PHONG",Platform.FACEBOOK,AccountType.PAGE,"account|opaque",post,thread,parent,parentId,"native-comment");
    }
    @Test public void canonicalTupleMatchesPacketAndExcludesReconnectAndManualAutoMode() {
        var action=identity("native-post",null,CommentContext.Parent.ROOT,null);
        JsonArray tuple=JsonParser.parseString(action.canonicalJson()).getAsJsonArray();
        assertEquals(11,tuple.size());assertEquals("reply-action/0.1",tuple.get(0).getAsString());
        assertTrue(tuple.get(6).isJsonNull());assertEquals("ROOT",tuple.get(7).getAsString());assertTrue(tuple.get(8).isJsonNull());
        assertEquals("REPLY_COMMENT",tuple.get(10).getAsString());
        // Reconnect/config/FAQ/approval and MANUAL/AUTO are intentionally absent from the API.
        assertEquals(action.canonicalJson(),identity("native-post",null,CommentContext.Parent.ROOT,null).canonicalJson());
        assertFalse(action.conflictsWith(action));
        assertTrue(identity("other-post",null,CommentContext.Parent.ROOT,null).conflictsWith(action));
        assertTrue(identity("native-post",null,CommentContext.Parent.REPLY,"parent").conflictsWith(action));
        assertThrows(IllegalArgumentException.class,()->identity("p",null,CommentContext.Parent.UNKNOWN,null));
        assertThrows(IllegalArgumentException.class,()->identity("p",null,CommentContext.Parent.REPLY,null));
    }
    private final Ticket ticket=new Ticket("synthetic-action","attempt",2,7,"synthetic-exact-hash");
    @Test public void revokeWinningPreventsDispatchAndDispatchWinningCannotBeRefundedOrRetried() {
        Stored reserved=new Stored(ticket,1,State.RESERVED);
        Plan revoke=plan(reserved,ticket,1,Event.REVOKE,true);assertNotNull(revoke);assertFalse(revoke.dispatchAfterCommit());
        assertNull(plan(revoke.replacement(),ticket,1,Event.DISPATCH,true));
        assertNull(plan(revoke.replacement(),ticket,2,Event.DISPATCH,true));
        Plan dispatch=plan(reserved,ticket,1,Event.DISPATCH,true);assertTrue(dispatch.dispatchAfterCommit());
        assertNull(plan(dispatch.replacement(),ticket,2,Event.REVOKE,true));
        Plan lost=plan(dispatch.replacement(),ticket,2,Event.LOST_RESULT,true);
        assertEquals(State.UNKNOWN,lost.replacement().state());assertFalse(lost.dispatchAfterCommit());
        assertNull(plan(lost.replacement(),ticket,3,Event.DISPATCH,true));
        assertNull(plan(lost.replacement(),ticket,3,Event.CONFIRMED_SUCCESS,true));
    }
    @Test public void approvalGenerationScopeAndCasChangesCannotReuseTicket() {
        Stored s=new Stored(ticket,1,State.RESERVED);
        assertNull(plan(s,ticket,1,Event.DISPATCH,false));
        for(Ticket stale:new Ticket[]{new Ticket("synthetic-action","attempt",3,7,"synthetic-exact-hash"),
                new Ticket("synthetic-action","attempt",2,8,"synthetic-exact-hash"),
                new Ticket("synthetic-action","attempt",2,7,"edited-hash"),new Ticket("synthetic-action","other",2,7,"synthetic-exact-hash")})
            assertNull(plan(s,stale,1,Event.DISPATCH,true));
        assertNull(plan(s,ticket,2,Event.DISPATCH,true));
        var sent=plan(s,ticket,1,Event.DISPATCH,true).replacement();
        var success=plan(sent,ticket,2,Event.CONFIRMED_SUCCESS,true).replacement();
        assertNull(plan(success,ticket,3,Event.DISPATCH,true));
        assertNull(plan(success,ticket,3,Event.LOST_RESULT,true));
    }
}
