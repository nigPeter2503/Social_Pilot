package com.socialpilot.app.data.repository.commentai;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.feature.CandidateDatabaseTest;
import okhttp3.mockwebserver.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Real candidate SQLite plus both production HTTP adapters; loopback HTTP and fake credentials only. */
public class ReplyHttpIntegrationDeviceTest extends CandidateDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db){SqlReplyStore.createCandidateSchema(db);}
    @Test public void facebookPostGetAndReceiptAreOneAction()throws Exception{exercise(false,200,"456",ReplyHttpFixture.TEXT,ReplyReadbackVerifier.Status.VERIFIED);}
    @Test public void instagramPostGetAndReceiptAreOneAction()throws Exception{exercise(true,200,"456",ReplyHttpFixture.TEXT,ReplyReadbackVerifier.Status.VERIFIED);}
    @Test public void readback404KeepsReceiptAndNeverResends()throws Exception{exercise(false,404,"456",ReplyHttpFixture.TEXT,ReplyReadbackVerifier.Status.UNAVAILABLE);}
    @Test public void wrongParentAndTextKeepMismatchReceiptWithoutResend()throws Exception{exercise(true,200,"999","changed",ReplyReadbackVerifier.Status.MISMATCH);}
    private void exercise(boolean ig,int code,String parent,String text,ReplyReadbackVerifier.Status expected)throws Exception{
        var c=ReplyHttpFixture.context(ig);var store=ReplyHttpFixture.store(db);var access=new SqlReplyDraftAccess(store);
        var draft=access.load("selection",c);assertNotNull(draft);assertTrue(access.save("selection",c,draft.revision(),1,ReplyHttpFixture.TEXT));
        var saved=access.load("selection",c);assertTrue(access.approve("selection",c,saved.revision(),saved.generation(),saved.text()));
        try(var loop=new ReplyHttpFixture.Loopback()){
            var server=loop.server;
            server.enqueue(new MockResponse().setBody("{\"id\":\"789\"}"));server.enqueue(new MockResponse().setResponseCode(code).setBody(ReplyHttpFixture.readBody(ig,parent,text)));
            var client=loop.client;MetaManualReplyTransport.Authority authority=x->new MetaManualReplyTransport.Grant(x.key(),"fixture-token");
            var dispatcher=new CandidateReplyDispatcher(store,new Object(),new MetaManualReplyTransport(client,authority,server.url("/")),new ReplyReadbackVerifier(new MetaReplyReader(client,authority,server.url("/"))));
            var sender=access.sender(dispatcher,"e104",(connection,attempt)->true);
            var result=sender.sendResult(c,saved.revision(),saved.generation(),saved.text());
            assertEquals(CandidateReplyDispatcher.Outcome.SUCCESS,result.outcome());assertEquals("789",result.replyId());assertEquals(expected,result.verification());
            var post=server.takeRequest();var get=server.takeRequest();assertEquals("POST",post.getMethod());assertEquals("/v27.0/456/"+(ig?"replies":"comments"),post.getPath());
            assertEquals(new okhttp3.FormBody.Builder().add("message",ReplyHttpFixture.TEXT).build().contentLength(),post.getBodySize());
            assertEquals("message=MO_PHONG%20%C2%B7%20ph%E1%BA%A3n%20h%E1%BB%93i%20%26%20exact",post.getBody().readUtf8());
            assertEquals("GET",get.getMethod());assertEquals("/v27.0/789",get.getRequestUrl().encodedPath());assertEquals(ig?"id,text,parent_id":"id,message,parent{id}",get.getRequestUrl().queryParameter("fields"));
            assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,sender.send(c,saved.revision(),saved.generation(),saved.text()));assertEquals(2,server.getRequestCount());
            reopen();var reopened=ReplyHttpFixture.store(db);assertEquals(result,reopened.receipt(c));
            assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_attempts"));assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_receipts"));
        }
    }
    @Test public void lostPostResponseBecomesUnknownAndNeverReadsOrPostsAgain()throws Exception{
        var c=ReplyHttpFixture.context(false);var store=ReplyHttpFixture.store(db);store.saveDraft("lost",c,0,1,ReplyHttpFixture.TEXT);store.approve("lost",1,1,ReplyHttpFixture.TEXT);
        try(var loop=new ReplyHttpFixture.Loopback()){
            var server=loop.server;
            server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));
            MetaManualReplyTransport.Authority authority=x->new MetaManualReplyTransport.Grant(x.key(),"fixture-token");var client=loop.client;
            var dispatcher=new CandidateReplyDispatcher(store,new Object(),new MetaManualReplyTransport(client,authority,server.url("/")),new ReplyReadbackVerifier(new MetaReplyReader(client,authority,server.url("/"))));
            var result=dispatcher.sendResult("lost",1,"lost-attempt",ReplyHttpFixture.identity(c),(connection,attempt)->true);
            assertEquals(CandidateReplyDispatcher.Outcome.UNKNOWN,result.outcome());assertNull(result.replyId());assertEquals(1,server.getRequestCount());
            assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,dispatcher.send("lost",1,"retry",ReplyHttpFixture.identity(c),(connection,attempt)->true));
            assertEquals(1,server.getRequestCount());assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));reopen();assertEquals(CandidateReplyDispatcher.Outcome.UNKNOWN,ReplyHttpFixture.store(db).receipt(c).outcome());
        }
    }
    @Test public void quotaRefusalRollsBackBeforeEitherHttpAdapter()throws Exception{
        var c=ReplyHttpFixture.context(false);var store=ReplyHttpFixture.store(db);store.saveDraft("denied",c,0,1,ReplyHttpFixture.TEXT);store.approve("denied",1,1,ReplyHttpFixture.TEXT);
        try(var loop=new ReplyHttpFixture.Loopback()){
            var server=loop.server;
            MetaManualReplyTransport.Authority authority=x->new MetaManualReplyTransport.Grant(x.key(),"fixture-token");var client=loop.client;
            var dispatcher=new CandidateReplyDispatcher(store,new Object(),new MetaManualReplyTransport(client,authority,server.url("/")),new ReplyReadbackVerifier(new MetaReplyReader(client,authority,server.url("/"))));
            assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,dispatcher.send("denied",1,"denied-attempt",ReplyHttpFixture.identity(c),(connection,attempt)->false));
            assertEquals(0,server.getRequestCount());assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_attempts"));assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_claims"));
        }
    }
}
