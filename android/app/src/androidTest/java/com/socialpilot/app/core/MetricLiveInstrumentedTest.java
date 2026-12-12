package com.socialpilot.app.core;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.*;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.security.EncryptedSecretStore;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.remote.instagram.InstagramPostOwnershipAccess;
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
        if ("postPrepare".equals(phase)) {
            assertTrue("Only the existing production v6/v7 database may be prepared",
                    versionOnDevice == 6 || versionOnDevice == 7);
            assertEquals("Pending publication prevents isolated preparation", 0,
                    inventory.get("pendingPublishJobs").getAsInt());
            report.add("channelsBefore", inventory.get("channels"));
            AppDatabase prepared = AppDatabase.open(context);
            try {
                assertEquals(7, prepared.getOpenHelper().getReadableDatabase().getVersion());
                ChannelRepository channels = new ChannelRepository(prepared,
                        new EncryptedSecretStore(context, SecretNamespace.SOCIAL_TOKEN));
                JsonArray grants = new JsonArray();
                for (JsonElement element : inventory.getAsJsonArray("channels")) {
                    JsonObject inventoried = element.getAsJsonObject();
                    ChannelRepository.Snapshot channel = channels.find(inventoried.get("channelId").getAsString());
                    assertNotNull("Inventoried Channel must survive migration", channel);
                    assertTrue("Current grant must remain connected", channel.connected());
                    var credential = channels.credential(channel.scope);
                    assertNotNull("Current grant credential must remain readable", credential);
                    assertEquals(channel.info.platform.name(), credential.provider);
                    assertEquals(channel.info.accountType.name(), credential.accountType);
                    assertEquals(channel.info.externalAccountId, credential.externalAccountId);
                    assertEquals(channel.graphApiVersion, credential.graphApiVersion);
                    JsonObject grant = new JsonObject();
                    grant.addProperty("channelId", channel.info.channelId);
                    grant.addProperty("providerAccountId", channel.info.externalAccountId);
                    grant.addProperty("revision", channel.info.connectionRevision);
                    grant.addProperty("apiVersion", channel.graphApiVersion);
                    grant.addProperty("currentGrantSha256", channel.verificationIdentity());
                    grants.add(grant);
                }
                report.add("currentGrants", grants);
            } finally { prepared.close(); }
            JsonObject after = MetricInventory.read(context);
            assertEquals(7, after.get("appDatabaseVersion").getAsInt());
            assertEquals("v6 roots must survive migration", inventory.get("rootCounts"), after.get("rootCounts"));
            assertEquals("PublishedPost Channel ownership must survive migration",
                    inventory.get("publishedPostsByChannel"), after.get("publishedPostsByChannel"));
            report.addProperty("databaseVersionBefore", versionOnDevice);
            report.addProperty("appDatabaseVersion", 7);
            report.add("channelsAfter", after.get("channels"));
            report.add("rootCountsBefore", inventory.get("rootCounts"));
            report.add("rootCountsAfter", after.get("rootCounts"));
            report.add("publishedPostsByChannel", after.get("publishedPostsByChannel"));
            report.addProperty("sentRequests", 0);
            report.addProperty("status", "POST_PREPARED_LOCAL_ONLY");
            save(context, report);
            return;
        }
        assertEquals("Wire/readback phases require the verified production v7 builder", 7, versionOnDevice);
        if ("proxyProbe".equals(phase)) {
            proxyProbe(context, report);
            return;
        }
        if ("postImport".equals(phase)) {
            postImport(context, args, report);
            return;
        }
        if ("metadata".equals(phase)) {
            metadata(context, args, report, inventory);
            return;
        }
        if (phase.startsWith("post")) {
            postSession(context, args, report, phase);
            return;
        }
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
        if (!"readback".equals(phase)) assertTrue("Current app credential requires reconnect", channel.connected());
        FollowerRequest.Account account = ChannelMetricProvider.account(channel.info);
        assertNotNull(account);
        String version = channel.graphApiVersion;
        if (version == null && channel.info.platform == Platform.FACEBOOK) version = "v27.0";
        Snapshot.Scope scope = new Snapshot.Scope(channel.info.platform, account, id,
                channel.info.externalAccountId, channel.info.connectionRevision);
        MetricJob job = new FollowerLiveJobJournal(context.getSharedPreferences(
                "sp045_live_follower_requests", Context.MODE_PRIVATE)).job(phase, label, scope, version,
                channel.verificationIdentity(), System.currentTimeMillis());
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

    /** Local gate test only: a .invalid host can never be a Meta/provider request. */
    private static void proxyProbe(Context context, JsonObject report) throws Exception {
        okhttp3.HttpUrl target = new okhttp3.HttpUrl.Builder().scheme("https")
                .host("sp045-probe.invalid").build();
        java.util.List<java.net.Proxy> proxies = java.net.ProxySelector.getDefault()
                .select(target.uri());
        assertEquals("One explicit Android proxy is required", 1, proxies.size());
        java.net.Proxy proxy = proxies.get(0);
        assertEquals(java.net.Proxy.Type.HTTP, proxy.type());
        assertTrue(proxy.address() instanceof java.net.InetSocketAddress);
        java.net.InetSocketAddress address = (java.net.InetSocketAddress) proxy.address();
        assertEquals("10.0.2.2", address.getHostString());
        assertEquals(18888, address.getPort());
        MetricWireBudget budget = new MetricWireBudget(1, target);
        okhttp3.OkHttpClient client = budget.client().newBuilder()
                .connectTimeout(3, TimeUnit.SECONDS).readTimeout(3, TimeUnit.SECONDS).build();
        try (okhttp3.Response ignored = client.newCall(new okhttp3.Request.Builder().url(target).build()).execute()) {
            fail("Probe gate must reject CONNECT");
        } catch (IOException expectedRejection) {
            report.addProperty("status", "PROXY_PROBE_REJECTED");
            report.addProperty("failureType", expectedRejection.getClass().getSimpleName());
        } finally {
            client.dispatcher().executorService().shutdownNow();
        }
        report.addProperty("proxy", "10.0.2.2:18888");
        report.addProperty("probeHost", "sp045-probe.invalid");
        report.addProperty("admittedOperations", budget.admittedOperations.get());
        report.addProperty("networkAttempts", budget.networkAttempts.get());
        report.addProperty("sentRequests", budget.sentRequests.get());
        assertEquals(1, budget.admittedOperations.get());
        assertEquals(0, budget.sentRequests.get());
        save(context, report);
    }

    /** One independent metadata GET; existing roots, grants and samples remain untouched. */
    private static void metadata(Context context, android.os.Bundle args, JsonObject report, JsonObject before) throws Exception {
        assertEquals(0, before.get("pendingPublishJobs").getAsInt());
        assertEquals("38f06776-583a-44d1-8c70-1ef90b264a90", args.getString("metricChannel"));
        assertEquals("1", args.getString("metricRequestBudget"));
        AppDatabase database = AppDatabase.open(context);
        try {
            ChannelRepository channels = new ChannelRepository(database,
                    new EncryptedSecretStore(context, SecretNamespace.SOCIAL_TOKEN));
            ChannelRepository.Snapshot channel = channels.find(args.getString("metricChannel"));
            assertNotNull(channel);
            assertTrue(channel.connected());
            assertEquals(Platform.INSTAGRAM, channel.info.platform);
            assertEquals(AccountType.PROFESSIONAL, channel.info.accountType);
            assertEquals("17841459976957663", channel.info.externalAccountId);
            assertEquals(1, channel.info.connectionRevision);
            assertEquals("v27.0", channel.graphApiVersion);
            assertEquals("210863fc6c222fbb02ba3046550eb29590a991386aa090233bfba77b3d31082e", channel.verificationIdentity());
            var credential = channels.credential(channel.scope);
            assertNotNull(credential);
            assertEquals("INSTAGRAM", credential.provider);
            assertEquals("PROFESSIONAL", credential.accountType);
            assertEquals(channel.info.externalAccountId, credential.externalAccountId);
            assertEquals(channel.graphApiVersion, credential.graphApiVersion);
            report.addProperty("channelId", channel.info.channelId);
            report.addProperty("revision", channel.info.connectionRevision);
            report.addProperty("currentGrantSha256", channel.verificationIdentity());
            MetricWireBudget budget = new MetricWireBudget(1, okhttp3.HttpUrl.get(MetricMediaMetadata.URL));
            OkHttpClient client = budget.client();
            awaitWireArm(context, report, args.getString("metricWireNonce"), 1);
            assertEquals(channel.verificationIdentity(), channels.find(channel.info.channelId).verificationIdentity());
            try {
                report.add("metadata", MetricMediaMetadata.read(client, credential.accessToken));
                report.addProperty("status", report.getAsJsonObject("metadata").get("status").getAsString());
            } catch (IOException failure) {
                report.addProperty("status", "METADATA_TRANSPORT_FAILURE_STOP");
            } finally {
                client.dispatcher().executorService().shutdownNow();
                client.connectionPool().evictAll();
            }
            assertEquals(channel.verificationIdentity(), channels.find(channel.info.channelId).verificationIdentity());
            report.addProperty("admittedOperations", budget.admittedOperations.get());
            report.addProperty("networkAttempts", budget.networkAttempts.get());
            report.addProperty("sentRequests", budget.sentRequests.get());
            report.addProperty("productionMediaVerification", "UNVERIFIED_CALLER_INPUT");
            assertEquals(before, MetricInventory.read(context));
            save(context, report);
        } finally { database.close(); }
    }

    /** A separate approved owner GET creates the current-install root; no comment grant is inferred. */
    private static void postImport(Context context, android.os.Bundle args, JsonObject report) throws Exception {
        String id = args.getString("metricChannel"), postId = args.getString("metricPostId");
        assertNotNull("Choose a current Channel from inventory", id);
        assertNotNull("Choose one Instagram media ID", postId);
        assertTrue("Exact IG media ID required", postId.matches("[0-9]{5,30}"));
        int limit = Integer.parseInt(args.getString("metricRequestBudget", "0"));
        assertEquals("One owner GET needs its own approval", 1, limit);
        AppDatabase database = AppDatabase.open(context);
        try {
            ChannelRepository channels = new ChannelRepository(database,
                    new EncryptedSecretStore(context, SecretNamespace.SOCIAL_TOKEN));
            ChannelRepository.Snapshot channel = channels.find(id);
            assertNotNull("Current Channel required", channel);
            assertTrue("Current credential required", channel.connected());
            assertEquals(Platform.INSTAGRAM, channel.info.platform);
            assertEquals(AccountType.PROFESSIONAL, channel.info.accountType);
            assertEquals("v27.0", channel.graphApiVersion);
            report.addProperty("channelId", id);
            report.addProperty("revision", channel.info.connectionRevision);
            report.addProperty("postId", postId);
            okhttp3.HttpUrl approved = new okhttp3.HttpUrl.Builder().scheme("https").host("graph.facebook.com")
                    .addPathSegment("v27.0").addPathSegment(postId)
                    .addQueryParameter("fields", "id,owner{id}").build();
            MetricWireBudget budget = new MetricWireBudget(limit, approved);
            PublishedPostRepository posts = PublishedPostRepository.forProduction(new CommentRoomStore(database).posts);
            awaitWireArm(context, report, args.getString("metricWireNonce"), limit);
            try {
                var result = new InstagramPostOwnershipAccess(channels, budget.client()).importPost(
                        posts, PublishedPostScope.from(channel.info), postId);
                report.addProperty("importStatus", result.status.name());
                report.addProperty("status", result.status == PublishedPostRepository.Status.COMMITTED
                        ? "OWNER_VERIFIED_ROOT_COMMITTED" : "ROOT_NOT_COMMITTED");
                if (result.status == PublishedPostRepository.Status.COMMITTED && !result.entries.isEmpty())
                    report.addProperty("localPostId", result.entries.get(0).post.id);
            } catch (IOException ownerFailure) {
                report.addProperty("status", "OWNER_NOT_VERIFIED");
            }
            report.addProperty("admittedOperations", budget.admittedOperations.get());
            report.addProperty("networkAttempts", budget.networkAttempts.get());
            report.addProperty("sentRequests", budget.sentRequests.get());
            save(context, report);
        } finally { database.close(); }
    }

    /** Explicit single-target IG reach session. Media is recorded as caller input, never verified by metric GET. */
    private static void postSession(Context context, android.os.Bundle args, JsonObject report, String phase) throws Exception {
        assertTrue("Unknown POST phase", Arrays.asList("postVerify", "postCollect", "postReadback").contains(phase));
        String id = args.getString("metricChannel"), postId = args.getString("metricPostId");
        assertNotNull("Choose a channel from inventory", id);
        assertNotNull("Choose an owned post from inventory", postId);
        assertTrue("Exact IG media ID required", postId.matches("[0-9]{5,30}"));
        String label = args.getString("metricLabel", "T1");
        assertTrue("Simple stable label required", label.matches("[A-Za-z0-9_-]{1,40}"));
        PublishedPostMetricBindings.MediaType media = PublishedPostMetricBindings.MediaType.valueOf(
                args.getString("metricMedia", ""));
        assertTrue("Only IG media categories are admitted", Arrays.asList(
                PublishedPostMetricBindings.MediaType.IMAGE, PublishedPostMetricBindings.MediaType.VIDEO,
                PublishedPostMetricBindings.MediaType.CAROUSEL).contains(media));
        int limit = "postReadback".equals(phase) ? 0 : Integer.parseInt(args.getString("metricRequestBudget", "0"));
        assertTrue("A positive approved POST request budget is required", "postReadback".equals(phase) || limit > 0);
        AppDatabase database = AppDatabase.open(context);
        try {
            ChannelRepository channels = new ChannelRepository(database,
                    new EncryptedSecretStore(context, SecretNamespace.SOCIAL_TOKEN));
            ChannelRepository.Snapshot channel = channels.find(id);
            assertNotNull("Current Channel required", channel);
            if (!"postReadback".equals(phase)) assertTrue("Current credential required", channel.connected());
            assertEquals(Platform.INSTAGRAM, channel.info.platform);
            assertEquals(FollowerRequest.Account.INSTAGRAM_PROFESSIONAL, ChannelMetricProvider.account(channel.info));
            String version = channel.graphApiVersion;
            assertNotNull("Pinned IG API version required", version);
            Snapshot.Scope scope = new Snapshot.Scope(channel.info.platform, FollowerRequest.Account.INSTAGRAM_PROFESSIONAL,
                    id, channel.info.externalAccountId, channel.info.connectionRevision);
            PublishedPostRepository posts = PublishedPostRepository.forProduction(new CommentRoomStore(database).posts);
            PublishedPostRepository.LookupResult owned = posts.lookupByExternalId(PublishedPostScope.from(channel.info), postId);
            assertEquals("Exact local PublishedPost ownership required", PublishedPostRepository.Status.FOUND, owned.status);
            report.addProperty("channelId", id);
            report.addProperty("revision", scope.connectionRevision());
            report.addProperty("postId", postId);
            report.addProperty("localPostId", owned.post.id);
            report.addProperty("mediaInput", media.name());
            report.addProperty("mediaVerification", "UNVERIFIED_CALLER_INPUT");
            MetricJob job = new PostLiveJobJournal(context.getSharedPreferences(
                    "sp045_live_post_requests", Context.MODE_PRIVATE)).job(phase, label, scope, version,
                    postId, owned.post.id, owned.post.ownershipEvidenceRef, media,
                    channel.verificationIdentity(), System.currentTimeMillis());
            MetricWireBudget budget = null;
            if (!"postReadback".equals(phase)) {
                okhttp3.HttpUrl approved = new okhttp3.HttpUrl.Builder().scheme("https").host("graph.facebook.com")
                        .addPathSegment(version).addPathSegment(postId).addPathSegment("insights")
                        .addQueryParameter("metric", "reach").build();
                budget = new MetricWireBudget(limit, approved);
                ChannelMetricProvider provider = new ChannelMetricProvider(channels, posts, budget.client());
                awaitWireArm(context, report, args.getString("metricWireNonce"), limit);
                if ("postVerify".equals(phase)) {
                    PostRequest target = new PostRequest(FollowerRequest.Account.INSTAGRAM_PROFESSIONAL,
                            id, scope.connectionRevision(), scope.externalAccountId(), postId, version,
                            job.collectionId(), PostRequest.Query.IG_REACH, null);
                    CountDownLatch done = new CountDownLatch(1);
                    AtomicReference<ChannelMetricProvider.PostVerification> observed = new AtomicReference<>();
                    var handle = provider.verifyPost(target, media, value -> { observed.set(value); done.countDown(); });
                    try { assertTrue("POST verification timed out", done.await(25, TimeUnit.SECONDS)); }
                    finally { handle.cancel(); }
                    report.addProperty("metricVerified", observed.get().verified());
                    report.addProperty("adapterStatus", observed.get().observation().status.name());
                    report.addProperty("status", observed.get().verified()
                            ? "POST_METRIC_VERIFIED_MEDIA_UNVERIFIED_NO_T1" : "POST_NOT_VERIFIED");
                } else {
                    RoomSnapshotDao snapshots = new RoomSnapshotDao(database, FollowerResult.Source.API_THAT,
                            new RoomPostOwnership(database, FollowerResult.Source.API_THAT));
                    MetricCollectionCoordinator collector = new MetricCollectionCoordinator(snapshots,
                            FollowerResult.Source.API_THAT, provider, System::currentTimeMillis, () -> true,
                            provider::afterCommit);
                    MetricCollectionCoordinator.Result result = collector.run(job, 0, new MetricCollectionCoordinator.Control());
                    report.addProperty("collectionState", result.state().name());
                    report.addProperty("status", "POST_COLLECTION_ATTEMPT_FINISHED");
                }
            }
            report.addProperty("admittedOperations", budget == null ? 0 : budget.admittedOperations.get());
            report.addProperty("networkAttempts", budget == null ? 0 : budget.networkAttempts.get());
            report.addProperty("sentRequests", budget == null ? 0 : budget.sentRequests.get());
            if (!"postVerify".equals(phase)) {
                RoomSnapshotDao snapshots = new RoomSnapshotDao(database, FollowerResult.Source.API_THAT,
                        new RoomPostOwnership(database, FollowerResult.Source.API_THAT));
                Snapshot.Key subject = new Snapshot.Key(id, Snapshot.Subject.POST, owned.post.id, job.collectionId());
                Snapshot saved = snapshots.transaction(tx -> tx.snapshot(subject));
                report.addProperty("label", label);
                report.addProperty("collectionId", job.collectionId());
                report.addProperty("collectionStartedAt", job.collectionStartedAt());
                report.addProperty("measurementSaved", saved != null);
                if (saved != null) { report.addProperty("snapshotId", saved.snapshotId()); report.add("samples", new Gson().toJsonTree(saved.samples())); }
                report.add("attempts", new Gson().toJsonTree(snapshots.transaction(tx -> tx.attemptsForCollection(subject))));
                if ("postReadback".equals(phase)) report.addProperty("status", "POST_READBACK_ONLY");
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
