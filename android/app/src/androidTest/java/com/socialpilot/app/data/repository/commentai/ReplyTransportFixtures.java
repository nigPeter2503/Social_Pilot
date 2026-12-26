package com.socialpilot.app.data.repository.commentai;
import com.socialpilot.app.data.local.reply.SqlAutoReplyExecutor;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
public final class ReplyTransportFixtures {
    public interface Reply {String send(SqlReplyStore.ApprovedReply payload) throws Exception;}
    public static CandidateReplyDispatcher.Transport immediate(Reply reply){return p->c->{
        try{c.complete(reply.send(p));}catch(RuntimeException e){throw e;}catch(Exception e){c.complete(null);}
    };}
    public static SqlAutoReplyExecutor.Transport auto(java.util.function.BiConsumer<SqlReplyStore.ApprovedReply,SqlAutoReplyExecutor.Completion> reply){
        return p->c->reply.accept(p,c::complete);
    }
}
