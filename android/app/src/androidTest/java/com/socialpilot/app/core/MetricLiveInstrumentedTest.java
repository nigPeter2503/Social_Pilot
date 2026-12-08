package com.socialpilot.app.core;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.*;
import com.socialpilot.app.SocialPilotApplication;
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
        AppContainer app = ((SocialPilotApplication) context.getApplicationContext()).container();
        int versionOnDevice = app.database.getOpenHelper().getWritableDatabase().getVersion();
        assertEquals("socialpilot.db", new File(app.database.getOpenHelper().getDatabaseName()).getName());
        app.channels.restore();
        Gson json = new Gson();
        JsonObject report = new JsonObject();
        report.addProperty("pid", android.os.Process.myPid());
        report.addProperty("at", System.currentTimeMillis());
        report.addProperty("appDatabaseVersion", versionOnDevice);
        report.addProperty("packageName", context.getPackageName());
        String phase = args.getString("metricPhase", "inventory");
        report.addProperty("phase", phase);
        if ("inventory".equals(phase)) {
            JsonArray rows = new JsonArray();
            for (ChannelRepository.Snapshot channel : app.channels.list()) {
                JsonObject row = new JsonObject();
                row.addProperty("platform", channel.info.platform.name());
                row.addProperty("channelId", channel.info.channelId);
                row.addProperty("revision", channel.info.connectionRevision);
                row.addProperty("connectionStatus", channel.info.connectionStatus.name());
                row.addProperty("connected", channel.connected());
                row.addProperty("credentialStatus", channel.credentialStatus.name());
                row.addProperty("apiVersion", channel.graphApiVersion);
                row.addProperty("expiresAt", channel.expiresAt);
                row.add("grantedScopes", json.toJsonTree(channel.grantedScopes));
                row.addProperty("followerCapability", channel.capability(SocialOperation.READ_FOLLOWER_COUNT).availability.name());
                row.addProperty("postMetricCapability", channel.capability(SocialOperation.READ_POST_METRICS).availability.name());
                rows.add(row);
            }
            report.add("channels", rows); report.addProperty("providerRequests", 0);
            report.addProperty("status", "INVENTORY_ONLY"); save(context, report); return;
        }
        assertEquals("Wire/readback phases require the verified production v7 builder", 7, versionOnDevice);
        String id = args.getString("metricChannel");
        ChannelRepository.Snapshot channel = app.channels.find(id);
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
        AtomicInteger requests = new AtomicInteger();
        if ("verify".equals(phase) || "collect".equals(phase)) {
            int limit = Integer.parseInt(args.getString("metricRequestBudget", "0"));
            assertTrue("A positive approved request budget is required", limit > 0);
            OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain -> {
                var request = chain.request();
                if (!"GET".equals(request.method()) || !"https".equals(request.url().scheme())
                        || !"graph.facebook.com".equals(request.url().host()) || requests.incrementAndGet() > limit)
                    throw new IOException("SP-045 read-only request budget/target rejected");
                return chain.proceed(request);
            }).build();
            ChannelMetricProvider provider = new ChannelMetricProvider(app.channels, http);
            if ("verify".equals(phase)) {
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
                MetricCollectionCoordinator collector = new MetricCollectionCoordinator(app.snapshots, FollowerResult.Source.API_THAT,
                        provider, System::currentTimeMillis, () -> true, provider::afterCommit);
                var result = collector.run(job, 0, new MetricCollectionCoordinator.Control());
                report.addProperty("collectionState", result.state().name());
                report.addProperty("status", "COLLECTION_ATTEMPT_FINISHED");
            }
        } else assertEquals("Unknown phase", "readback", phase);
        report.addProperty("providerRequests", requests.get());
        if (!"verify".equals(phase)) {
            report.addProperty("label", label); report.addProperty("collectionId", job.collectionId());
            Snapshot.Key subject = new Snapshot.Key(id, Snapshot.Subject.CHANNEL, id, job.collectionId());
            Snapshot selected = app.snapshots.transaction(tx -> tx.snapshot(subject));
            List<CollectionAttempt> attempts = app.snapshots.transaction(tx -> tx.attemptsForCollection(subject));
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
    }

    private static void save(Context context, JsonObject report) throws IOException {
        File file = new File(context.getFilesDir(), "sp045-live-report.json");
        try (Writer out = new OutputStreamWriter(new FileOutputStream(file), java.nio.charset.StandardCharsets.UTF_8)) {
            out.write(new Gson().toJson(report));
        }
    }
}
