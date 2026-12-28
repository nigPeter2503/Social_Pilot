package com.socialpilot.app.data.repository.commentai;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.feature.CandidateDatabaseTest;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.mockwebserver.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Loopback HTTPS, synthetic credentials, real SQLite. No live API or production wiring. */
public class ReplyL1DeviceTest extends CandidateDatabaseTest {
    protected void featureSchema(SupportSQLiteDatabase db) { SqlReplyStore.createCandidateSchema(db); }

    @Test public void pendingHttpDoesNotBlockDisconnectAndLateReceiptCannotRestoreContent() throws Exception {
        var context = ReplyHttpFixture.context(false);
        var current = new AtomicBoolean(true);
        var store = new SqlReplyStore(db, c -> current.get(), a ->
                new SqlReplyStore.ProtectedIdentity("action", "target"));
        assertTrue(store.saveDraft("l1",context,0,1,"exact"));
        assertTrue(store.approve("l1",1,1,"exact"));
        var scopeLock = new Object();
        var arrived = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var workers = Executors.newFixedThreadPool(2);
        try (var loop = new ReplyHttpFixture.Loopback()) {
            loop.server.setDispatcher(new Dispatcher() {
                public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                    arrived.countDown();
                    if (!release.await(10,TimeUnit.SECONDS)) return new MockResponse().setResponseCode(504);
                    return new MockResponse().setBody("{\"id\":\"789\"}");
                }
            });
            var transport = new MetaManualReplyTransport(loop.client,c -> {
                assertFalse(Thread.holdsLock(scopeLock));
                assertFalse(db.inTransaction());
                return new MetaManualReplyTransport.Grant(c.key(),"fixture-token");
            },loop.server.url("/"));
            var sender = new CandidateReplyDispatcher(store,scopeLock,transport);
            var sending = workers.submit(() -> sender.sendResult("l1",1,"attempt-l1",
                    ReplyHttpFixture.identity(context),(connection,id)->true));
            // Arrival proves a request actually left the client before revoke.
            assertTrue(arrived.await(5,TimeUnit.SECONDS));
            try {
                workers.submit(() -> {
                    synchronized(scopeLock) { current.set(false); store.deleteRetired(context.channelId,1); }
                }).get(2,TimeUnit.SECONDS);
            } finally { release.countDown(); }
            assertEquals(CandidateReplyDispatcher.Outcome.UNKNOWN,sending.get(5,TimeUnit.SECONDS).outcome());
            assertEquals(1,loop.server.getRequestCount());
            assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
            assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
            assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims"));
        } finally { release.countDown(); workers.shutdownNow(); }
    }

    @Test public void revokeDuringPreparationProducesZeroRequests() throws Exception {
        var context=ReplyHttpFixture.context(false);
        var current=new AtomicBoolean(true);
        var store=new SqlReplyStore(db,c->current.get(),a->new SqlReplyStore.ProtectedIdentity("action","target"));
        assertTrue(store.saveDraft("before",context,0,1,"exact"));
        assertTrue(store.approve("before",1,1,"exact"));
        var lock=new Object();var prepared=new CountDownLatch(1);var release=new CountDownLatch(1);
        var pool=Executors.newSingleThreadExecutor();
        try(var loop=new ReplyHttpFixture.Loopback()){
            var http=new MetaManualReplyTransport(loop.client,c->new MetaManualReplyTransport.Grant(c.key(),"fixture-token"),loop.server.url("/"));
            CandidateReplyDispatcher.Transport transport=p->{
                var pending=http.prepare(p);
                prepared.countDown();assertTrue(release.await(5,TimeUnit.SECONDS));return pending;
            };
            var sender=new CandidateReplyDispatcher(store,lock,transport);
            var result=pool.submit(()->sender.send("before",1,"attempt-before",ReplyHttpFixture.identity(context),(connection,id)->true));
            assertTrue(prepared.await(5,TimeUnit.SECONDS));
            synchronized(lock){current.set(false);store.deleteRetired(context.channelId,1);}
            release.countDown();
            assertEquals(CandidateReplyDispatcher.Outcome.BLOCKED,result.get(5,TimeUnit.SECONDS));
            assertEquals(0,loop.server.getRequestCount());
            assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_attempts"));
        }finally{release.countDown();pool.shutdownNow();}
    }

    @Test public void cancellationAfterHandoffKeepsUnknownAndRejectsLateSuccess() throws Exception {
        var c=ReplyHttpFixture.context(false);var store=ReplyHttpFixture.store(db);
        assertTrue(store.saveDraft("cancel",c,0,1,"exact"));assertTrue(store.approve("cancel",1,1,"exact"));
        var sent=new CountDownLatch(1);var finished=new CountDownLatch(1);
        var callback=new java.util.concurrent.atomic.AtomicReference<CandidateReplyDispatcher.Completion>();
        var outcome=new java.util.concurrent.atomic.AtomicReference<CandidateReplyDispatcher.Outcome>();
        var sender=new CandidateReplyDispatcher(store,new Object(),p->completion->{callback.set(completion);sent.countDown();});
        var thread=new Thread(()->{try{outcome.set(sender.send("cancel",1,"attempt-cancel",ReplyHttpFixture.identity(c),(connection,id)->true));}finally{finished.countDown();}});
        thread.start();assertTrue(sent.await(5,TimeUnit.SECONDS));thread.interrupt();
        assertTrue(finished.await(5,TimeUnit.SECONDS));
        callback.get().complete("789");callback.get().complete("789");
        assertEquals(CandidateReplyDispatcher.Outcome.UNKNOWN,outcome.get());
        assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
        reopen();assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims"));
    }

    @Test public void pendingReadbackDoesNotBlockRetirementOrRestoreReceipt() throws Exception {
        var c=ReplyHttpFixture.context(false);var store=ReplyHttpFixture.store(db);var lock=new Object();
        assertTrue(store.saveDraft("read",c,0,1,"exact"));assertTrue(store.approve("read",1,1,"exact"));
        var reading=new CountDownLatch(1);var release=new CountDownLatch(1);var pool=Executors.newFixedThreadPool(2);
        var verifier=new ReplyReadbackVerifier((p,id)->{
            assertFalse(Thread.holdsLock(lock));reading.countDown();assertTrue(release.await(5,TimeUnit.SECONDS));
            return new ReplyReadbackVerifier.Observation(c.key(),id,c.nativeCommentId,"exact");
        });
        try{
            var sender=new CandidateReplyDispatcher(store,lock,p->completion->completion.complete("789"),verifier);
            var future=pool.submit(()->sender.sendResult("read",1,"attempt-read",ReplyHttpFixture.identity(c),(connection,id)->true));
            assertTrue(reading.await(5,TimeUnit.SECONDS));
            pool.submit(()->{synchronized(lock){store.deleteRetired(c.channelId,1);}}).get(2,TimeUnit.SECONDS);
            release.countDown();assertEquals(CandidateReplyDispatcher.Outcome.SUCCESS,future.get(5,TimeUnit.SECONDS).outcome());
            assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
            assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        }finally{release.countDown();pool.shutdownNow();}
    }
}
