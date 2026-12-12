package com.socialpilot.app.data.repository.comment;
import com.socialpilot.app.data.remote.social.CommentPageRequest;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;
public class InboxRefreshTest {
    private CommentPageRequest query(String channel) {
        return new CommentPageRequest(CommentPageRequest.Account.FACEBOOK_PAGE, channel, 1, "account", "post",
                CommentPageRequest.Target.POST, "post", null, CommentPageRequest.Query.FB_TOPLEVEL, 2, null, "v27.0", null);
    }
    @Test public void overlappingDefinitionsDispatchOnceAndKeepChannelsSeparate() {
        AtomicInteger dispatched=new AtomicInteger(), cancelled=new AtomicInteger();
        var a=query("a");
        var batch=InboxRefresh.start(Arrays.asList(a,a,query("b")), (q,callback)->{
            dispatched.incrementAndGet(); return cancelled::incrementAndGet;
        },()->fail("No unsolicited completion"));
        assertEquals(2,dispatched.get()); batch.cancel(); batch.cancel(); assertEquals(2,cancelled.get());
    }
    @Test public void cancelSuppressesLateCallbacksButNotUnrelatedListener() {
        List<CommentSyncCoordinator.Callback> callbacks=new ArrayList<>(); AtomicInteger changes=new AtomicInteger();
        var own=InboxRefresh.start(List.of(query("a")), (q,cb)->{ callbacks.add(cb);return ()->{}; },changes::incrementAndGet);
        var other=InboxRefresh.start(List.of(query("a")), (q,cb)->{ callbacks.add(cb);return ()->{}; },changes::incrementAndGet);
        own.cancel(); callbacks.get(0).complete(null); callbacks.get(1).complete(null);
        assertEquals(1,changes.get());other.cancel();
    }
    @Test public void failureAttachingSecondQueryReleasesFirstListener() {
        AtomicInteger cancelled=new AtomicInteger();
        assertThrows(IllegalStateException.class,()->InboxRefresh.start(List.of(query("a"),query("b")),(q,cb)->{
            if(q.channelId.equals("b"))throw new IllegalStateException("fixture"); return cancelled::incrementAndGet;
        },()->{})); assertEquals(1,cancelled.get());
    }
    @Test public void emptyInboxNeverDispatchesProvider() {
        InboxRefresh.start(Collections.emptyList(),(q,cb)->{fail("No query");return ()->{};},()->fail("No callback")).cancel();
    }
}
