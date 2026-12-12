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
public final class Sp046SharesObjectLiveTest {
    private static final String CHANNEL = "177aaa57-8803-4f30-ae25-68f82da5a07b";
    private static final String ACCOUNT = "1427548503779474";
    private static final String POST = Sp046ConfirmedPlan.POST;
    private static final String GRANT = "f3fc29dc87a38f33adc29de972bcc14b30efe952ab90b89f47459083d70ee18b";
    private static final List<String> PHASES = Sp046ConfirmedPlan.PHASES;
    private final Gson json = new Gson();

    @Test public void approvedFacebookSession() throws Exception {
        var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Separate explicit approval required", "true".equals(args.getString("sp046SharesObjectLive")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("com.socialpilot.app.manualqa", context.getPackageName());
        assertEquals(MetricLiveRunner.IsolatedApplication.class, context.getApplicationContext().getClass());
        String phase = args.getString("sp046Phase", "PREFLIGHT");
        String approval = args.getString("sp046SharesObjectApproval");
        assertEquals(Sp046SharesObjectPlan.APPROVAL, approval);
        JsonObject report = new JsonObject(); report.addProperty("phase", phase);
        report.addProperty("pid", android.os.Process.myPid()); report.addProperty("at", System.currentTimeMillis());
        report.addProperty("channelId", CHANNEL); report.addProperty("providerAccountId", ACCOUNT);
        report.addProperty("postId", POST); report.addProperty("revision", 1);
        report.addProperty("objectDiagnosticApproval", approval);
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
            RoomSnapshotDao snapshots = new RoomSnapshotDao(db, FollowerResult.Source.API_THAT, new RoomPostOwnership(db, FollowerResult.Source.API_THAT));
            Snapshot.Scope scope = new Snapshot.Scope(Platform.FACEBOOK, FollowerRequest.Account.FACEBOOK_PAGE, CHANNEL, ACCOUNT, 1);
            recordDiagnosticReceipt(context, report);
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
            assertEquals(Sp046SharesObjectPlan.PHASE, phase);
            var diagnostic = context.getSharedPreferences("sp046_shares_object_d1_20261212", Context.MODE_PRIVATE);
            Sp046SharesObjectPlan.requireReady(approval, diagnostic.getBoolean("used", false), used, passed);
            assertEquals("Exactly one separately approved GET", "1", args.getString("metricRequestBudget"));
            String journalBefore = channels.postMetricEvidence(CHANNEL);
            var historyBefore = snapshots.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
            report.addProperty("approvedUrl", Sp046SharesObjectPlan.URL);
            report.addProperty("automaticResume", false); report.addProperty("measurementCreated", false);
            budget = new MetricWireBudget(1, HttpUrl.get(Sp046SharesObjectPlan.URL));
            awaitArm(context, report, args.getString("metricWireNonce"));
            assertTrue(pinned.sameGrant(channels.find(CHANNEL)));
            assertEquals(GRANT, channels.find(CHANNEL).verificationIdentity());
            var credential = channels.credential(pinned.scope); assertNotNull(credential);
            assertTrue(channels.isCurrentGrant(credential));
            assertTrue("Consume before any provider IO", diagnostic.edit().putBoolean("used", true).commit());
            Request wire = new Request.Builder().url(Sp046SharesObjectPlan.URL).get()
                    .header("Authorization", "Bearer " + credential.accessToken).build();
            JsonObject observation;
            try (Response response = budget.client().newCall(wire).execute();
                    ResponseBody peek = response.peekBody(Sp046SharesObjectPlan.MAX_BYTES + 1)) {
                long receivedAt = System.currentTimeMillis(); byte[] bytes = peek.bytes();
                observation = Sp046SharesObjectPlan.inspect(response.code(), new String(bytes, StandardCharsets.UTF_8),
                        bytes.length > Sp046SharesObjectPlan.MAX_BYTES);
                report.addProperty("receivedAt", receivedAt); report.add("objectDiagnostic", observation);
            }
            assertTrue(channels.isCurrentGrant(credential));
            assertTrue(pinned.sameGrant(channels.find(CHANNEL)));
            assertEquals(journalBefore, channels.postMetricEvidence(CHANNEL));
            var historyAfter = snapshots.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
            assertEquals(json.toJson(historyBefore.snapshots()), json.toJson(historyAfter.snapshots()));
            assertEquals(json.toJson(historyBefore.attempts()), json.toJson(historyAfter.attempts()));
            var ownedAfter = posts.lookupByExternalId(PublishedPostScope.from(pinned.info), POST);
            assertEquals(PublishedPostRepository.Status.FOUND, ownedAfter.status);
            assertEquals(json.toJson(owned.post), json.toJson(ownedAfter.post));
            assertEquals(before, MetricInventory.read(context));
            assertEquals(1, budget.admittedOperations.get()); assertEquals(1, budget.networkAttempts.get());
            assertEquals(1, budget.sentRequests.get());
            boolean success = observation.get("phasePassed").getAsBoolean();
            assertTrue(diagnostic.edit().putBoolean("passed", success).putLong("receivedAt", report.get("receivedAt").getAsLong()).commit());
            report.addProperty("phasePassed", success); report.addProperty("status", "DIAGNOSTIC_FINISHED_STOP_NO_METRIC_RESUME");
            report.add("inventoryAfter", MetricInventory.read(context));
        } finally {
            recordDiagnosticReceipt(context, report);
            report.addProperty("admittedOperations", budget == null ? 0 : budget.admittedOperations.get());
            report.addProperty("networkAttempts", budget == null ? 0 : budget.networkAttempts.get());
            report.addProperty("sentRequests", budget == null ? 0 : budget.sentRequests.get());
            save(context, report); db.close();
        }
    }

    private void recordDiagnosticReceipt(Context context, JsonObject report) {
        var prefs = context.getSharedPreferences("sp046_shares_object_d1_20261212", Context.MODE_PRIVATE);
        JsonObject receipt = new JsonObject(); receipt.addProperty("used", prefs.getBoolean("used", false));
        receipt.addProperty("passed", prefs.getBoolean("passed", false));
        receipt.addProperty("receivedAt", prefs.getLong("receivedAt", 0));
        report.add("objectDiagnosticReceipt", receipt);
    }

    private void awaitArm(Context context, JsonObject report, String nonce) throws Exception {
        assertNotNull(nonce); assertTrue(nonce.matches("[A-Za-z0-9_-]{1,80}"));
        JsonObject ready = report.deepCopy(); ready.remove("inventoryBefore"); ready.remove("localRootIdentities");
        ready.addProperty("nonce", nonce); ready.addProperty("limit", 1);
        try (Writer out = new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(), "sp046-shares-object-ready.json")), StandardCharsets.UTF_8)) { out.write(json.toJson(ready)); }
        File arm = new File(context.getFilesDir(), "sp046-shares-object-arm-" + nonce);
        long deadline = android.os.SystemClock.elapsedRealtime() + 60000;
        while (!arm.isFile() && android.os.SystemClock.elapsedRealtime() < deadline) Thread.sleep(50);
        assertTrue("No host arm: fail closed without provider IO", arm.isFile()); assertTrue(arm.delete());
    }
    private void save(Context context, JsonObject report) throws IOException {
        try (Writer out = new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(), "sp046-shares-object-report.json")), StandardCharsets.UTF_8)) { out.write(json.toJson(report)); }
    }
}
