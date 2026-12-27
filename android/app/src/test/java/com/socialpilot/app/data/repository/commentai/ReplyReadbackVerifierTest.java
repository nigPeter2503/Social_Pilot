package com.socialpilot.app.data.repository.commentai;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.domain.commentai.CommentContext;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReplyReadbackVerifierTest {
    private final CommentContext c=new CommentContext("FACEBOOK","PAGE","account","channel",1,"local","post","parent","query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1","c1","t1","post","comment","friendly","vi");
    private final SqlReplyStore.ApprovedReply approved=new SqlReplyStore.ApprovedReply(c,"Tiếng Việt & exact");
    @Test public void exactReplyParentContextAndUnicodeAreVerified(){
        assertEquals(ReplyReadbackVerifier.Status.VERIFIED,new ReplyReadbackVerifier((p,id)->new ReplyReadbackVerifier.Observation(c.key(),id,"parent",p.exactText())).verify(approved,"123"));
    }
    @Test public void wrongIdParentTextOrContextNeverVerify(){
        for(var observation:new ReplyReadbackVerifier.Observation[]{
            new ReplyReadbackVerifier.Observation(c.key(),"other","parent",approved.exactText()),
            new ReplyReadbackVerifier.Observation(c.key(),"123","wrong",approved.exactText()),
            new ReplyReadbackVerifier.Observation(c.key(),"123","parent","changed"),
            new ReplyReadbackVerifier.Observation("stale","123","parent",approved.exactText())})
            assertEquals(ReplyReadbackVerifier.Status.MISMATCH,new ReplyReadbackVerifier((p,id)->observation).verify(approved,"123"));
    }
    @Test public void absentAndNetworkErrorAreUnavailableWithoutRetry(){
        var calls=new int[1];
        var verifier=new ReplyReadbackVerifier((p,id)->{calls[0]++;throw new java.io.IOException("fixture");});
        assertEquals(ReplyReadbackVerifier.Status.UNAVAILABLE,verifier.verify(approved,"123"));assertEquals(1,calls[0]);
        assertEquals(ReplyReadbackVerifier.Status.UNAVAILABLE,new ReplyReadbackVerifier((p,id)->null).verify(approved,"123"));
        assertEquals(ReplyReadbackVerifier.Status.UNAVAILABLE,verifier.verify(approved,null));assertEquals(1,calls[0]);
    }
}
