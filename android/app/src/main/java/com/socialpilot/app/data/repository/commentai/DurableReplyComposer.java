package com.socialpilot.app.data.repository.commentai;
import com.socialpilot.app.domain.commentai.*;
import java.util.*;import java.util.concurrent.Executor;
/** Serial IO controller; the UI never opens SQLite. Sending requires a separately bound IO port. */
public final class DurableReplyComposer implements AutoCloseable {
 private final ReplyDraftAccess drafts;private final Executor io,ui;private final ReplyComposer.Observer observer;
 private final ArrayDeque<Runnable> commands=new ArrayDeque<>();private boolean draining;
 private final ReplyComposer composer;private volatile long epoch,displayOperation,aiOperation;private volatile boolean closed;
 private volatile boolean sending;
 private volatile ReplyComposer.State visible=new ReplyComposer.State(null,"",ReplyComposer.Status.EDITING,null,false,false);
 private String key,lastSaved;private CommentContext context;private long revision,generation,workerEpoch,workerOperation;private boolean restoring,unboundEdits;
 public DurableReplyComposer(ReplyDraftAccess drafts,ReplyComposer.Suggestions suggestions,ReplyComposer.Observer observer,Executor io,Executor ui){
  this.drafts=Objects.requireNonNull(drafts);this.io=Objects.requireNonNull(io);this.ui=Objects.requireNonNull(ui);this.observer=Objects.requireNonNull(observer);
  composer=new ReplyComposer(new ReplyComposer.Suggestions(){
   public void start(CommentContext c,ReplyComposer.Callback cb){long e=epoch,a=aiOperation;if(!drafts.current(c)){cb.complete(null,"CONTEXT_UNAVAILABLE");return;}suggestions.start(c,(r,error)->enqueue(()->{if(!closed&&e==epoch&&a==aiOperation)cb.complete(r,error);}));}
   public void cancel(){suggestions.cancel();}
  },(c,text)->revision>0&&drafts.approve(key,c,revision,generation,text),this::changed);
 }
 public ReplyComposer.State state(){return visible;}
 public void select(String selection,CommentContext verified){
  if(closed)return;Objects.requireNonNull(selection);long e=++epoch,op=++displayOperation;++aiOperation;
  visible=new ReplyComposer.State(selection,selection.equals(visible.selectionKey())?visible.text():"",ReplyComposer.Status.EDITING,null,false,false);
  enqueue(()->{boolean retain=selection.equals(key)&&unboundEdits;String typed=composer.state().text();workerEpoch=e;workerOperation=op;restoring=true;key=selection;context=null;revision=0;generation=0;lastSaved=null;if(!retain)unboundEdits=false;
   try{context=verified!=null&&drafts.current(verified)?verified:null;var old=context==null?null:drafts.load(selection,context);if(old!=null){revision=old.revision();generation=old.generation();lastSaved=old.text();}
    composer.select(selection,context);if(retain)composer.edit(typed);else if(old!=null)composer.edit(old.text());
   }catch(RuntimeException unavailable){context=null;composer.select(selection,null);composer.invalidate();}
   finally{restoring=false;}if(retain&&verified!=null)changed(composer.state());publish(composer.state(),e,op);
  });
 }
 public void edit(String text){++aiOperation;command(()->{if(context==null)unboundEdits=true;composer.edit(text);});}
 public void suggest(){long a=++aiOperation;command(()->{if(!closed&&a==aiOperation){if(context!=null&&!drafts.current(context)){context=null;composer.invalidate();}else composer.suggest();}});}
 public void approve(String exact){long a=++aiOperation;command(()->{if(!closed&&a==aiOperation)composer.approve(exact);});}
 public boolean sending(){return sending;}
 public synchronized void send(ReplySendAccess sender,java.util.function.Consumer<CandidateReplyDispatcher.Outcome> callback){
  sendResult(sender,r->callback.accept(r.outcome()));
 }
 public synchronized void sendResult(ReplySendAccess sender,java.util.function.Consumer<ReplySendResult> callback){
  Objects.requireNonNull(sender);Objects.requireNonNull(callback);
  if(closed||sending||!sender.available()||visible.status()!=ReplyComposer.Status.APPROVED){
   ui.execute(()->callback.accept(ReplySendResult.of(CandidateReplyDispatcher.Outcome.BLOCKED)));return;
  }
  sending=true;long e=epoch,op=displayOperation;
  enqueue(()->{
   ReplySendResult outcome=ReplySendResult.of(CandidateReplyDispatcher.Outcome.BLOCKED);
   try{
    if(!closed&&e==epoch&&op==displayOperation&&context!=null&&drafts.current(context)
       &&composer.state().status()==ReplyComposer.Status.APPROVED)
     outcome=Objects.requireNonNull(sender.sendResult(context,revision,generation,composer.state().text()));
   }catch(RuntimeException uncertain){outcome=ReplySendResult.of(CandidateReplyDispatcher.Outcome.UNKNOWN);}
   var result=outcome;
   ui.execute(()->{sending=false;if(!closed&&e==epoch&&op==displayOperation)callback.accept(result);});
  });
 }
 public void cancel(){++aiOperation;command(composer::cancel);}
 public void invalidate(){++aiOperation;command(()->{context=null;composer.invalidate();});}
 private void command(Runnable task){if(closed)return;long e=epoch,op=++displayOperation;enqueue(()->{if(workerEpoch!=e)return;workerOperation=op;try{task.run();}catch(RuntimeException unavailable){context=null;composer.invalidate();}publish(composer.state(),e,op);});}
 private void changed(ReplyComposer.State state){
  if(restoring)return;
  if(context!=null&&!Objects.equals(lastSaved,state.text())&&state.status()!=ReplyComposer.Status.STALE){
   if(generation==Long.MAX_VALUE||revision==Long.MAX_VALUE||!drafts.save(key,context,revision,generation+1,state.text())){context=null;composer.invalidate();return;}
   generation++;revision++;lastSaved=state.text();unboundEdits=false;
  }
  publish(state,workerEpoch,workerOperation);
 }
 private void publish(ReplyComposer.State state,long e,long op){ui.execute(()->{if(!closed&&e==epoch&&op==displayOperation){visible=state;observer.changed(state);}});}
 private synchronized void enqueue(Runnable r){commands.add(r);if(!draining){draining=true;io.execute(this::drain);}}
 private void drain(){while(true){Runnable r;synchronized(this){r=commands.poll();if(r==null){draining=false;return;}}try{r.run();}catch(RuntimeException failure){context=null;composer.invalidate();}}}
 @Override public void close(){if(!closed){closed=true;++aiOperation;enqueue(composer::close);}}
}
