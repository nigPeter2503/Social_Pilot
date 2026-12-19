package com.socialpilot.app.data.repository.commentai;
import com.socialpilot.app.domain.commentai.CommentContext;
/** IO-only durable draft port. It does not grant send authority or install a schema. */
public interface ReplyDraftAccess {
 record Draft(long revision,long generation,String text) {}
 boolean current(CommentContext context);
 Draft load(String key,CommentContext context);
 boolean save(String key,CommentContext context,long expectedRevision,long generation,String exactText);
 boolean approve(String key,CommentContext context,long revision,long generation,String exactText);
 static ReplyDraftAccess unavailable(){return new ReplyDraftAccess(){
  public boolean current(CommentContext c){return false;}
  public Draft load(String k,CommentContext c){return null;}
  public boolean save(String k,CommentContext c,long r,long g,String t){return false;}
  public boolean approve(String k,CommentContext c,long r,long g,String t){return false;}
 };}
}
