package com.socialpilot.app.domain.commentai;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReplyComposerTest {
    static class Suggestions implements ReplyComposer.Suggestions {
        ReplyComposer.Callback callback; int calls;
        public void start(CommentContext c,ReplyComposer.Callback callback){this.callback=callback;calls++;}
        public void cancel(){}
    }
    @Test public void missingAuthorityStillAllowsEditingButNeverApproval(){
        Suggestions s=new Suggestions();int[] writes={0};var c=new ReplyComposer(s,(ctx,text)->{writes[0]++;return true;},state->{});
        c.select("selected",null);c.edit("keep draft");c.suggest();c.approve("keep draft");
        assertEquals(0,s.calls);assertEquals(0,writes[0]);assertEquals("keep draft",c.state().text());
        c.cancel();c.select("selected",null);assertEquals("keep draft",c.state().text());
    }
    @Test public void editAndCancelSuppressOldSuggestionAndPreserveText(){
        Suggestions s=new Suggestions();var ctx=CommentCoreTest.context("a",1,CommentContext.Parent.ROOT);
        var c=new ReplyComposer(s,(x,text)->false,state->{});c.select("selected",ctx);c.suggest();var old=s.callback;
        c.edit("edited");old.complete(CommentResponse.parse(CommentCoreTest.response(ctx,true),ctx,true),null);
        assertEquals("edited",c.state().text());c.suggest();old=s.callback;c.cancel();old.complete(null,"late");
        assertEquals(ReplyComposer.Status.CANCELLED,c.state().status());assertEquals("edited",c.state().text());
    }
    @Test public void approvalPinsExactTextAndInvalidationBlocksIt(){
        Suggestions s=new Suggestions();String[] saved={null};var c=new ReplyComposer(s,(ctx,text)->{saved[0]=text;return true;},state->{});
        c.select("selected",CommentCoreTest.context("a",1,CommentContext.Parent.ROOT));c.edit("exact");c.approve("different");assertNull(saved[0]);
        c.approve("exact");assertEquals("exact",saved[0]);c.edit("new");assertEquals(ReplyComposer.Status.EDITING,c.state().status());
        c.invalidate();saved[0]=null;c.approve("new");assertNull(saved[0]);assertEquals("new",c.state().text());
    }
}
