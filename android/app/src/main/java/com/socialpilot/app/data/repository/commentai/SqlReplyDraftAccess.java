package com.socialpilot.app.data.repository.commentai;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.domain.commentai.CommentContext;
import java.util.Objects;
public final class SqlReplyDraftAccess implements ReplyDraftAccess {
 private final SqlReplyStore store;
 private final java.util.Map<CommentContext,String> opened=java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
 public SqlReplyDraftAccess(SqlReplyStore store){this.store=Objects.requireNonNull(store);}
 public boolean current(CommentContext context){return store.current(context);}
 /** Weak session references do not retain discarded private contexts. Durable IDs are opaque UUIDs. */
 public Draft load(String key,CommentContext context){var draft=store.openDraft(context);if(draft==null)return null;opened.put(context,draft.id());return draft.draft();}
 public boolean save(String key,CommentContext context,long expected,long generation,String text){String id=opened.get(context);return id!=null&&store.saveDraft(id,context,expected,generation,text);}
 public boolean approve(String key,CommentContext context,long revision,long generation,String text){String id=opened.get(context);return id!=null&&store.approve(id,revision,generation,text);}
 public ReplySendAccess sender(CandidateReplyDispatcher dispatcher, String namespace, SqlReplyStore.Reservation reservation) {
  Objects.requireNonNull(dispatcher);Objects.requireNonNull(namespace);Objects.requireNonNull(reservation);
  return (context,revision,generation,exact)->{
   String id=opened.get(context);if(id==null)return CandidateReplyDispatcher.Outcome.BLOCKED;
   Draft current=store.loadDraft(id,context);
   if(current==null||current.revision()!=revision||current.generation()!=generation||!current.text().equals(exact))
    return CandidateReplyDispatcher.Outcome.BLOCKED;
   var identity=new com.socialpilot.app.domain.commentai.ReplyActionIdentity(namespace,
    com.socialpilot.app.domain.contract.social.Platform.valueOf(context.platform),
    com.socialpilot.app.domain.contract.social.AccountType.valueOf(context.accountType),
    context.accountId,context.nativePostId,context.thread,context.parent,context.parentId,context.nativeCommentId);
   return dispatcher.send(id,revision,java.util.UUID.randomUUID().toString(),identity,reservation);
  };
 }
}
