package com.socialpilot.app.core;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.*;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.security.EncryptedSecretStore;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.metrics.*;
import com.socialpilot.app.domain.contract.social.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import okhttp3.OkHttpClient;
import org.junit.*;
import static org.junit.Assert.*;

/** Explicit opt-in only. Inventory/readback issue zero provider requests; all wire phases require
 * a positive caller-approved budget and allow HTTPS GET to graph.facebook.com exclusively. */
public class MetricLiveInstrumentedTest {
    @Test public void productionFollowerSession() throws Exception {
        var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit SP-045 opt-in required", "true".equals(args.getString("sp045Live")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("Use MetricLiveRunner: ordinary startup may publish/restore work", MetricLiveRunner.IsolatedApplication.class,
                context.getApplicationContext().getClass());
        JsonObject inventory = MetricInventory.read(context);
        int versionOnDevice = inventory.get("appDatabaseVersion").getAsInt();
        Gson json = new Gson();
        JsonObject report = new JsonObject();
        report.addProperty("pid", android.os.Process.myPid());
        report.addProperty("at", System.currentTimeMillis());
        report.addProperty("appDatabaseVersion", versionOnDevice);
        report.addProperty("packageName", context.getPackageName());
        String phase = args.getString("metricPhase", "inventory");
        report.addProperty("phase", phase);
        if ("inventory".equals(phase)) {
            report.add("channels", inventory.get("channels"));
            report.add("pendingPublishJobs", inventory.get("pendingPublishJobs"));
            report.addProperty("sentRequests", 0);
            report.addProperty("startup", "ISOLATED_APPLICATION_IN_MEMORY_WORKMANAGER");
            report.addProperty("status", "INVENTORY_ONLY"); save(context, report); return;
        }
        assertEquals("Wire/readback phases require the verified production v7 builder", 7, versionOnDevice);
        assertTrue("Unknown phase", Arrays.asList("verify", "collect", "readback").contains(phase));
        int limit = "readback".equals(phase) ? 0 : Integer.parseInt(args.getString("metricRequestBudget", "0"));
        assertTrue("A positive approved request budget is required", "readback".equals(phase) || limit > 0);
        AppDatabase database = AppDatabase.open(context);
        try {
        ChannelRepository channels = new ChannelRepository(database, new EncryptedSecretStore(context, SecretNamespace.SOCIAL_TOKEN));
        RoomSnapshotDao snapshots = new RoomSnapshotDao(database, FollowerResult.Source.API_THAT,
                new RoomPostOwnership(database, FollowerResult.Source.API_THAT));
        String id = args.getString("metricChannel");
        ChannelRepository.Snapshot channel = channels.find(id);
        assertNotNull("Choose a current-install Channel from inventory", channel);
        report.addProperty("channelId", id); report.addProperty("revision", channel.info.connectionRevision);
        String label = args.getString("metricLabel", "T1");
        assertTrue("Simple stable label required", label.matches("[A-Za-z0-9_-]{1,40}"));
        String key = json.toJson(Arrays.asList(id, channel.info.connectionRevision, label));
        var journal = context.getSharedPreferences("sp045_live_follower_requests", Context.MODE_PRIVATE);
        String stored = journal.getString(key, null);
        MetricJob job;
        if (stored != null) job = json.fromJson(stored, MetricJob.class);
        else {
            assertFalse("No persisted collection for readback", "readback".equals(phase));
            assertTrue("Current app credential requires reconnect", channel.connected());
            FollowerRequest.Account account = ChannelMetricProvider.account(channel.info);
            assertNotNull(account);
            String version = channel.graphApiVersion;
            if (version == null && channel.info.platform == Platform.FACEBOOK) version = "v27.0";
            Snapshot.Scope scope = new Snapshot.Scope(channel.info.platform, account, id,
                    channel.info.externalAccountId, channel.info.connectionRevision);
            job = MetricJob.fresh(System.currentTimeMillis(), scope, version, true, Collections.emptyList());
            // Verification has no collection receipt; only collect persists a frozen execution identity.
            if ("collect".equals(phase)) assertTrue(journal.edit().putString(key, json.toJson(job)).commit());
        }
        assertTrue("Persisted collection must match current scope/revision", job.scope().matches(channel.info));
        String currentVersion = channel.graphApiVersion == null && channel.info.platform == Platform.FACEBOOK ? "v27.0" : channel.graphApiVersion;
        assertEquals("API version changed: choose a new label/collection", currentVersion, job.apiVersion());
        MetricWireBudget budget = null;
        AtomicInteger operations = new AtomicInteger();
        if ("verify".equals(phase) || "collect".equals(phase)) {
            okhttp3.HttpUrl approved = new okhttp3.HttpUrl.Builder().scheme("https").host("graph.facebook.com")
                    .addPathSegment(job.apiVersion()).addPathSegment(job.scope().externalAccountId())
                    .addQueryParameter("fields", "id,followers_count").build();
            budget = new MetricWireBudget(limit, approved);
            ChannelMetricProvider provider = new ChannelMetricProvider(channels, budget.client());
            awaitWireArm(context, report, args.getString("metricWireNonce"), limit);
            if ("verify".equals(phase)) {
                operations.incrementAndGet();
                CountDownLatch done = new CountDownLatch(1);
                AtomicReference<ChannelMetricProvider.FollowerVerification> verification = new AtomicReference<>();
                FollowerRequest request = new FollowerRequest(job.scope().account(), id, job.scope().connectionRevision(),
                        job.scope().externalAccountId(), job.apiVersion(), job.collectionId());
                var handle = provider.verifyFollower(request, value -> { verification.set(value); done.countDown(); });
                try { assertTrue("Verification timed out", done.await(25, TimeUnit.SECONDS)); }
                finally { handle.cancel(); }
                report.addProperty("verified", verification.get().verified());
                report.addProperty("adapterStatus", verification.get().observation().status.name());
                report.addProperty("status", verification.get().verified() ? "CAPABILITY_VERIFIED_NOT_T1" : "NOT_VERIFIED");
            } else {
                MetricProvider measured = new MetricProvider() {
                    @Override public com.socialpilot.app.domain.contract.Cancelable read(FollowerRequest request, FollowerMetricAdapter.ResultCallback callback) {
                        operations.incrementAndGet(); return provider.read(request, callback);
                    }
                    @Override public com.socialpilot.app.domain.contract.Cancelable read(PostRequest request, PostMetricAdapter.ResultCallback callback) {
                        operations.incrementAndGet(); return provider.read(request, callback);
                    }
                };
                MetricCollectionCoordinator collector = new MetricCollectionCoordinator(snapshots, FollowerResult.Source.API_THAT,
                        measured, System::currentTimeMillis, () -> true, provider::afterCommit);
                var result = collector.run(job, 0, new MetricCollectionCoordinator.Control());
                report.addProperty("collectionState", result.state().name());
                report.addProperty("status", "COLLECTION_ATTEMPT_FINISHED");
            }
        } else assertEquals("Unknown phase", "readback", phase);
        report.addProperty("providerOperations", operations.get());
        report.addProperty("admittedOperations", budget == null ? 0 : budget.admittedOperations.get());
        report.addProperty("networkAttempts", budget == null ? 0 : budget.networkAttempts.get());
        report.addProperty("sentRequests", budget == null ? 0 : budget.sentRequests.get());
        if (!"verify".equals(phase)) {
            report.addProperty("label", label); report.addProperty("collectionId", job.collectionId());
            Snapshot.Key subject = new Snapshot.Key(id, Snapshot.Subject.CHANNEL, id, job.collectionId());
            Snapshot selected = snapshots.transaction(tx -> tx.snapshot(subject));
            List<CollectionAttempt> attempts = snapshots.transaction(tx -> tx.attemptsForCollection(subject));
            report.addProperty("collectionStartedAt", job.collectionStartedAt());
            report.addProperty("measurementSaved", selected != null);
            if (selected != null) {
                report.addProperty("snapshotId", selected.snapshotId());
                report.add("samples", json.toJsonTree(selected.samples()));
            }
            // Credential/token/cursor values are never serialized into the report.
            report.add("attempts", json.toJsonTree(attempts));
            if ("readback".equals(phase)) report.addProperty("status", "READBACK_ONLY");
        }
        save(context, report);
        } finally { database.close(); }
    }

    /** Host opens its SNI allowlist for one request only after observing this isolated ready receipt. */
    private static void awaitWireArm(Context context, JsonObject report, String nonce, int limit) throws Exception {
        assertNotNull("Explicit per-invocation wire nonce required", nonce);
        assertTrue(nonce.matches("[A-Za-z0-9_-]{1,80}"));
        JsonObject ready = new JsonObject();
        ready.addProperty("nonce", nonce); ready.addProperty("pid", android.os.Process.myPid());
        ready.addProperty("phase", report.get("phase").getAsString());
        ready.addProperty("channelId", report.get("channelId").getAsString());
        ready.addProperty("revision", report.get("revision").getAsLong()); ready.addProperty("limit", limit);
        ready.addProperty("startup", "ISOLATED_APPLICATION_IN_MEMORY_WORKMANAGER");
        try (Writer out = new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(), "sp045-wire-ready.json")), java.nio.charset.StandardCharsets.UTF_8)) {
            out.write(new Gson().toJson(ready));
        }
        File armed = new File(context.getFilesDir(), "sp045-wire-arm-" + nonce);
        long deadline = android.os.SystemClock.elapsedRealtime() + 60_000;
        while (!armed.isFile() && android.os.SystemClock.elapsedRealtime() < deadline) Thread.sleep(50);
        assertTrue("Wire was never armed; no provider operation started", armed.isFile());
        assertTrue(armed.delete());
    }

    private static void save(Context context, JsonObject report) throws IOException {
        File file = new File(context.getFilesDir(), "sp045-live-report.json");
        try (Writer out = new OutputStreamWriter(new FileOutputStream(file), java.nio.charset.StandardCharsets.UTF_8)) {
            out.write(new Gson().toJson(report));
        }
    }
}
