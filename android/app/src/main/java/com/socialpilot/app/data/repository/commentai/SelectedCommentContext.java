package com.socialpilot.app.data.repository.commentai;
import com.socialpilot.app.data.repository.comment.InboxRepository;
import com.socialpilot.app.data.remote.social.CommentRecord;
import com.socialpilot.app.domain.commentai.CommentContext;
import java.util.*;
public final class SelectedCommentContext {
 public enum Missing { INVALID_SELECTION,POST_CONTEXT,SCOPE_MISMATCH,CONFLICT,COMMENT_CONTENT,POST_CONTENT,SOURCE_PROVENANCE,SOURCE_VERSION,CONTENT_VERSION,TONE_VERSION,PARENT_PROOF,CURRENT_REPLY_AUTHORITY }
 public record Facts(String platform,String accountType,String accountId,String channelId,long revision,String localPostId,String nativePostId,String nativeCommentId,String query,String target,String thread,CommentRecord.ParentState parent,String parentId,String source,String commentSourceRef,long syncedAt,Long providerUpdatedAt,String postSourceRef,String ownershipRef,String postText,String observedCommentText,String displayCommentText,boolean retainedDisplay,com.socialpilot.app.domain.contract.social.ChannelCapability observedReplyCapability) {
  @Override public String toString(){return "SelectedCommentFacts[redacted]";}
 }
 /** Supplied by the authoritative producer/config, never derived from timestamps or sourceRef hashes. */
 public record Stamps(Facts observed,String sourceVersion,String contentVersion,String toneVersion,String tone,String language) {}
 public interface Authority { Stamps current(Facts facts); }
 public record Result(Facts facts,CommentContext context,Set<Missing> missing){public Result{missing=Collections.unmodifiableSet(EnumSet.copyOf(missing));}}
 public static Result resolve(InboxRepository.SelectedComment selected,Authority authority){
  EnumSet<Missing> missing=EnumSet.noneOf(Missing.class);
  if(selected==null||selected.selection()==null||selected.selection().query()==null||selected.selection().comment()==null||selected.selection().comment().observation==null){missing.add(Missing.INVALID_SELECTION);return new Result(null,null,missing);}
  var q=selected.selection().query();var stored=selected.selection().comment();var c=stored.observation;var p=selected.postContext();
  if(p==null||p.scope==null){missing.add(Missing.POST_CONTEXT);return new Result(null,null,missing);}
  if(q.platform!=p.scope.platform||q.account.type!=p.scope.accountType||!q.externalAccountId.equals(p.scope.externalAccountId)||!q.channelId.equals(p.scope.channelId)||q.connectionRevision!=p.scope.connectionRevision||!q.postId.equals(p.externalPostId)||!stored.localPostId.equals(p.id)||c.scope==null||c.scope.platform!=q.platform||!q.channelId.equals(c.scope.channelId)||c.scope.connectionRevision!=q.connectionRevision||!q.postId.equals(c.postId))missing.add(Missing.SCOPE_MISMATCH);
  if(stored.needsRefresh)missing.add(Missing.CONFLICT);
  if(c.contentState!=CommentRecord.ContentState.AVAILABLE||empty(c.message))missing.add(Missing.COMMENT_CONTENT);
  if(empty(p.content))missing.add(Missing.POST_CONTENT);
  if(empty(c.sourceRef)||empty(p.contentSourceRef)||empty(p.ownershipEvidenceRef)||c.source==null)missing.add(Missing.SOURCE_PROVENANCE);
  var facts=new Facts(q.platform.name(),q.account.type.name(),q.externalAccountId,q.channelId,q.connectionRevision,p.id,p.externalPostId,c.commentId,q.queryFingerprint,q.target.name(),q.threadId,c.parentState,c.parentCommentId,c.source==null?null:c.source.name(),c.sourceRef,c.syncedAt,c.providerUpdatedAt,p.contentSourceRef,p.ownershipEvidenceRef,p.content,c.message,stored.message,!Objects.equals(c.message,stored.message),selected.currentReplyCapability());
  Stamps stamps=null;
  if(missing.isEmpty()&&authority!=null)try{stamps=authority.current(facts);}catch(RuntimeException unavailable){missing.add(Missing.CURRENT_REPLY_AUTHORITY);}
  if(stamps==null||!facts.equals(stamps.observed())){missing.addAll(EnumSet.of(Missing.SOURCE_VERSION,Missing.CONTENT_VERSION,Missing.TONE_VERSION,Missing.PARENT_PROOF,Missing.CURRENT_REPLY_AUTHORITY));return new Result(facts,null,missing);}
  if(empty(stamps.sourceVersion()))missing.add(Missing.SOURCE_VERSION);if(empty(stamps.contentVersion()))missing.add(Missing.CONTENT_VERSION);if(empty(stamps.toneVersion())||empty(stamps.tone()))missing.add(Missing.TONE_VERSION);
  if(c.parentState==null||c.parentState==CommentRecord.ParentState.UNKNOWN)missing.add(Missing.PARENT_PROOF);
  if(!missing.isEmpty())return new Result(facts,null,missing);
  try{var parent=c.parentState==CommentRecord.ParentState.ROOT?CommentContext.Parent.ROOT:CommentContext.Parent.REPLY;
   return new Result(facts,new CommentContext(facts.platform(),facts.accountType(),facts.accountId(),facts.channelId(),facts.revision(),facts.localPostId(),facts.nativePostId(),facts.nativeCommentId(),facts.query(),facts.target(),facts.thread(),parent,facts.parentId(),facts.source(),stamps.sourceVersion(),stamps.contentVersion(),stamps.toneVersion(),facts.postText(),facts.observedCommentText(),stamps.tone(),stamps.language()),missing);
  }catch(IllegalArgumentException invalid){missing.add(Missing.INVALID_SELECTION);return new Result(facts,null,missing);}
 }
 private static boolean empty(String s){return s==null||s.trim().isEmpty();}
}
