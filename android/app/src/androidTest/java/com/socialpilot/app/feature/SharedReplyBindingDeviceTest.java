package com.socialpilot.app.feature;
import static com.socialpilot.app.data.repository.commentai.ReplyTransportFixtures.*;

import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.socialpilot.app.data.local.reply.*;
import com.socialpilot.app.domain.autoreply.*;
import com.socialpilot.app.domain.commentai.*;
import com.socialpilot.app.domain.contract.social.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;
import org.junit.runner.RunWith;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;
import static org.junit.Assert.*;

/** Real SQLite and shared lock, synthetic key/authority/provider. No production binding. */
@RunWith(AndroidJUnit4.class)
public class SharedReplyBindingDeviceTest extends CandidateDatabaseTest {
    private static final Instant DISCONNECT = Instant.parse("2026-12-22T00:00:00Z");
    @Override protected void featureSchema(SupportSQLiteDatabase connection) {
        SqlReplyStore.createCandidateSchema(connection);
        SqlQuotaStore.createCandidateSchema(connection);
        SqlAutoReplyConfig.createCandidateSchema(connection);
        SqlAutoReplyAdmission.createCandidateSchema(connection);
        connection.execSQL(ReplyBinding.MARKERS);
    }
    private ReplyStores stores() {
        return new ReplyStores(db, new SecretKeySpec(new byte[32], "HmacSHA256"), c -> true, b -> true);
    }
    private CommentContext context(String comment, long revision) {
        return context(comment,revision,"a");
    }
    private CommentContext context(String comment, long revision, String channel) {
        return new CommentContext("FACEBOOK","PAGE","owner",channel,revision,"local","native",
                comment,"query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","v1",
                "c1","t1","post","comment","friendly","en");
    }
    private QuotaProtocol.Bucket bucket() {
        return new QuotaProtocol.Bucket(new QuotaProtocol.Owner("qa",Platform.FACEBOOK,
                AccountType.PAGE,"owner","Asia/Ho_Chi_Minh"),"2026-12-22");
    }
    private ReplyActionIdentity identity(String comment) {
        return new ReplyActionIdentity("qa",Platform.FACEBOOK,AccountType.PAGE,"owner","native",
                null,CommentContext.Parent.ROOT,null,comment);
    }
    private final class Fixture {
        final ReplyStores stores = stores();
        final CommentContext context;
        final SqlAutoReplyConfig configs;
        final SqlAutoReplyAdmission gate;
        final SqlReplyStore.Ticket ticket;
        Fixture(String id) {
            context = context(id, 1);
            configs = stores.autoConfigs(new SqlAutoReplyConfig.Authority() {
                public boolean current(AutoReplyPolicy.Config c) { assertTrue(Thread.holdsLock(stores.binding.scopeLock)); return true; }
                public boolean reviewed(AutoReplyPolicy.Config c) { return true; }
            });
            configs.ensureDisabled("a","scope",1);
            var on = new AutoReplyPolicy.Config("a","scope",1,2,true,10,"eval",null,
                    Map.of(),"Asia/Ho_Chi_Minh");
            assertTrue(configs.save(on,1));
            gate = stores.autoGate(configs, cfg -> new SqlAutoReplyAdmission.Fresh(input(cfg),bucket()));
            assertSame(stores.binding.scopeLock, gate.scopeLock());
            assertTrue(stores.replies.saveDraft(id,context,0,10,"exact"));
            assertTrue(stores.replies.approve(id,1,10,"exact"));
            ticket = stores.replies.reserve(id,1,"attempt-"+id,identity(id),gate.reservation("a",1,
                    new AutoReplyPolicy().evaluate(on,input(on))));
            assertNotNull(ticket);
        }
        AutoReplyPolicy.Input input(AutoReplyPolicy.Config c) {
            return new AutoReplyPolicy.Input(context.key(),c.scope,1,c.version,AutoReplyPolicy.Label.PRAISE,
                    AutoReplyPolicy.Prior.NEVER,true,true,true,false,false,"eval",true,null,null,"exact",0);
        }
        SqlAutoReplyExecutor executor(java.util.function.BiConsumer<SqlReplyStore.ApprovedReply,SqlAutoReplyExecutor.Completion> transport) {
            return new SqlAutoReplyExecutor(db,gate,stores.replies,stores.quota,auto(transport));
        }
    }

    @Test public void manualFreshApprovalCanReplaceOnlyProvenUnsentCancellation() {
        var f=new Fixture("manual-cancel");
        f.stores.cancelBeforeDispatch(f.ticket);
        assertNull(f.stores.replies.reserveAfterUserApproval("manual-cancel",1,"same-approval",identity("manual-cancel"),f.stores.quota.reservation(bucket(),10)));
        assertTrue(f.stores.replies.saveDraft("fresh",f.context,0,20,"fresh text"));
        assertTrue(f.stores.replies.approve("fresh",1,20,"fresh text"));
        assertNull(f.stores.replies.reserve("fresh",1,"auto-retry",identity("manual-cancel"),f.stores.quota.reservation(bucket(),10)));
        var next=f.stores.replies.reserveAfterUserApproval("fresh",1,"manual-new",identity("manual-cancel"),f.stores.quota.reservation(bucket(),10));
        assertNotNull(next);assertTrue(next.casVersion()>f.ticket.casVersion());
        assertNull(f.stores.replies.transition(f.ticket,ReplyDispatchFence.Event.DISPATCH));
        assertNull(f.stores.replies.transition(f.ticket,ReplyDispatchFence.Event.LOST_RESULT));
        assertEquals(1,number(db,"SELECT reserved FROM quota_buckets"));
    }
    @Test public void manualReapprovalCannotReplaceUnknown() { reapprovalBlocked(false); }
    @Test public void manualReapprovalCannotReplaceRetirementMarker() { reapprovalBlocked(true); }
    private void reapprovalBlocked(boolean retired) {
            String id=retired?"retired-block":"unknown-block";
            var f=new Fixture(id);
            if(retired)f.stores.retire("a",1,DISCONNECT,f.gate);
            else {var sent=f.gate.beginDispatch(f.ticket);assertNotNull(sent);f.stores.settleDispatched(sent,null);}
            String draft=id+"-fresh";
            assertTrue(f.stores.replies.saveDraft(draft,f.context,0,30,"new confirmation"));
            assertTrue(f.stores.replies.approve(draft,1,30,"new confirmation"));
            assertNull(f.stores.replies.reserveAfterUserApproval(draft,1,id+"-retry",identity(id),f.stores.quota.reservation(bucket(),10)));
    }

    @Test public void exactReceiptAndQuotaCommitOnceAndSurviveReopen() {
        var f = new Fixture("success");
        var results = new ArrayList<SqlAutoReplyExecutor.Result>();
        var sends = new AtomicInteger();
        var executor = f.executor((payload, callback) -> {
            assertTrue(Thread.holdsLock(f.stores.binding.scopeLock));
            assertFalse(db.inTransaction());
            assertEquals("exact",payload.exactText());
            sends.incrementAndGet();
            callback.complete("verified-123");
            callback.complete(null);
        });
        assertTrue(executor.execute(f.ticket, results::add));
        assertFalse(executor.execute(f.ticket, results::add));
        assertEquals(1,sends.get());
        assertEquals(SqlAutoReplyExecutor.Result.SUCCESS,results.get(0));
        assertEquals(1,number(db,"SELECT used FROM quota_buckets"));
        assertEquals(0,number(db,"SELECT reserved FROM quota_buckets"));
        reopen();
        assertEquals("verified-123",text(db,"SELECT replyId FROM reply_receipts"));
        assertEquals("SUCCESS",text(db,"SELECT state FROM reply_claims"));
        assertEquals("USED",text(db,"SELECT state FROM quota_reservations"));
    }

    @Test public void policyChangedBeforeDispatchReleasesOnlyTheRevokedReservation() {
        var f = new Fixture("off");
        assertTrue(f.configs.save(new AutoReplyPolicy.Config("a","scope",1,3,false,10,"eval",null,
                Map.of(),"Asia/Ho_Chi_Minh"),2));
        var sends = new AtomicInteger();
        assertFalse(f.executor((p,c) -> sends.incrementAndGet()).execute(f.ticket,
                r -> assertEquals(SqlAutoReplyExecutor.Result.BLOCKED,r)));
        assertEquals(0,sends.get());
        assertEquals("REVOKED",text(db,"SELECT state FROM reply_claims"));
        assertEquals("RELEASED",text(db,"SELECT state FROM quota_reservations"));
        assertEquals(0,f.stores.quota.held(bucket()));
    }

    @Test public void receiptFailureRollsBackSuccessAndQuotaThenRecoveryHoldsUnknown() {
        var f = new Fixture("rollback");
        db.execSQL("CREATE TRIGGER fail_receipt BEFORE INSERT ON reply_receipts BEGIN SELECT RAISE(ABORT,'fixture'); END");
        var results = new ArrayList<SqlAutoReplyExecutor.Result>();
        assertTrue(f.executor((p,c) -> c.complete("verified-123")).execute(f.ticket,results::add));
        assertEquals(List.of(SqlAutoReplyExecutor.Result.STORAGE_UNAVAILABLE),results);
        assertEquals("DISPATCHING",text(db,"SELECT state FROM reply_claims"));
        assertEquals("RESERVED",text(db,"SELECT state FROM quota_reservations"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
        reopen();
        stores().recover(10);
        assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims"));
        assertEquals("UNKNOWN",text(db,"SELECT state FROM quota_reservations"));
        assertEquals(1,stores().quota.held(bucket()));
    }

    @Test public void revokeWinningSharedLockPreventsAnyHandoff() throws Exception {
        var f = new Fixture("revoke");
        var sends = new AtomicInteger();
        var started = new CountDownLatch(1);
        var pool = Executors.newSingleThreadExecutor();
        Future<Boolean> future;
        try {
            synchronized(f.stores.binding.scopeLock) {
                future = pool.submit(() -> { started.countDown(); return f.executor((p,c) -> sends.incrementAndGet())
                        .execute(f.ticket,r -> assertEquals(SqlAutoReplyExecutor.Result.BLOCKED,r)); });
                assertTrue(started.await(5,TimeUnit.SECONDS));
                assertTrue(f.stores.retire("a",1,DISCONNECT,f.gate));
            }
            assertFalse(future.get(10,TimeUnit.SECONDS));
            assertEquals(0,sends.get());
            assertEquals("REVOKED",text(db,"SELECT state FROM reply_claims"));
            assertEquals("RELEASED",text(db,"SELECT state FROM quota_reservations"));
            assertEquals(0,f.stores.quota.held(bucket()));
            assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
            assertEquals(1,number(db,"SELECT COUNT(*) FROM retired_reply_markers"));
            reopen();
            assertEquals("RELEASED",text(db,"SELECT state FROM quota_reservations"));
            assertEquals(0,stores().quota.held(bucket()));
        } finally { pool.shutdownNow(); }
    }

    @Test public void retirementReleasesOnlyUndispatchedAttemptsInRetiredRevision() {
        var f = new Fixture("reserved");
        manualDraft(f.stores,"in-flight");
        var inFlight = f.stores.replies.reserve("in-flight",1,"attempt-in-flight",identity("in-flight"),
                f.stores.quota.reservation(bucket(),10));
        assertNotNull(inFlight);
        assertNotNull(f.stores.replies.transition(inFlight,ReplyDispatchFence.Event.DISPATCH));
        assertTrue(f.stores.replies.saveDraft("new-revision",context("new-revision",2),0,10,"exact"));
        assertTrue(f.stores.replies.approve("new-revision",1,10,"exact"));
        assertNotNull(f.stores.replies.reserve("new-revision",1,"attempt-new",identity("new-revision"),
                f.stores.quota.reservation(bucket(),10)));
        assertTrue(f.stores.replies.saveDraft("other-channel",context("other-channel",1,"b"),0,10,"exact"));
        assertTrue(f.stores.replies.approve("other-channel",1,10,"exact"));
        assertNotNull(f.stores.replies.reserve("other-channel",1,"attempt-other",identity("other-channel"),
                f.stores.quota.reservation(bucket(),10)));

        assertTrue(f.stores.retire("a",1,DISCONNECT,f.gate));
        assertEquals("RELEASED",text(db,"SELECT state FROM quota_reservations WHERE attemptId=?","attempt-reserved"));
        assertEquals("UNKNOWN",text(db,"SELECT state FROM quota_reservations WHERE attemptId=?","attempt-in-flight"));
        assertEquals("RESERVED",text(db,"SELECT state FROM quota_reservations WHERE attemptId=?","attempt-new"));
        assertEquals("RESERVED",text(db,"SELECT state FROM quota_reservations WHERE attemptId=?","attempt-other"));
        assertEquals(3,f.stores.quota.held(bucket()));
        assertTrue(f.stores.retire("a",1,DISCONNECT,f.gate));
        reopen();
        assertEquals(3,stores().quota.held(bucket()));
        assertEquals("RELEASED",text(db,"SELECT state FROM quota_reservations WHERE attemptId=?","attempt-reserved"));
        assertEquals("UNKNOWN",text(db,"SELECT state FROM quota_reservations WHERE attemptId=?","attempt-in-flight"));
        assertEquals("RESERVED",text(db,"SELECT state FROM quota_reservations WHERE attemptId=?","attempt-new"));
        assertEquals("RESERVED",text(db,"SELECT state FROM quota_reservations WHERE attemptId=?","attempt-other"));
    }

    @Test public void failedRetirementQuotaReleaseRollsBackInvalidation() {
        var f = new Fixture("release-failure");
        db.execSQL("CREATE TRIGGER fail_release BEFORE UPDATE ON quota_reservations "
                + "WHEN NEW.state='RELEASED' BEGIN SELECT RAISE(ABORT,'fixture'); END");
        assertThrows(RuntimeException.class,() -> f.stores.retire("a",1,DISCONNECT,f.gate));
        assertEquals("RESERVED",text(db,"SELECT state FROM reply_claims"));
        assertEquals("RESERVED",text(db,"SELECT state FROM quota_reservations"));
        assertEquals(1,f.stores.quota.held(bucket()));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM retired_reply_markers"));
        db.execSQL("DROP TRIGGER fail_release");
        db.execSQL("CREATE TRIGGER fail_marker_after_release BEFORE INSERT ON retired_reply_markers "
                + "BEGIN SELECT RAISE(ABORT,'fixture'); END");
        assertThrows(RuntimeException.class,() -> f.stores.retire("a",1,DISCONNECT,f.gate));
        assertEquals("RESERVED",text(db,"SELECT state FROM reply_claims"));
        assertEquals("RESERVED",text(db,"SELECT state FROM quota_reservations"));
        assertEquals(1,f.stores.quota.held(bucket()));
        db.execSQL("DROP TRIGGER fail_marker_after_release");
        assertTrue(f.stores.retire("a",1,DISCONNECT,f.gate));
        assertEquals("RELEASED",text(db,"SELECT state FROM quota_reservations"));
        assertEquals(0,f.stores.quota.held(bucket()));
    }

    @Test public void handoffThenRevokeAndLateSuccessCannotReleaseOrConfirm() {
        var f = new Fixture("late");
        var callbacks = new ArrayList<SqlAutoReplyExecutor.Completion>();
        var results = new ArrayList<SqlAutoReplyExecutor.Result>();
        assertTrue(f.executor((p,c) -> callbacks.add(c)).execute(f.ticket,results::add));
        assertTrue(f.stores.retire("a",1,DISCONNECT,f.gate));
        callbacks.get(0).complete("late-verified-id");
        callbacks.get(0).complete(null);
        assertEquals(List.of(SqlAutoReplyExecutor.Result.UNKNOWN),results);
        assertEquals("UNKNOWN",text(db,"SELECT state FROM quota_reservations"));
        assertEquals(1,f.stores.quota.held(bucket()));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
    }

    @Test public void lostCallbackRecoversAfterReopenWithoutResendOrRelease() {
        var f = new Fixture("lost");
        assertTrue(f.executor((p,c) -> {}).execute(f.ticket,r -> fail("No callback expected")));
        reopen();
        var restored = stores();
        restored.recover(10);
        restored.recover(10);
        assertEquals("UNKNOWN",text(db,"SELECT state FROM reply_claims"));
        assertEquals("UNKNOWN",text(db,"SELECT state FROM quota_reservations"));
        assertEquals(1,restored.quota.held(bucket()));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
    }

    @Test public void missingClockInvalidatesNowAndLeavesCleanupPending() {
        var f = new Fixture("clock");
        assertFalse(f.stores.retire("a",1,null,f.gate));
        assertFalse(f.stores.retire("a",1,Instant.ofEpochMilli(-1),f.gate));
        assertEquals("REVOKED",text(db,"SELECT state FROM reply_claims"));
        assertEquals("RELEASED",text(db,"SELECT state FROM quota_reservations"));
        assertEquals(0,f.stores.quota.held(bucket()));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertTrue(f.stores.retire("a",1,DISCONNECT,f.gate));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertEquals(DISCONNECT.toEpochMilli(),number(db,"SELECT disconnectedAtMs FROM retired_reply_markers"));
        assertThrows(IllegalStateException.class,() -> f.stores.pruneMarkers(null,DISCONNECT));
        assertThrows(IllegalStateException.class,() -> f.stores.pruneMarkers(DISCONNECT.minusSeconds(1),DISCONNECT));
    }

    @Test public void reconnectCannotExtendMarkerAndExpiryNeverPermitsResend() {
        var f = new Fixture("same");
        assertTrue(f.executor((p,c) -> c.complete(null)).execute(f.ticket,r -> {}));
        assertTrue(f.stores.retire("a",1,DISCONNECT,f.gate));
        String action = f.ticket.actionKey();
        f.stores.binding.atomic(() -> f.stores.binding.remember(action,DISCONNECT.plusSeconds(86400).toEpochMilli()));
        assertEquals(DISCONNECT.toEpochMilli(),number(db,"SELECT disconnectedAtMs FROM retired_reply_markers"));
        f.stores.pruneMarkers(DISCONNECT.plusSeconds(29*86400L),DISCONNECT);
        assertEquals(1,number(db,"SELECT COUNT(*) FROM retired_reply_markers"));
        f.stores.pruneMarkers(DISCONNECT.plusSeconds(30*86400L),DISCONNECT.plusSeconds(29*86400L));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM retired_reply_markers"));
        assertTrue(f.stores.replies.saveDraft("reconnect",context("same",2),0,11,"exact"));
        assertTrue(f.stores.replies.approve("reconnect",1,11,"exact"));
        assertNull(f.stores.replies.reserve("reconnect",1,"retry",identity("same"),f.stores.quota.reservation(bucket(),10)));
        assertEquals(1,f.stores.quota.held(bucket()));
    }

    @Test public void markerFailureRollsBackRetirementAndPreservesRecoveryData() {
        var f = new Fixture("marker-failure");
        assertTrue(f.executor((p,c) -> {}).execute(f.ticket,r -> {}));
        db.execSQL("CREATE TRIGGER fail_marker BEFORE INSERT ON retired_reply_markers BEGIN SELECT RAISE(ABORT,'fixture'); END");
        assertThrows(RuntimeException.class,() -> f.stores.retire("a",1,DISCONNECT,f.gate));
        assertEquals("DISPATCHING",text(db,"SELECT state FROM reply_claims"));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_drafts"));
        assertEquals("RESERVED",text(db,"SELECT state FROM quota_reservations"));
    }

    @Test public void missingKeyDoesNotCreateReplacementIdentity() {
        var f = new Fixture("key");
        assertThrows(NullPointerException.class,() -> new ReplyStores(db,null,c -> true,b -> true));
        assertEquals(1,number(db,"SELECT COUNT(*) FROM reply_claims"));
        assertEquals(f.ticket.actionKey(),text(db,"SELECT actionKey FROM reply_claims"));
    }

    @Test public void configurationCannotEscapeTheSharedConnectionTransaction() {
        var f = new Fixture("connection");
        var configElsewhere = new SqlAutoReplyConfig(additionalConnection(),new SqlAutoReplyConfig.Authority() {
            public boolean current(AutoReplyPolicy.Config c) { return true; }
            public boolean reviewed(AutoReplyPolicy.Config c) { return true; }
        });
        assertThrows(IllegalArgumentException.class,() -> f.stores.autoGate(configElsewhere,c -> null));
    }

    private void manualDraft(ReplyStores stores,String id) {
        assertTrue(stores.replies.saveDraft(id,context(id,1),0,10,"exact"));
        assertTrue(stores.replies.approve(id,1,10,"exact"));
    }

    @Test public void optOutWhilePreparingCredentialsPreventsEnqueueAndReleasesQuota() throws Exception {
        var f=new Fixture("prepare-off");var preparing=new CountDownLatch(1);var release=new CountDownLatch(1);
        var sends=new AtomicInteger();var pool=Executors.newSingleThreadExecutor();
        SqlAutoReplyExecutor.Transport transport=payload->{
            assertFalse(Thread.holdsLock(f.stores.binding.scopeLock));assertFalse(db.inTransaction());
            preparing.countDown();assertTrue(release.await(5,TimeUnit.SECONDS));
            return callback->sends.incrementAndGet();
        };
        try{
            var executor=new SqlAutoReplyExecutor(db,f.gate,f.stores.replies,f.stores.quota,transport);
            var result=pool.submit(()->executor.execute(f.ticket,r->assertEquals(SqlAutoReplyExecutor.Result.BLOCKED,r)));
            assertTrue(preparing.await(5,TimeUnit.SECONDS));
            assertTrue(f.configs.save(new AutoReplyPolicy.Config("a","scope",1,3,false,10,"eval",null,
                    Map.of(),"Asia/Ho_Chi_Minh"),2));
            release.countDown();assertFalse(result.get(5,TimeUnit.SECONDS));assertEquals(0,sends.get());
            assertEquals("RELEASED",text(db,"SELECT state FROM quota_reservations"));
            assertEquals(0,f.stores.quota.held(bucket()));
        }finally{release.countDown();pool.shutdownNow();}
    }

    @Test public void manualAndAutoShareQuotaAndAtomicallyPersistBothReceipts() {
        var f = new Fixture("auto-with-manual");
        manualDraft(f.stores,"manual");
        var manual = f.stores.manualDispatcher( immediate(payload -> {
            assertTrue(Thread.holdsLock(f.stores.binding.scopeLock));
            assertFalse(db.inTransaction());
            return "manual-id";
        }),null);
        var result = manual.sendResult("manual",1,"manual-attempt",identity("manual"),
                f.stores.quota.reservation(bucket(),10));
        assertEquals(com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome.SUCCESS,result.outcome());
        assertEquals(1,number(db,"SELECT used FROM quota_buckets"));
        assertEquals(1,f.stores.quota.held(bucket()));
        assertTrue(f.executor((p,c) -> c.complete("auto-id")).execute(f.ticket,r ->
                assertEquals(SqlAutoReplyExecutor.Result.SUCCESS,r)));
        assertEquals(2,number(db,"SELECT used FROM quota_buckets"));
        assertEquals(0,f.stores.quota.held(bucket()));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM reply_receipts"));
        assertEquals(2,number(db,"SELECT COUNT(*) FROM quota_reservations WHERE state='USED'"));
    }

    @Test public void manualReceiptFailureDoesNotSpendQuotaOrAuthorizeAnotherSend() {
        var f = new Fixture("pending-auto");
        manualDraft(f.stores,"manual-rollback");
        db.execSQL("CREATE TRIGGER fail_manual_receipt BEFORE INSERT ON reply_receipts BEGIN SELECT RAISE(ABORT,'fixture'); END");
        var sends = new AtomicInteger();
        var manual = f.stores.manualDispatcher( immediate(payload -> { sends.incrementAndGet(); return "accepted-id"; }),null);
        var result = manual.sendResult("manual-rollback",1,"manual-failed",identity("manual-rollback"),
                f.stores.quota.reservation(bucket(),10));
        assertEquals(com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome.UNKNOWN,result.outcome());
        assertEquals(0,number(db,"SELECT used FROM quota_buckets"));
        assertEquals(2,f.stores.quota.held(bucket()));
        assertEquals(0,number(db,"SELECT COUNT(*) FROM reply_receipts"));
        assertEquals(com.socialpilot.app.data.repository.commentai.CandidateReplyDispatcher.Outcome.BLOCKED,
                manual.sendResult("manual-rollback",1,"manual-retry",identity("manual-rollback"),
                        f.stores.quota.reservation(bucket(),10)).outcome());
        assertEquals(1,sends.get());
    }

    @Test public void duplicateCallbackFromAnotherThreadDoesNotSettleTwice() throws Exception {
        var f = new Fixture("duplicate");
        var callbacks = new ArrayList<SqlAutoReplyExecutor.Completion>();
        var completions = new AtomicInteger();
        assertTrue(f.executor((p,c) -> callbacks.add(c)).execute(f.ticket,r -> completions.incrementAndGet()));
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> callbacks.get(0).complete("verified-id"));
            first.get(5,TimeUnit.SECONDS);
            pool.submit(() -> callbacks.get(0).complete(null)).get(5,TimeUnit.SECONDS);
            assertEquals(1,completions.get());
            assertEquals(1,number(db,"SELECT used FROM quota_buckets"));
            assertEquals("verified-id",text(db,"SELECT replyId FROM reply_receipts"));
        } finally { pool.shutdownNow(); }
    }
}
