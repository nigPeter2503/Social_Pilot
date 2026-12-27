package com.socialpilot.app.data.repository.commentai;
import com.socialpilot.app.domain.commentai.*;
import com.google.gson.Gson;
import java.util.*;import java.util.concurrent.Executor;
import org.junit.Test;import static org.junit.Assert.*;
public class DurableReplyComposerTest {
 @Test public void manualSendPinsApprovalAndQueuedSelectionOrEditCancelsIt(){
  Queue io=new Queue(),ui=new Queue();Drafts d=new Drafts();int[] sends={0};
  var suggestions=new ReplyComposer.Suggestions(){public void start(CommentContext x,ReplyComposer.Callback cb){}public void cancel(){}};
  var composer=new DurableReplyComposer(d,suggestions,x->{},io,ui);
  composer.select("a",context());io.drain();ui.drain();composer.edit("exact");io.drain();ui.drain();
  composer.approve("exact");io.drain();ui.drain();
  ReplySendAccess sender=(ctx,r,g,text)->{sends[0]++;assertEquals("exact",text);assertEquals(d.row.revision(),r);return CandidateReplyDispatcher.Outcome.SUCCESS;};
  var outcomes=new ArrayList<CandidateReplyDispatcher.Outcome>();
  composer.send(sender,outcomes::add);composer.send(sender,outcomes::add);io.drain();ui.drain();
  assertEquals(1,sends[0]);assertTrue(outcomes.contains(CandidateReplyDispatcher.Outcome.SUCCESS));
  composer.send(sender,outcomes::add);composer.edit("changed");io.drain();ui.drain();assertEquals(1,sends[0]);
  composer.edit("exact");io.drain();ui.drain();composer.approve("exact");io.drain();ui.drain();
  composer.send(sender,outcomes::add);composer.select("b",null);io.drain();ui.drain();assertEquals(1,sends[0]);
  assertEquals("b",composer.state().selectionKey());
 }
 @Test public void lostAuthorityBeforeQueuedSuggestionDoesNotCallAi(){
  Queue io=new Queue(),ui=new Queue();Drafts d=new Drafts();int[] calls={0};var s=new ReplyComposer.Suggestions(){public void start(CommentContext c,ReplyComposer.Callback callback){calls[0]++;}public void cancel(){}};
  var c=new DurableReplyComposer(d,s,x->{},io,ui);c.select("a",context());io.drain();ui.drain();d.allowed=false;c.suggest();io.drain();ui.drain();assertEquals(0,calls[0]);assertFalse(c.state().canSuggest());
 }
 @Test public void closingFlushesAlreadyQueuedEditsAndLateAuthorityDoesNotReplaceTypedText(){
  Queue io=new Queue(),ui=new Queue();Drafts d=new Drafts();var s=new ReplyComposer.Suggestions(){public void start(CommentContext c,ReplyComposer.Callback cb){}public void cancel(){}};
  var c=new DurableReplyComposer(d,s,x->{},io,ui);c.select("a",context());io.drain();ui.drain();c.edit("queued edit");c.close();io.drain();ui.drain();assertNotNull(d.row);assertEquals("queued edit",d.row.text());
  var b=new DurableReplyComposer(d,s,x->{},io,ui);b.select("a",null);b.edit("typed while resolving");io.drain();ui.drain();b.select("a",context());io.drain();ui.drain();assertEquals("typed while resolving",b.state().text());assertEquals("typed while resolving",d.row.text());
 }
 static class Queue implements Executor {ArrayDeque<Runnable> q=new ArrayDeque<>();public void execute(Runnable r){q.add(r);}void drain(){while(!q.isEmpty())q.remove().run();}}
 static class Drafts implements ReplyDraftAccess {
  Draft row;boolean allowed=true;int writes,approvals;
  public boolean current(CommentContext c){return allowed;}
  public Draft load(String key,CommentContext c){return allowed?row:null;}
  public boolean save(String key,CommentContext c,long expected,long generation,String text){if(!allowed||expected!=(row==null?0:row.revision()))return false;row=new Draft(expected+1,generation,text);writes++;return true;}
  public boolean approve(String key,CommentContext c,long rev,long gen,String text){approvals++;return allowed&&row!=null&&row.revision()==rev&&row.generation()==gen&&row.text().equals(text);}
 }
 CommentContext context(){return new CommentContext("FACEBOOK","PAGE","qa-account","qa-channel",1,"qa-local","qa-native","qa-comment","qa-query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","test-source","test-content","test-tone","post","comment","tone","en");}
 @Test public void durableEditRestoreAndExactApprovalDoNotResurrectOldText(){
  Queue io=new Queue(),ui=new Queue();Drafts drafts=new Drafts();int[] ai={0};var s=new ReplyComposer.Suggestions(){public void start(CommentContext c,ReplyComposer.Callback cb){ai[0]++;}public void cancel(){}};
  var c=new DurableReplyComposer(drafts,s,x->{},io,ui);c.select("draft",context());io.drain();ui.drain();c.edit(" exact 😀 ");io.drain();ui.drain();c.approve("wrong");io.drain();ui.drain();assertEquals(0,drafts.approvals);
  c.approve(" exact 😀 ");io.drain();ui.drain();assertEquals(ReplyComposer.Status.APPROVED,c.state().status());c.edit("new");io.drain();ui.drain();assertEquals(ReplyComposer.Status.EDITING,c.state().status());c.close();io.drain();ui.drain();
  var b=new DurableReplyComposer(drafts,s,x->{},io,ui);b.select("draft",context());io.drain();ui.drain();assertEquals("new",b.state().text());assertEquals(2,drafts.row.revision());assertEquals(0,ai[0]);
 }
 @Test public void missingAuthorityAndCancelledQueuedSuggestionNeverDispatchOrPersist(){
  Queue io=new Queue(),ui=new Queue();Drafts d=new Drafts();int[] ai={0};var s=new ReplyComposer.Suggestions(){public void start(CommentContext c,ReplyComposer.Callback cb){ai[0]++;}public void cancel(){}};
  var c=new DurableReplyComposer(d,s,x->{},io,ui);c.select("missing",null);c.edit("editable");c.suggest();c.approve("editable");io.drain();ui.drain();assertEquals(0,d.writes);assertEquals(0,d.approvals);assertEquals(0,ai[0]);
  c.select("verified",context());io.drain();ui.drain();c.suggest();c.cancel();io.drain();ui.drain();assertEquals(0,ai[0]);
 }
 @Test public void oldUiAndReadAreDroppedOnReselectAndConflictDoesNotOverwrite(){
  Queue io=new Queue(),ui=new Queue();Drafts d=new Drafts();var s=new ReplyComposer.Suggestions(){public void start(CommentContext c,ReplyComposer.Callback cb){}public void cancel(){}};
  var c=new DurableReplyComposer(d,s,x->{},io,ui);c.select("a",context());c.select("b",null);io.drain();ui.drain();assertEquals("b",c.state().selectionKey());assertFalse(c.state().canApprove());
  c.select("a",context());io.drain();ui.drain();d.allowed=false;c.edit("must keep");io.drain();ui.drain();assertEquals("must keep",c.state().text());assertEquals(ReplyComposer.Status.STALE,c.state().status());assertEquals(0,d.writes);
 }
}
