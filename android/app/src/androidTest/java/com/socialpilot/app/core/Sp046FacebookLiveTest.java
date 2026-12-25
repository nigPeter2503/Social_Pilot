package com.socialpilot.app.core;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.*;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.metrics.*;
import com.socialpilot.app.data.security.EncryptedSecretStore;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import com.socialpilot.app.domain.contract.social.Platform;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.*;
import org.junit.*;
import static org.junit.Assert.*;

/** Opt-in diagnostic only. Compile on pinned v7 source for the unchanged continuous live clone.
 * Normal test runs skip this class. Never constructs AppContainer, migrates or schedules work. */
public final class Sp046FacebookLiveTest {
    private static final String CHANNEL = "177aaa57-8803-4f30-ae25-68f82da5a07b";
    private static final String ACCOUNT = "1427548503779474";
    private static final String POST = Sp046FacebookPlan.POST;
    private static final String GRANT = "f3fc29dc87a38f33adc29de972bcc14b30efe952ab90b89f47459083d70ee18b";
    private static final List<String> PHASES = Sp046FacebookPlan.PHASES;
    private final Gson json = new Gson();

    @Test public void approvedFacebookSession() throws Exception {
        var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Separate explicit approval required", "true".equals(args.getString("sp046Live")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("com.socialpilot.app.manualqa", context.getPackageName());
        assertEquals(MetricLiveRunner.IsolatedApplication.class, context.getApplicationContext().getClass());
        String phase = args.getString("sp046Phase", "PREFLIGHT");
        boolean ownerImportAuthorized = "true".equals(args.getString("sp046OwnerImport"));
        String followupApproval = args.getString("sp046ShareFollowup");
        boolean followup = Sp046ShareFollowupPlan.APPROVAL.equals(followupApproval);
        String resolveApproval = args.getString("sp046ResolveApproval");
        JsonObject report = new JsonObject(); report.addProperty("phase", phase);
        report.addProperty("pid", android.os.Process.myPid()); report.addProperty("at", System.currentTimeMillis());
        report.addProperty("channelId", CHANNEL); report.addProperty("providerAccountId", ACCOUNT);
        report.addProperty("postId", POST); report.addProperty("revision", 1);
        report.addProperty("ownerImportAuthorized", ownerImportAuthorized);
        if (followup) report.addProperty("followupApproval", followupApproval);
        if (Sp046ResolvePlan.APPROVAL.equals(resolveApproval)) report.addProperty("resolveApproval", resolveApproval);
        report.addProperty("startup", "ISOLATED_APPLICATION_IN_MEMORY_WORKMANAGER");
        JsonObject before = MetricInventory.read(context); report.add("inventoryBefore", before);
        assertEquals("Do not silently migrate the live clone", 7, before.get("appDatabaseVersion").getAsInt());
        assertEquals(0, before.get("pendingPublishJobs").getAsInt());
        AppDatabase db = AppDatabase.open(context);
        MetricWireBudget budget = null;
        try {
            assertEquals(7, db.getOpenHelper().getReadableDatabase().getVersion());
            ChannelRepository channels = new ChannelRepository(db, new EncryptedSecretStore(context, SecretNamespace.SOCIAL_TOKEN));
            ChannelRepository.Snapshot pinned = channels.find(CHANNEL);
            assertNotNull(pinned); assertTrue(pinned.connected());
            assertEquals(Platform.FACEBOOK, pinned.info.platform); assertEquals(ACCOUNT, pinned.info.externalAccountId);
            assertEquals(1, pinned.info.connectionRevision); assertEquals("v27.0", pinned.graphApiVersion);
            assertEquals("Current grant changed: stop before GET", GRANT, pinned.verificationIdentity());
            report.addProperty("currentGrantSha256", pinned.verificationIdentity());
            PublishedPostRepository posts = PublishedPostRepository.forProduction(new CommentRoomStore(db).posts);
            var owned = posts.lookupByExternalId(PublishedPostScope.from(pinned.info), POST);
            report.addProperty("ownedTargetStatus", owned.status.name());
            if (owned.post != null) { report.addProperty("localPostId", owned.post.id); report.addProperty("ownershipEvidenceRef", owned.post.ownershipEvidenceRef); }
            JsonArray localRoots = new JsonArray();
            try (var cursor = db.getOpenHelper().getReadableDatabase().query("SELECT id,channelId,externalPostId FROM published_posts")) {
                while (cursor.moveToNext()) {
                    JsonObject root = new JsonObject(); root.addProperty("localPostId", cursor.getString(0));
                    root.addProperty("channelId", cursor.getString(1)); root.addProperty("externalPostId", cursor.getString(2)); localRoots.add(root);
                }
            }
            report.add("localRootIdentities", localRoots);
            var prefs = context.getSharedPreferences("sp046_approved_live10_20261211", Context.MODE_PRIVATE);
            Map<String, Boolean> used = new LinkedHashMap<>(), passed = new LinkedHashMap<>();
            List<String> receiptNames = new ArrayList<>(PHASES); receiptNames.add("VS2"); receiptNames.add(Sp046ResolvePlan.PHASE);
            for (String receipt : receiptNames) {
                used.put(receipt, prefs.getBoolean("used-" + receipt, false));
                passed.put(receipt, prefs.getBoolean("ok-" + receipt, false));
            }
            report.add("phaseReceipts", json.toJsonTree(Map.of("used", used, "passed", passed)));
            RoomSnapshotDao snapshots = new RoomSnapshotDao(db, FollowerResult.Source.API_THAT, new RoomPostOwnership(db, FollowerResult.Source.API_THAT));
            Snapshot.Scope scope = new Snapshot.Scope(Platform.FACEBOOK, FollowerRequest.Account.FACEBOOK_PAGE, CHANNEL, ACCOUNT, 1);
            if ("PREFLIGHT".equals(phase) || "READBACK".equals(phase)) {
                JsonArray history = new JsonArray();
                for (var channel : channels.list()) {
                    var account = ChannelMetricProvider.account(channel.info);
                    var current = new Snapshot.Scope(channel.info.platform, account, channel.info.channelId,
                            channel.info.externalAccountId, channel.info.connectionRevision);
                    var saved = snapshots.read(current, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
                    JsonObject row = new JsonObject(); row.addProperty("channelId", channel.info.channelId);
                    row.add("snapshots", json.toJsonTree(saved.snapshots())); row.add("attempts", json.toJsonTree(saved.attempts())); history.add(row);
                }
                report.add("roomHistory", history); report.addProperty("sentRequests", 0);
                report.addProperty("admittedOperations", 0); report.addProperty("networkAttempts", 0);
                report.addProperty("status", owned.status == PublishedPostRepository.Status.FOUND ? "LOCAL_PREFLIGHT_READY"
                        : ownerImportAuthorized && owned.status == PublishedPostRepository.Status.MISSING
                        ? "OWNER_IMPORT_PREFLIGHT_READY" : "OWNED_TARGET_MISMATCH_STOP");
                save(context, report); return;
            }
            if (Sp046ResolvePlan.PHASE.equals(phase)) {
                Sp046ResolvePlan.requireFresh(resolveApproval, used, passed);
                assertEquals(PublishedPostRepository.Status.FOUND, owned.status);
                assertEquals(Sp046ShareFollowupPlan.LOCAL_POST, owned.post.id);
                assertEquals("Exactly one separately approved discovery GET", "1", args.getString("metricRequestBudget"));
                report.addProperty("anchorPostId", POST); report.remove("postId");
                report.addProperty("anchorLocalPostId", owned.post.id); report.remove("localPostId");
                report.addProperty("targetPfbid", Sp046ResolvePlan.PFBID);
                report.addProperty("approvedUrl", Sp046ResolvePlan.URL);
                String journalBefore = channels.postMetricEvidence(CHANNEL);
                var historyBefore = snapshots.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
                budget = new MetricWireBudget(1, HttpUrl.get(Sp046ResolvePlan.URL));
                awaitArm(context, report, args.getString("metricWireNonce"));
                assertTrue(prefs.edit().putBoolean("used-" + phase, true).commit());
                var credential = channels.credential(pinned.scope); assertNotNull(credential);
                assertTrue(channels.isCurrentGrant(credential));
                assertTrue(pinned.sameGrant(channels.find(CHANNEL)));
                Request request = new Request.Builder().url(Sp046ResolvePlan.URL).get()
                        .header("Authorization", "Bearer " + credential.accessToken).build();
                JsonObject resolution;
                try (Response response = budget.client().newCall(request).execute();
                        ResponseBody peek = response.peekBody(Sp046ResolvePlan.MAX_BYTES + 1)) {
                    resolution = Sp046ResolvePlan.inspect(response.code(), peek.string(), peek.contentLength() > Sp046ResolvePlan.MAX_BYTES);
                }
                assertTrue(channels.isCurrentGrant(credential));
                assertEquals(GRANT, channels.find(CHANNEL).verificationIdentity());
                assertEquals(journalBefore, channels.postMetricEvidence(CHANNEL));
                assertEquals(json.toJson(historyBefore), json.toJson(snapshots.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE)));
                JsonObject after = MetricInventory.read(context); assertEquals(before, after);
                boolean resolved = resolution.get("resolved").getAsBoolean();
                report.add("resolution", resolution); report.add("inventoryAfter", after);
                report.addProperty("receivedAt", System.currentTimeMillis()); report.addProperty("phasePassed", resolved);
                report.addProperty("status", resolved ? "TARGET_RESOLVED_READ_ONLY_NO_ROOT_GRANT_MEASUREMENT" : "TARGET_UNRESOLVED_STOP");
                report.addProperty("measurementCreated", false); report.addProperty("rootCreated", false); report.addProperty("grantCreated", false);
                assertTrue(prefs.edit().putBoolean("ok-" + phase, resolved).commit());
                return;
            }
            String originalPhase = followup ? Sp046ShareFollowupPlan.originalPhase(phase) : phase;
            int index = PHASES.indexOf(originalPhase); assertTrue("Unknown approved phase", index >= 0);
            if (followup) {
                Sp046ShareFollowupPlan.requireReady(followupApproval, phase, used, passed);
                assertEquals(PublishedPostRepository.Status.FOUND, owned.status);
                assertEquals(Sp046ShareFollowupPlan.LOCAL_POST, owned.post.id);
                assertEquals("sp046-fb-owner-readback-O1", owned.post.ownershipEvidenceRef);
            }
            assertTrue("Only the separately authorized owner phase can precede local root creation",
                    owned.status == PublishedPostRepository.Status.FOUND || index == 0 && ownerImportAuthorized
                            && owned.status == PublishedPostRepository.Status.MISSING);
            assertEquals("Exactly one approved request per phase", "1", args.getString("metricRequestBudget"));
            assertFalse("No retry or redelivery of a wire phase", prefs.getBoolean("used-" + phase, false));
            if (!followup && index > 0) assertTrue("Previous phase did not pass", prefs.getBoolean("ok-" + PHASES.get(index - 1), false));
            if (index >= 4) for (String verify : new String[]{"VR","VC",followup ? "VS2" : "VS"}) assertTrue(prefs.getBoolean("ok-" + verify, false));
            if (index >= 7) assertTrue("Real T2 must be later than matching T1", System.currentTimeMillis()
                    - prefs.getLong("received-" + PHASES.get(index - 3), Long.MAX_VALUE) >= 60000);
            String url = Sp046FacebookPlan.url(originalPhase); report.addProperty("approvedUrl", url);
            budget = new MetricWireBudget(1, HttpUrl.get(url));
            awaitArm(context, report, args.getString("metricWireNonce"));
            assertTrue("Persist phase consumption before provider IO", prefs.edit().putBoolean("used-" + phase, true).commit());
            var current = channels.find(CHANNEL); assertTrue(pinned.sameGrant(current)); assertEquals(GRANT, current.verificationIdentity());
            boolean success;
            if (index == 0) {
                var historyBeforeOwner = snapshots.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
                String journalBeforeOwner = channels.postMetricEvidence(CHANNEL);
                var credential = channels.credential(pinned.scope); assertNotNull(credential);
                assertTrue(channels.isCurrentGrant(credential));
                Request wire = new Request.Builder().url(url).get().header("Authorization", "Bearer " + credential.accessToken).build();
                try (Response response = budget.client().newCall(wire).execute()) {
                    report.addProperty("httpStatus", response.code());
                    JsonObject body = JsonParser.parseString(response.body().string()).getAsJsonObject();
                    if (body.has("error")) {
                        JsonObject error = body.getAsJsonObject("error");
                        if (error.has("code")) report.add("providerCode", error.get("code"));
                        success = false;
                    } else success = Sp046FacebookPlan.exactOwner(response.code(), body, ACCOUNT);
                    assertTrue(channels.isCurrentGrant(credential));
                    report.addProperty("status", success ? "EXACT_POST_OWNER_READBACK" : "OWNER_RESPONSE_REJECTED_STOP");
                }
                if (success && owned.status == PublishedPostRepository.Status.MISSING) {
                    assertTrue(ownerImportAuthorized);
                    long ownerReceivedAt = System.currentTimeMillis();
                    var imported = channels.writeIfCurrentGrant(pinned, () -> {
                        var latest = posts.lookupByExternalId(PublishedPostScope.from(pinned.info), POST);
                        assertEquals("Concurrent root change: stop", PublishedPostRepository.Status.MISSING, latest.status);
                        return posts.revalidateOwnership(new PublishedPostInput.Ownership(PublishedPostScope.from(pinned.info),
                                POST, "sp046-fb-owner-readback-O1"), ownerReceivedAt);
                    });
                    assertNotNull("Grant changed during owner read", imported);
                    assertEquals(PublishedPostRepository.Status.COMMITTED, imported.status);
                    assertEquals(1, imported.entries.size());
                    assertEquals(PublishedPostRepository.Action.INSERTED, imported.entries.get(0).action);
                    var local = posts.lookupByExternalId(PublishedPostScope.from(pinned.info), POST);
                    assertEquals(PublishedPostRepository.Status.FOUND, local.status);
                    assertEquals(imported.entries.get(0).post.id, local.post.id);
                    report.addProperty("localPostId", local.post.id); report.addProperty("rootImported", true);
                    report.addProperty("ownedTargetStatusAfter", local.status.name());
                    report.addProperty("ownerReadbackReceivedAt", ownerReceivedAt);
                    report.addProperty("ownershipEvidenceRef", local.post.ownershipEvidenceRef);
                    report.addProperty("status", "EXACT_OWNER_ROOT_IMPORTED_NO_METRIC_GRANT");
                }
                assertEquals("Owner must not change the metric journal", journalBeforeOwner, channels.postMetricEvidence(CHANNEL));
                assertEquals("Owner must not create a metric sample/attempt", json.toJson(historyBeforeOwner),
                        json.toJson(snapshots.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE)));
                report.addProperty("measurementCreated", false);
            } else {
                PostRequest.Query query = Sp046FacebookPlan.query(originalPhase);
                String group = index < 4 ? phase : phase.substring(0, 2);
                if (!prefs.contains("id-" + group)) assertTrue(prefs.edit().putString("id-" + group, UUID.randomUUID().toString())
                        .putLong("start-" + group, System.currentTimeMillis()).commit());
                String collection = prefs.getString("id-" + group, null); long started = prefs.getLong("start-" + group, 0);
                var request = new PostRequest(FollowerRequest.Account.FACEBOOK_PAGE, CHANNEL, 1, ACCOUNT, POST, "v27.0", collection, query, null);
                OkHttpClient client = budget.client();
                if (query == PostRequest.Query.FB_SHARES) client = client.newBuilder().addInterceptor(chain -> {
                    Response response = chain.proceed(chain.request());
                    // Observe only this already-approved response; no diagnostic request or body persistence.
                    try (ResponseBody peek = response.peekBody(Sp046ShareResponseShape.MAX_BYTES + 1)) {
                        report.add("shareWireShape", Sp046ShareResponseShape.inspect(response.code(), peek.string(),
                                peek.contentLength() > Sp046ShareResponseShape.MAX_BYTES, POST));
                    }
                    return response;
                }).build();
                ChannelMetricProvider provider = new ChannelMetricProvider(channels, posts, client);
                report.addProperty("mediaInput", "IMAGE"); report.addProperty("mediaVerification", "UNVERIFIED_CALLER_INPUT");
                if (index < 4) {
                    var prior = snapshots.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
                    CountDownLatch done = new CountDownLatch(1); AtomicReference<ChannelMetricProvider.PostVerification> result = new AtomicReference<>();
                    var handle = provider.verifyPost(request, PublishedPostMetricBindings.MediaType.IMAGE, value -> { result.set(value); done.countDown(); });
                    try { assertTrue("Verify timeout; no retry", done.await(25, TimeUnit.SECONDS)); } finally { handle.cancel(); }
                    var value = result.get(); success = value.verified(); report.addProperty("verified", success);
                    report.addProperty("adapterStatus", value.observation().status.name());
                    report.addProperty("providerFailure", value.observation().failure == null ? null : value.observation().failure.name());
                    report.add("providerError", json.toJsonTree(value.observation().error));
                    JsonArray missing = new JsonArray(); for (var sample : value.observation().samples) if (sample.missingReason != null) missing.add(sample.missingReason.name());
                    report.add("missingReasons", missing);
                    var after = snapshots.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
                    assertEquals("Verify must not create sample/attempt", json.toJson(prior), json.toJson(after));
                    report.addProperty("measurementCreated", false);
                    report.addProperty("status", success ? "CURRENT_TARGET_VERIFIED_NOT_T1" : "VERIFY_REJECTED_STOP");
                } else {
                    MetricJob job = new MetricJob(collection, started, scope, "v27.0", false, List.of(new MetricJob.PostTarget(POST, query, null)));
                    var collector = new MetricCollectionCoordinator(snapshots, FollowerResult.Source.API_THAT, provider, System::currentTimeMillis, () -> true, provider::afterCommit);
                    var result = collector.run(job, 0, new MetricCollectionCoordinator.Control());
                    Snapshot.Key key = new Snapshot.Key(CHANNEL, Snapshot.Subject.POST, owned.post.id, collection);
                    var saved = snapshots.transaction(tx -> tx.snapshot(key));
                    report.addProperty("collectionId", collection); report.addProperty("collectionStartedAt", started);
                    report.addProperty("collectionState", result.state().name()); report.add("errors", json.toJsonTree(result.errors()));
                    report.addProperty("measurementCreated", saved != null);
                    if (saved != null) { report.addProperty("snapshotId", saved.snapshotId()); report.add("samples", json.toJsonTree(saved.samples())); }
                    report.add("attempts", json.toJsonTree(snapshots.transaction(tx -> tx.attemptsForCollection(key))));
                    success = result.state() == MetricCollectionCoordinator.State.COMPLETE && saved != null;
                    report.addProperty("status", success ? "RAW_COLLECTION_COMMITTED_ALIGNMENT_UNVERIFIED" : "COLLECTION_STOP");
                }
            }
            long received = System.currentTimeMillis(); report.addProperty("receivedAt", received);
            assertTrue(prefs.edit().putBoolean("ok-" + phase, success).putLong("received-" + phase, received).commit());
            report.addProperty("phasePassed", success);
            report.add("inventoryAfter", MetricInventory.read(context));
        } finally {
            report.addProperty("admittedOperations", budget == null ? 0 : budget.admittedOperations.get());
            report.addProperty("networkAttempts", budget == null ? 0 : budget.networkAttempts.get());
            report.addProperty("sentRequests", budget == null ? 0 : budget.sentRequests.get());
            save(context, report); db.close();
        }
    }

    private void awaitArm(Context context, JsonObject report, String nonce) throws Exception {
        assertNotNull(nonce); assertTrue(nonce.matches("[A-Za-z0-9_-]{1,80}"));
        JsonObject ready = report.deepCopy(); ready.remove("inventoryBefore"); ready.remove("localRootIdentities");
        ready.addProperty("nonce", nonce); ready.addProperty("limit", 1);
        try (Writer out = new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(), "sp046-wire-ready.json")), StandardCharsets.UTF_8)) { out.write(json.toJson(ready)); }
        File arm = new File(context.getFilesDir(), "sp046-wire-arm-" + nonce);
        long deadline = android.os.SystemClock.elapsedRealtime() + 60000;
        while (!arm.isFile() && android.os.SystemClock.elapsedRealtime() < deadline) Thread.sleep(50);
        assertTrue("No host arm: fail closed without provider IO", arm.isFile()); assertTrue(arm.delete());
    }
    private void save(Context context, JsonObject report) throws IOException {
        try (Writer out = new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(), "sp046-live-report.json")), StandardCharsets.UTF_8)) { out.write(json.toJson(report)); }
    }
}
