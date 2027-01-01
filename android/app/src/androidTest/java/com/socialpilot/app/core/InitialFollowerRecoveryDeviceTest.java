package com.socialpilot.app.core;

import static org.junit.Assert.*;
import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.*;
import androidx.work.testing.*;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.remote.social.DeviceMetricFixture;
import com.socialpilot.app.data.repository.*;
import com.socialpilot.app.data.repository.metrics.ChannelMetricProvider;
import com.socialpilot.app.data.security.EncryptedSecretStore;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import com.socialpilot.app.domain.contract.social.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import okhttp3.*;
import org.junit.*;

/** Synthetic HTTP/time/network, production Room12/capability CAS and WorkManager scheduling. */
public final class InitialFollowerRecoveryDeviceTest {
    private Context context;
    private AppDatabase db;
    private String name, phase;
    private ChannelRepository channels;
    private ChannelRepository.Snapshot channel;
    private ChannelMetricProvider provider;
    private MetricCollectionEntryPoints entries;
    private MetricCollectionWork work;
    private MetricScheduleLifecycle lifecycle;
    private OkHttpClient client;
    private final AtomicBoolean online = new AtomicBoolean(true);
    private final AtomicLong now = new AtomicLong(System.currentTimeMillis());
    private final AtomicInteger reads = new AtomicInteger();
    private volatile int status = 200;
    private volatile int providerCode = 10;
    private volatile boolean networkFailure, wrongIdentity;
    private volatile Runnable onRead = () -> {};

    @Before public void open() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        phase = InstrumentationRegistry.getArguments().getString("followerPhase");
        name = phase == null ? "follower-recovery-" + UUID.randomUUID() : "follower-process-recovery";
        if (!"recover".equals(phase)) context.deleteDatabase(name);
        db = AppDatabase.open(context, name);
        channels = new ChannelRepository(db, new EncryptedSecretStore(context, SecretNamespace.SOCIAL_TOKEN));
        channel = "recover".equals(phase)
                ? channels.find(context.getSharedPreferences("follower-recovery",0).getString("channel",null))
                : channels.save(new OAuthExchangeResponse("qa-initial", "FACEBOOK", "qa-page", "PAGE", "MO_PHONG",
                    "synthetic-not-a-token", null, "bearer", null, null, List.of("pages_read_engagement"), "v27.0"));
        client = new OkHttpClient.Builder().addInterceptor(chain -> {
            assertEquals("graph.facebook.com", chain.request().url().host());
            assertEquals("GET", chain.request().method()); reads.incrementAndGet();
            onRead.run();
            if (networkFailure) throw new IOException("MO_PHONG network failure");
            String body = status == 200 ? "{\"id\":\"" + (wrongIdentity ? "other-page" : "qa-page")
                    + "\",\"followers_count\":0}" : "{\"error\":{\"code\":"+providerCode+"}}";
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(status)
                    .message("MO_PHONG").header("Retry-After","120")
                    .body(ResponseBody.create(body,MediaType.get("application/json"))).build();
        }).build();
        provider = provider();
        WorkManagerTestInitHelper.initializeTestWorkManager(context,
                new Configuration.Builder().setExecutor(new SynchronousExecutor()).build());
        var fixture = new DeviceMetricFixture(now::get);
        work = new MetricCollectionWork(context, fixture.coordinator, now::get);
        entries = new MetricCollectionEntryPoints(channels,provider,work);
        lifecycle = new MetricScheduleLifecycle(db,channels,entries,work,Runnable::run);
    }
    private ChannelMetricProvider provider() {
        return new ChannelMetricProvider(channels,null,client,online::get,now::get);
    }
    @After public void close() throws Exception {
        lifecycle.close(); client.dispatcher().executorService().shutdown();
        assertTrue(client.dispatcher().executorService().awaitTermination(15,TimeUnit.SECONDS));
        WorkManagerTestInitHelper.closeWorkDatabase(); db.close();
        if (!"seed".equals(phase)) context.deleteDatabase(name);
    }
    private com.socialpilot.app.data.local.snapshot.Snapshot.Scope scope() { return MetricCollectionEntryPoints.scopeOf(channel); }
    private ChannelRepository.Snapshot current() { return channels.find(channel.info.channelId); }
    private void initial() throws Exception {
        var done = new CountDownLatch(1);
        assertNotNull(provider.verifyInitialFollower(scope(), r -> done.countDown()));
        assertTrue(done.await(10,TimeUnit.SECONDS));
    }
    private void refreshSuccess(int expectedReads) throws Exception {
        var done = new CountDownLatch(1); var queued = new AtomicInteger();
        assertTrue(entries.refreshChannel(scope(),List.of(),n->{queued.set(n);done.countDown();}).verifying());
        assertTrue(done.await(10,TimeUnit.SECONDS)); assertEquals(1,queued.get());
        assertEquals(expectedReads,reads.get());
        assertEquals(CapabilityAvailability.AVAILABLE,current().capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        assertNull(current().initialFollowerProbe);
        lifecycle.reconcile(); lifecycle.reconcile();
        var daily = WorkManager.getInstance(context).getWorkInfosForUniqueWork(
                "daily/sp045/"+scope().connectionRevision()+"/"+scope().channelId()).get(10,TimeUnit.SECONDS);
        assertEquals(1,daily.size()); assertFalse(daily.get(0).getState().isFinished());
    }
    @Test public void offlineStartupPreservesNotCheckedThenExplicitOnlineRefreshSucceeds() throws Exception {
        online.set(false); lifecycle.reconcile();
        assertEquals(0,reads.get()); assertNull(current().initialFollowerProbe);
        assertEquals("NOT_CHECKED",current().capability(SocialOperation.READ_FOLLOWER_COUNT).reasonCode);
        assertFalse(entries.refreshChannel(scope(),List.of(),n->fail()).verifying());
        online.set(true); refreshSuccess(1);
    }
    @Test public void server500DoesNotRetryOnReconcileButExplicitRefreshRecovers() throws Exception {
        status=500; initial();
        assertEquals(InitialFollowerProbeState.Status.RETRYABLE,current().initialFollowerProbe.status());
        status=200; lifecycle.reconcile(); lifecycle.reconcile(); assertEquals(1,reads.get());
        refreshSuccess(2);
    }
    @Test public void networkFailureThenExplicitRefreshRecovers() throws Exception {
        networkFailure=true; initial();
        assertEquals(InitialFollowerProbeState.Status.RETRYABLE,current().initialFollowerProbe.status());
        networkFailure=false; refreshSuccess(2);
    }
    @Test public void rateLimitDeadlineSurvivesProviderRecreationAndExplicitRefresh() throws Exception {
        status=429; initial();
        long deadline=current().initialFollowerProbe.retryAfterAt();
        assertEquals(now.get()+120_000,deadline);
        provider=provider(); entries=new MetricCollectionEntryPoints(channels,provider,work);
        status=200; now.set(deadline-1);
        assertFalse(entries.refreshChannel(scope(),List.of(),n->fail()).verifying()); assertEquals(1,reads.get());
        now.set(deadline); refreshSuccess(2);
    }
    @Test public void permissionDenialCannotBeRetriedAsTransientFailure() throws Exception {
        status=403; initial(); assertEquals(InitialFollowerProbeState.Status.FAILED,current().initialFollowerProbe.status());
        status=200; assertFalse(entries.refreshChannel(scope(),List.of(),n->fail()).verifying()); assertEquals(1,reads.get());
    }
    @Test public void identityMismatchCannotBeRetriedAsTransientFailure() throws Exception {
        wrongIdentity=true; initial(); assertEquals(InitialFollowerProbeState.Status.FAILED,current().initialFollowerProbe.status());
        wrongIdentity=false; assertFalse(entries.refreshChannel(scope(),List.of(),n->fail()).verifying()); assertEquals(1,reads.get());
    }
    @Test public void explicitAuthenticationDenialIsTerminalEvenWithServerErrorStatus() throws Exception {
        status=500;providerCode=190;initial();
        assertEquals(InitialFollowerProbeState.Status.FAILED,current().initialFollowerProbe.status());
        assertFalse(entries.refreshChannel(scope(),List.of(),n->fail()).verifying());assertEquals(1,reads.get());
    }
    @Test public void activePendingIsNotOrphanAcrossProviderInstancesAndCancelFencesLateResponse() throws Exception {
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);var delivered=new AtomicInteger();
        onRead=()->{entered.countDown();try{assertTrue(release.await(10,TimeUnit.SECONDS));}
            catch(InterruptedException e){throw new AssertionError(e);}};
        var handle=provider.verifyInitialFollower(scope(),r->delivered.incrementAndGet());
        assertNotNull(handle);assertTrue(entered.await(10,TimeUnit.SECONDS));
        assertNull(provider().retryInitialFollower(scope(),r->fail("live pending must not duplicate")));
        assertTrue(channels.recordCapability(channel.scope,new ChannelCapability(SocialOperation.READ_POST_METRICS,
                CapabilityAvailability.UNVERIFIED,"QA_OTHER_OPERATION",null)));
        assertNull(provider().retryInitialFollower(scope(),r->fail("unrelated post decision must not duplicate follower probe")));
        handle.cancel();onRead=()->{};release.countDown();
        refreshSuccess(2);assertEquals(0,delivered.get());
    }
    @Test public void orphanPendingAfterProcessRestartRequiresExplicitRefresh() throws Exception {
        if (!"recover".equals(phase)) {
            var before=current();
            var pending=new InitialFollowerProbeState(UUID.randomUUID().toString(),InitialFollowerProbeState.Status.PENDING,null);
            var prior=before.capabilities.stream().filter(c->c.operation==SocialOperation.READ_FOLLOWER_COUNT).findFirst().orElse(null);
            assertTrue(channels.recordInitialFollowerProbe(before,prior,null,new ChannelCapability(
                    SocialOperation.READ_FOLLOWER_COUNT,CapabilityAvailability.UNVERIFIED,"SP046_INITIAL_PROBE_PENDING",null),pending));
            // Synthetic crash window: durable pending committed, process dies before dispatch.
            if ("seed".equals(phase)) {
                assertTrue(context.getSharedPreferences("follower-recovery",0).edit().putString("channel",channel.info.channelId)
                        .putInt("pid",android.os.Process.myPid()).commit());return;
            }
        } else assertNotEquals(context.getSharedPreferences("follower-recovery",0).getInt("pid",0),android.os.Process.myPid());
        lifecycle.reconcile();assertEquals(0,reads.get());refreshSuccess(1);
    }
}
