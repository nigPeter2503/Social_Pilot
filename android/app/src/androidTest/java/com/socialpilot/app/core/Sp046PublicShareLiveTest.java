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
public final class Sp046PublicShareLiveTest {
    private static final String CHANNEL = "177aaa57-8803-4f30-ae25-68f82da5a07b";
    private static final String ACCOUNT = "1427548503779474";
    private static final String POST = Sp046ConfirmedPlan.POST;
    private static final String GRANT = "f3fc29dc87a38f33adc29de972bcc14b30efe952ab90b89f47459083d70ee18b";
    private static final List<String> PHASES = Sp046PublicSharePlan.PHASES;
    private final Gson json = new Gson();

    @Test public void approvedFacebookSession() throws Exception {
        var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Separate explicit approval required", "true".equals(args.getString("sp046PublicShareLive")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("com.socialpilot.app.manualqa", context.getPackageName());
        assertEquals(MetricLiveRunner.IsolatedApplication.class, context.getApplicationContext().getClass());
        String phase = args.getString("sp046Phase", "PREFLIGHT");
        String approval = args.getString("sp046PublicShareApproval");
        assertEquals(Sp046PublicSharePlan.APPROVAL, approval);
        JsonObject report = new JsonObject(); report.addProperty("phase", phase);
        report.addProperty("pid", android.os.Process.myPid()); report.addProperty("at", System.currentTimeMillis());
        report.addProperty("channelId", CHANNEL); report.addProperty("providerAccountId", ACCOUNT);
        report.addProperty("postId", POST); report.addProperty("revision", 1);
        report.addProperty("publicShareApproval", approval);
        report.addProperty("userConfirmedTarget", true);
        report.addProperty("providerPfbidMappingVerified", false);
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
            assertEquals(PublishedPostRepository.Status.FOUND, owned.status);
            assertEquals(Sp046ConfirmedPlan.LOCAL_POST, owned.post.id);
            var historyPrefs = context.getSharedPreferences("sp046_approved_live10_20261211", Context.MODE_PRIVATE);
            Map<String, Boolean> oldUsed = new LinkedHashMap<>(), oldPassed = new LinkedHashMap<>();
            List<String> historical = new ArrayList<>(Sp046FacebookPlan.PHASES);
            historical.add("VS2"); historical.add("RESOLVE_L1");
            for (String receipt : historical) {
                oldUsed.put(receipt, historyPrefs.getBoolean("used-" + receipt, false));
                oldPassed.put(receipt, historyPrefs.getBoolean("ok-" + receipt, false));
            }
            Sp046ConfirmedPlan.requireHistory(oldUsed, oldPassed);
            report.add("historicalPhaseReceipts", json.toJsonTree(Map.of("used", oldUsed, "passed", oldPassed)));
            var prefs = context.getSharedPreferences("sp046_confirmed9_20261211", Context.MODE_PRIVATE);
            Map<String, Boolean> used = new LinkedHashMap<>(), passed = new LinkedHashMap<>();
            Map<String, Long> receivedTimes = new LinkedHashMap<>();
            for (String receipt : PHASES) {
                used.put(receipt, prefs.getBoolean("used-" + receipt, false));
                passed.put(receipt, prefs.getBoolean("ok-" + receipt, false));
                if (prefs.contains("received-" + receipt)) receivedTimes.put(receipt, prefs.getLong("received-" + receipt, 0));
            }
            report.add("phaseReceipts", json.toJsonTree(Map.of("used", used, "passed", passed)));
            var d1 = context.getSharedPreferences("sp046_shares_object_d1_20261212", Context.MODE_PRIVATE);
            boolean legacyVsUsed = prefs.getBoolean("used-NEW_VS", false), legacyVsPassed = prefs.getBoolean("ok-NEW_VS", false);
            Sp046PublicSharePlan.requireFailedHistory(legacyVsUsed, legacyVsPassed, d1.getBoolean("used", false),
                    d1.getBoolean("passed", false), d1.getLong("receivedAt", 0));
            report.add("failedPrerequisites", json.toJsonTree(Map.of("newVsUsed", legacyVsUsed, "newVsPassed", legacyVsPassed,
                    "d1Used", d1.getBoolean("used", false), "d1Passed", d1.getBoolean("passed", false), "d1ReceivedAt", d1.getLong("receivedAt", 0))));
            boolean releaseExisting = "true".equals(args.getString("sp046ReleaseExistingEight"));
            report.addProperty("releaseExistingApproved", releaseExisting);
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
                report.addProperty("status", "LOCAL_PREFLIGHT_READY");
                save(context, report); return;
            }
            Sp046PublicSharePlan.requireReady(approval, phase, releaseExisting, used, passed, receivedTimes, System.currentTimeMillis());
            long uiCount = 0, uiCheckedAt = 0;
            String uiAction = args.getString("sp046UiAction"), uiContext = args.getString("sp046UiContext");
            if (Sp046PublicSharePlan.FIRST.equals(phase)) {
                uiCount = Long.parseLong(args.getString("sp046UiCount", "0"));
                uiCheckedAt = Long.parseLong(args.getString("sp046UiCheckedAt", "0"));
                Sp046PublicSharePlan.requireUiControl(uiAction, uiContext, uiCount, uiCheckedAt, System.currentTimeMillis());
                report.add("userUiControl", json.toJsonTree(Map.of("source", "USER_DECLARATION_NOT_PROVIDER_SAMPLE",
                        "action", uiAction, "context", uiContext, "count", uiCount, "checkedAt", uiCheckedAt)));
            }
            String originalPhase = Sp046PublicSharePlan.originalPhase(phase);
            int index = Sp046FacebookPlan.PHASES.indexOf(originalPhase);
            assertTrue("No owner/import/discovery phase", index > 0);
            assertEquals("Exactly one request per phase", "1", args.getString("metricRequestBudget"));
            String url = Sp046PublicSharePlan.url(phase); report.addProperty("approvedUrl", url);
            budget = new MetricWireBudget(1, HttpUrl.get(url));
            awaitArm(context, report, args.getString("metricWireNonce"));
            if (Sp046PublicSharePlan.FIRST.equals(phase))
                Sp046PublicSharePlan.requireUiControl(uiAction, uiContext, uiCount, uiCheckedAt, System.currentTimeMillis());
            assertTrue("Persist consumption before IO", prefs.edit().putBoolean("used-" + phase, true).commit());
            assertTrue(pinned.sameGrant(channels.find(CHANNEL)));
            assertEquals(GRANT, channels.find(CHANNEL).verificationIdentity());
            boolean success;
                PostRequest.Query query = Sp046PublicSharePlan.query(phase);
                String group = index < 4 ? phase : originalPhase.substring(0, 2);
                if (!prefs.contains("id-" + group)) assertTrue(prefs.edit().putString("id-" + group, UUID.randomUUID().toString())
                        .putLong("start-" + group, System.currentTimeMillis()).commit());
                String collection = prefs.getString("id-" + group, null); long started = prefs.getLong("start-" + group, 0);
                var request = new PostRequest(FollowerRequest.Account.FACEBOOK_PAGE, CHANNEL, 1, ACCOUNT, POST, "v27.0", collection, query, null);
                OkHttpClient client = budget.client();
                if (query == PostRequest.Query.FB_SHARES) client = client.newBuilder().addInterceptor(chain -> {
                    Response response = chain.proceed(chain.request());
                    try (ResponseBody peek = response.peekBody(Sp046ShareResponseShape.MAX_BYTES + 1)) {
                        byte[] bytes = peek.bytes(); String text = new String(bytes, StandardCharsets.UTF_8);
                        boolean oversized = bytes.length > Sp046ShareResponseShape.MAX_BYTES;
                        report.add("shareWireShape", Sp046ShareResponseShape.inspect(response.code(), text, oversized, POST));
                        if (Sp046PublicSharePlan.FIRST.equals(phase)) {
                            JsonObject control = Sp046PublicSharePlan.inspectPublicControl(response.code(), text, oversized);
                            report.add("publicControlWire", control);
                            report.addProperty("providerResponseReceivedAt", System.currentTimeMillis());
                            if (!control.get("positiveControlPassed").getAsBoolean()) {
                                report.addProperty("positiveControlGuardRejectedBeforeJournal", true);
                                response.close();
                                throw new IOException("PUBLIC_POSITIVE_CONTROL_REJECTED_BEFORE_JOURNAL");
                            }
                        }
                    } catch (IOException exception) { response.close(); throw exception; }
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
                    success = result.state() == MetricCollectionCoordinator.State.COMPLETE && saved != null && !saved.samples().isEmpty();
                    if (saved != null) for (var sample : saved.samples()) success &= sample.value() != null;
                    report.addProperty("status", success ? "RAW_COLLECTION_COMMITTED_ALIGNMENT_UNVERIFIED" : "COLLECTION_STOP");
                }
            assertTrue(pinned.sameGrant(channels.find(CHANNEL)));
            assertEquals(GRANT, channels.find(CHANNEL).verificationIdentity());
            var ownedAfter = posts.lookupByExternalId(PublishedPostScope.from(pinned.info), POST);
            assertEquals(PublishedPostRepository.Status.FOUND, ownedAfter.status);
            assertEquals(owned.post.id, ownedAfter.post.id);
            assertEquals(owned.post.ownershipEvidenceRef, ownedAfter.post.ownershipEvidenceRef);
            assertEquals(before, MetricInventory.read(context));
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
        try (Writer out = new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(), "sp046-public-share-ready.json")), StandardCharsets.UTF_8)) { out.write(json.toJson(ready)); }
        File arm = new File(context.getFilesDir(), "sp046-public-share-arm-" + nonce);
        long deadline = android.os.SystemClock.elapsedRealtime() + 60000;
        while (!arm.isFile() && android.os.SystemClock.elapsedRealtime() < deadline) Thread.sleep(50);
        assertTrue("No host arm: fail closed without provider IO", arm.isFile()); assertTrue(arm.delete());
    }
    private void save(Context context, JsonObject report) throws IOException {
        try (Writer out = new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(), "sp046-public-share-report.json")), StandardCharsets.UTF_8)) { out.write(json.toJson(report)); }
    }
}
