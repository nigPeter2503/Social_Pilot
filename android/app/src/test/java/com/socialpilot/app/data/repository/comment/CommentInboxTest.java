package com.socialpilot.app.data.repository.comment;

import com.google.gson.Gson;
import com.socialpilot.app.data.local.comment.*;
import com.socialpilot.app.data.remote.social.CommentPageRequest;
import com.socialpilot.app.domain.contract.social.ConnectionStatus;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** MO_PHONG projection inputs only. No provider or production Room claims. */
public class CommentInboxTest {
    private final Gson json = new Gson();
    private CommentPageRequest query(String channel, int size) {
        return new CommentPageRequest(CommentPageRequest.Account.FACEBOOK_PAGE, channel, 1,
                "account", "external", CommentPageRequest.Target.POST, "external", null,
                CommentPageRequest.Query.FB_TOPLEVEL, size, null, "v27.0", null);
    }
    private StoredComment row(String channel, String id, String post, Long time) {
        String payload = "{\"localPostId\":\""+post+"\",\"createdAt\":"+time+",\"observation\":{"
                +"\"scope\":{\"platform\":\"FACEBOOK\",\"channelId\":\""+channel+"\",\"connectionRevision\":1},"
                +"\"postId\":\"external\",\"commentId\":\""+id+"\",\"syncedAt\":9}}";
        return json.fromJson(payload, StoredComment.class);
    }
    private CommentRepository.View view(StoredComment... rows) {
        return new CommentRepository.View(CommentRepository.State.OFFLINE_CACHED, false,
                ConnectionStatus.CONNECTED, Arrays.asList(rows), null, null, null, null, 123L,
                CommentRepository.Freshness.STALE, null, null, null, null, null);
    }
    @Test public void identicalNativeIdsAcrossChannelsStaySeparateAndOverlapDeduplicates() {
        var a=query("a", 1); var b=query("b", 1); var overlap=query("a", 2);
        var result=CommentInbox.load(Arrays.asList(a,b,overlap), new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),
                (q,h) -> view(row(q.channelId,"same","local-"+q.channelId,5L)));
        assertEquals(2,result.rows().size()); assertEquals(3,result.threads().size());
        assertEquals("a",result.rows().get(0).query().channelId);
    }
    @Test public void channelAndLocalPostFilterReturnExactSet() {
        var result=CommentInbox.load(Arrays.asList(query("a",1),query("b",1)),
                new CommentInbox.Filter("a","wanted",CommentStore.Handled.UNHANDLED), (q,h) -> {
                    assertEquals("a",q.channelId); assertEquals(CommentStore.Handled.UNHANDLED,h);
                    return view(row("a","yes","wanted",1L),row("a","no","other",2L));
                });
        assertEquals(1,result.rows().size()); assertEquals("yes",result.rows().get(0).comment().observation.commentId);
    }
    @Test public void emptyFilteredRowsKeepStreamFreshnessAndStatus() {
        var result=CommentInbox.load(List.of(query("a",1)),new CommentInbox.Filter(null,"missing",CommentStore.Handled.HANDLED),
                (q,h) -> view());
        assertTrue(result.rows().isEmpty()); assertEquals(123L,(long)result.threads().get(0).view().lastCompleteSyncAt());
        assertEquals(CommentRepository.State.OFFLINE_CACHED,result.threads().get(0).view().state());
    }
    @Test(expected=IllegalStateException.class) public void crossScopeRowsFailClosed() {
        CommentInbox.load(List.of(query("a",1)),new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),
                (q,h) -> view(row("foreign","id","local",1L)));
    }
    @Test public void newestCreationFirstMissingDatesLastAndOutputImmutable() {
        var result=CommentInbox.load(List.of(query("a",1)),new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),
                (q,h) -> view(row("a","unknown","local",null),row("a","old","local",1L),row("a","new","local",5L)));
        assertEquals("new",result.rows().get(0).comment().observation.commentId);
        assertEquals("unknown",result.rows().get(2).comment().observation.commentId);
        assertThrows(UnsupportedOperationException.class,()->result.rows().clear());
    }
    @Test(expected=IllegalStateException.class) public void duplicateKeyWithDifferentParentFailsClosed() {
        CommentInbox.load(List.of(query("a",1)),new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),
                (q,h) -> view(row("a","id","first",1L),row("a","id","other",2L)));
    }
    @Test public void platformAndRevisionArePartOfIdentity() {
        var fb=query("a",1);
        var ig=new CommentPageRequest(CommentPageRequest.Account.INSTAGRAM_PROFESSIONAL,"a",1,"account","external",
                CommentPageRequest.Target.POST,"external",null,CommentPageRequest.Query.IG_COMMENTS,1,null,"v27.0",null);
        var newer=new CommentPageRequest(CommentPageRequest.Account.FACEBOOK_PAGE,"a",2,"account","external",
                CommentPageRequest.Target.POST,"external",null,CommentPageRequest.Query.FB_TOPLEVEL,1,null,"v27.0",null);
        var result=CommentInbox.load(List.of(fb,ig,newer),new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),(q,h)->{
            String payload=json.toJson(row("a","same","local",null)).replace("FACEBOOK",q.platform.name())
                    .replace("\"connectionRevision\":1","\"connectionRevision\":"+q.connectionRevision);
            return view(json.fromJson(payload,StoredComment.class));
        }); assertEquals(3,result.rows().size());
    }
    @Test public void selectionCarriesScopeQueryStatusAndRejectsOldRows() {
        var result=CommentInbox.load(List.of(query("a",1)),new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),
                (q,h)->view(row("a","id","local",null)));
        var selected=CommentInbox.select(result,result.rows().get(0));
        assertEquals("a",selected.query().channelId);assertEquals("local",selected.comment().localPostId);
        assertEquals(123L,(long)selected.status().lastCompleteSyncAt());
        var empty=new CommentInbox.Snapshot(result.threads(),Collections.emptyList());
        assertThrows(IllegalArgumentException.class,()->CommentInbox.select(empty,result.rows().get(0)));
    }
    @Test(expected=IllegalStateException.class) public void conflictingKnownParentsCannotBeDeduplicated() {
        StoredComment first=json.fromJson(json.toJson(row("a","id","local",null)).replace("\"observation\"",
                "\"parentState\":\"KNOWN\",\"parentCommentId\":\"first\",\"observation\""),StoredComment.class);
        StoredComment second=json.fromJson(json.toJson(first).replace("first","second"),StoredComment.class);
        CommentInbox.load(List.of(query("a",1)),new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),(q,h)->view(first,second));
    }
}
