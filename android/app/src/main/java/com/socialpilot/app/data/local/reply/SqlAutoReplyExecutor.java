package com.socialpilot.app.data.local.reply;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.domain.commentai.ReplyDispatchFence;
import com.socialpilot.app.domain.autoreply.QuotaProtocol;
import java.util.Objects;import java.util.concurrent.atomic.AtomicBoolean;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;
/** Candidate orchestration only. No production transport/worker is registered. */
public final class SqlAutoReplyExecutor {
 public enum Result { BLOCKED,SUCCESS,UNKNOWN,STORAGE_UNAVAILABLE }
 public interface Completion { void complete(boolean confirmedSuccess); }
 /** Adapter must verify the exact reply/parent readback before reporting success. */
 public interface Transport { void send(SqlReplyStore.ApprovedReply approved,Completion result); }
 public interface Observer { void completed(Result result); }
 private final SupportSQLiteDatabase db;private final SqlAutoReplyAdmission gate;private final SqlReplyStore replies;private final SqlQuotaStore quota;private final Transport transport;
 public SqlAutoReplyExecutor(SupportSQLiteDatabase db,SqlAutoReplyAdmission gate,SqlReplyStore replies,SqlQuotaStore quota,Transport transport){
  this.db=Objects.requireNonNull(db);this.gate=Objects.requireNonNull(gate);this.replies=Objects.requireNonNull(replies);this.quota=Objects.requireNonNull(quota);this.transport=Objects.requireNonNull(transport);
  if(!gate.usesDatabase(db)||!replies.usesDatabase(db)||!quota.usesDatabase(db))throw new IllegalArgumentException("One shared SQLite connection required");
 }
 public boolean execute(SqlReplyStore.Ticket reserved,Observer observer){
  Objects.requireNonNull(observer);final SqlReplyStore.Ticket dispatch;
  try{dispatch=gate.beginDispatch(reserved);}catch(RuntimeException storage){observer.completed(Result.STORAGE_UNAVAILABLE);return false;}
  if(dispatch==null){observer.completed(Result.BLOCKED);return false;}
  AtomicBoolean once=new AtomicBoolean();Completion finish=success->{if(!once.compareAndSet(false,true))return;
   try{boolean settled=transaction(db,()->{
      var changed=replies.transition(dispatch,success?ReplyDispatchFence.Event.CONFIRMED_SUCCESS:ReplyDispatchFence.Event.LOST_RESULT);if(changed==null)return false;
      if(!quota.settle(dispatch.attemptId(),success?QuotaProtocol.Outcome.SUCCESS:QuotaProtocol.Outcome.UNCERTAIN,false))throw new Conflict();return true;
   });observer.completed(settled?(success?Result.SUCCESS:Result.UNKNOWN):Result.UNKNOWN);
   }catch(RuntimeException storage){observer.completed(Result.STORAGE_UNAVAILABLE);}
  };
  try{var payload=replies.dispatchPayload(dispatch);if(payload==null){finish.complete(false);return false;}transport.send(payload,finish);return true;}
  catch(RuntimeException uncertain){finish.complete(false);return false;}
 }
}
