package com.socialpilot.app.data.repository.commentai;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.feature.CandidateDatabaseTest;
import okhttp3.mockwebserver.MockResponse;
import org.junit.Test;
import static org.junit.Assert.*;

/** Shared receipt/readback backport, with production HTTP adapters and fixture credentials only. */
public class AutoReplyReceiptHttpDeviceTest extends CandidateDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){SqlReplyStore.createCandidateSchema(db);}
    @Test public void exactReadbackKeepsProviderReceiptAndPreventsResend() throws Exception { exercise(200,ReplyReadbackVerifier.Status.VERIFIED); }
    @Test public void unavailableReadbackKeepsProviderReceiptAndPreventsResend() throws Exception { exercise(404,ReplyReadbackVerifier.Status.UNAVAILABLE); }
    private void exercise(int code,ReplyReadbackVerifier.Status expected) throws Exception {
        var store=ReplyHttpFixture.store(db);var c=ReplyHttpFixture.context(false);
        assertTrue(store.saveDraft("receipt",c,0,1,"exact"));assertTrue(store.approve("receipt",1,1,"exact"));
        try(var loop=new ReplyHttpFixture.Loopback()){
            loop.server.enqueue(new MockResponse().setBody("{\"id\":\"789\"}"));
            loop.server.enqueue(new MockResponse().setResponseCode(code).setBody(ReplyHttpFixture.readBody(false,"456","exact")));
            MetaManualReplyTransport.Authority authority=x->new MetaManualReplyTransport.Grant(x.key(),"fixture-token");
            var sender=new CandidateReplyDispatcher(store,new Object(),new MetaManualReplyTransport(loop.client,authority,loop.server.url("/")),
                    new ReplyReadbackVerifier(new MetaReplyReader(loop.client,authority,loop.server.url("/"))));
            var result=sender.sendResult("receipt",1,"receipt-attempt",ReplyHttpFixture.identity(c),(connection,id)->true);
            assertEquals(CandidateReplyDispatcher.Outcome.SUCCESS,result.outcome());assertEquals("789",result.replyId());assertEquals(expected,result.verification());
            assertEquals(result,store.receipt(c));
            assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,sender.send("receipt",1,"retry",ReplyHttpFixture.identity(c),(connection,id)->true));
            assertEquals(2,loop.server.getRequestCount());
        }
        reopen();assertEquals("789",ReplyHttpFixture.store(db).receipt(c).replyId());
    }
}
