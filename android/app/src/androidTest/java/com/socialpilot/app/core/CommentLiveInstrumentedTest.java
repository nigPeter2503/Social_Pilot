package com.socialpilot.app.core;

import static org.junit.Assert.*;

import android.content.Context;
import android.os.Bundle;
import android.os.Process;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.*;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.comment.*;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.*;
import com.socialpilot.app.data.remote.instagram.InstagramGraphClient;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.comment.*;
import com.socialpilot.app.data.security.KeystoreRecordCipher;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.social.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.*;
import org.junit.Assume;
import org.junit.Test;

/** Explicit opt-in only. Real app grant, real Meta GETs and the real socialpilot.db; no fixtures. */
public final class CommentLiveInstrumentedTest {
    private final Gson json = new Gson();
    private final List<JsonObject> pages = Collections.synchronizedList(new ArrayList<>());
    private final AtomicInteger getCount = new AtomicInteger();
    private volatile String stage = "VERIFY";
    private final JsonObject report = new JsonObject();
    private Context context;

    @Test public void productionCommentAcceptance() throws Exception {
        Bundle args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Requires explicit SP-041 live opt-in", "true".equals(args.getString("sp041Live")));
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("Normal production Application required", context.getApplicationContext() instanceof SocialPilotApplication);
        AppContainer app = ((SocialPilotApplication) context.getApplicationContext()).container();
        assertEquals("socialpilot.db", new File(app.database.getOpenHelper().getWritableDatabase().getPath()).getName());
        assertEquals(6, app.database.getOpenHelper().getWritableDatabase().getVersion());
        // Instrumentation starts a fresh process without the screen's normal restore step.
        app.channels.restore();
        String phase = args.getString("phase", "inventory");
        report.addProperty("phase", phase);
        report.addProperty("pid", Process.myPid());
        report.addProperty("at", utc());
        if ("inventory".equals(phase)) {
            JsonArray channels = new JsonArray();
            for (var channel : app.channels.list()) {
                JsonObject row = new JsonObject();
                row.addProperty("platform", channel.info.platform.name());
                row.addProperty("channelId", channel.info.channelId);
                row.addProperty("revision", channel.info.connectionRevision);
                row.addProperty("externalAccountId", channel.info.externalAccountId);
                row.addProperty("connected", channel.connected());
                row.addProperty("readComments", channel.capability(SocialOperation.READ_COMMENTS).availability.name());
                row.add("grantedScopes", json.toJsonTree(channel.grantedScopes));
                channels.add(row);
            }
            report.add("channels", channels);
            report.addProperty("status", "INVENTORY_ONLY");
            save("inventory");
            return;
        }
        String platformName = args.getString("platform", "");
        assertTrue("Explicit Meta platform required", "FACEBOOK".equals(platformName) || "INSTAGRAM".equals(platformName));
        String postId = args.getString("postId", "");
        if (!"targets".equals(phase))
            assertTrue("Explicit numeric provider target required", postId.matches("[0-9]+(?:_[0-9]+)?"));
        report.addProperty("platform", platformName);
        report.addProperty("externalPostId", postId);
        try {
            var channel = app.channels.selected(Platform.valueOf(platformName));
            assertNotNull("Connect the app through OAuth first", channel);
            assertTrue("Current connected grant required", channel.connected());
            report.addProperty("channelId", channel.info.channelId);
            report.addProperty("revision", channel.info.connectionRevision);
            report.addProperty("externalAccountId", channel.info.externalAccountId);
            String version = channel.graphApiVersion == null && "FACEBOOK".equals(platformName)
                    ? "v27.0" : channel.graphApiVersion;
            assertEquals("Verified API version required", "v27.0", version);
            boolean ig = "INSTAGRAM".equals(platformName);
            if ("targets".equals(phase)) {
                discoverTargets(app, channel, ig, version);
                report.addProperty("status", "TARGETS_ONLY");
                return;
            }
            var query = new CommentPageRequest(ig ? CommentPageRequest.Account.INSTAGRAM_PROFESSIONAL
                    : CommentPageRequest.Account.FACEBOOK_PAGE, channel.info.channelId, channel.info.connectionRevision,
                    channel.info.externalAccountId, postId, CommentPageRequest.Target.POST, postId, null,
                    ig ? CommentPageRequest.Query.IG_COMMENTS : CommentPageRequest.Query.FB_TOPLEVEL,
                    ig ? 1 : 2, null, version, null);
            report.addProperty("queryFingerprint", query.queryFingerprint);
            if ("offline".equals(phase)) {
                offlineReadback(app, query, platformName);
            } else {
                assertEquals("Unknown live phase", "collect", phase);
                collect(app, channel, query, ig);
            }
            report.addProperty("status", "PASS");
        } catch (Exception | AssertionError failure) {
            report.addProperty("status", "BLOCKED");
            report.addProperty("failureType", failure.getClass().getSimpleName());
            // Never propagate network exception messages or provider response bodies into JUnit logs.
            throw new AssertionError("SP041_LIVE_BLOCKED_" + failure.getClass().getSimpleName());
        } finally {
            report.addProperty("appLiveGetCount", getCount.get());
            synchronized (pages) { report.add("pages", json.toJsonTree(pages)); }
            save(platformName + "-" + phase);
        }
    }

    private void discoverTargets(AppContainer app, ChannelRepository.Snapshot channel, boolean ig, String version)
            throws Exception {
        OAuthExchangeResponse grant = app.channels.credential(channel.scope);
        assertNotNull("App credential unavailable", grant);
        assertTrue("Current app read scope required", grant.grantedScopes != null
                && grant.grantedScopes.contains("pages_read_engagement")
                && grant.grantedScopes.contains(ig ? "instagram_manage_comments" : "pages_read_user_content"));
        HttpUrl target = new HttpUrl.Builder().scheme("https").host("graph.facebook.com")
                .addPathSegment(version).addPathSegment(channel.info.externalAccountId)
                .addPathSegment(ig ? "media" : "published_posts")
                .addQueryParameter("fields", ig ? "id,comments_count" : "id,comments.limit(0).summary(true)")
                .addQueryParameter("limit", "10").build();
        OkHttpClient http = new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).build();
        try (Response response = http.newCall(new Request.Builder().url(target)
                .header("Authorization", "Bearer " + grant.accessToken).build()).execute()) {
            getCount.incrementAndGet();
            report.addProperty("httpStatus", response.code());
            assertTrue("Target discovery rejected", response.isSuccessful());
            JsonObject body = JsonParser.parseString(response.peekBody(524288).string()).getAsJsonObject();
            assertTrue("Target list missing data", body.has("data") && body.get("data").isJsonArray());
            assertTrue("Revision changed during discovery", app.channels.isCurrentGrant(grant));
            JsonArray targets = new JsonArray();
            for (JsonElement item : body.getAsJsonArray("data")) {
                JsonObject value = item.getAsJsonObject();
                JsonObject row = new JsonObject();
                row.add("id", value.get("id"));
                JsonElement count = ig ? value.get("comments_count") : null;
                if (!ig && value.has("comments") && value.get("comments").isJsonObject()) {
                    JsonObject comments = value.getAsJsonObject("comments");
                    if (comments.has("summary") && comments.get("summary").isJsonObject())
                        count = comments.getAsJsonObject("summary").get("total_count");
                }
                if (count != null && !count.isJsonNull()) row.add("commentCountHint", count);
                else row.addProperty("countReason", "PROVIDER_OMITTED");
                targets.add(row);
            }
            report.add("targets", targets);
            report.addProperty("countIsNotProofOfTwoRootPages", true);
        } finally {
            http.dispatcher().executorService().shutdown();
            http.connectionPool().evictAll();
        }
    }

    private void collect(AppContainer app, ChannelRepository.Snapshot channel, CommentPageRequest query, boolean ig)
            throws Exception {
        report.addProperty("step", "GRANT_CHECK");
        OAuthExchangeResponse grant = app.channels.credential(channel.scope);
        assertNotNull("App credential unavailable", grant);
        String required = ig ? "instagram_manage_comments" : "pages_read_user_content";
        assertTrue("Reconnect the app with comment scope", grant.grantedScopes != null
                && grant.grantedScopes.contains(required) && grant.grantedScopes.contains("pages_read_engagement"));
        OkHttpClient http = new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
                .addInterceptor(chain -> {
                    Request request = chain.request();
                    if (!"GET".equals(request.method()) || !request.url().isHttps()
                            || !"graph.facebook.com".equals(request.url().host()))
                        throw new IOException("Only Meta HTTPS GET is allowed");
                    getCount.incrementAndGet();
                    Response response = chain.proceed(request);
                    if (request.url().encodedPath().equals("/" + query.apiVersion + "/" + query.postId + "/comments")) {
                        JsonObject page = new JsonObject();
                        page.addProperty("stage", stage);
                        page.addProperty("at", utc());
                        page.addProperty("httpStatus", response.code());
                        page.addProperty("resumed", request.url().queryParameter("after") != null);
                        try {
                            JsonObject body = JsonParser.parseString(response.peekBody(524288).string()).getAsJsonObject();
                            JsonArray ids = new JsonArray();
                            if (body.has("data") && body.get("data").isJsonArray()) {
                                for (JsonElement item : body.getAsJsonArray("data")) {
                                    if (item.isJsonObject() && item.getAsJsonObject().has("id"))
                                        ids.add(item.getAsJsonObject().get("id").getAsString());
                                }
                            }
                            page.add("nativeIds", ids);
                            JsonObject paging = body.has("paging") && body.get("paging").isJsonObject()
                                    ? body.getAsJsonObject("paging") : new JsonObject();
                            page.addProperty("hasNext", paging.has("next") && !paging.get("next").isJsonNull());
                        } catch (RuntimeException invalid) { page.addProperty("parseState", "INVALID"); }
                        pages.add(page);
                    }
                    return response;
                }).build();
        ExecutorService io = Executors.newSingleThreadExecutor();
        try {
            report.addProperty("step", "OWNERSHIP_GET");
            new InstagramGraphClient(http, app.channels::isCurrentGrant).verifyPostOwner(grant, query.apiVersion, query.postId);
            HttpUrl probe = new HttpUrl.Builder().scheme("https").host("graph.facebook.com")
                    .addPathSegment(query.apiVersion).addPathSegment(query.postId).addPathSegment("comments")
                    .addQueryParameter("fields", "id").addQueryParameter("limit", "1").build();
            report.addProperty("step", "READ_COMMENTS_PROBE");
            try (Response response = http.newCall(new Request.Builder().url(probe)
                    .header("Authorization", "Bearer " + grant.accessToken).build()).execute()) {
                assertTrue("READ_COMMENTS probe rejected", response.isSuccessful());
                JsonObject body = JsonParser.parseString(response.peekBody(524288).string()).getAsJsonObject();
                assertTrue("READ_COMMENTS response missing data", body.has("data") && body.get("data").isJsonArray());
            }
            report.addProperty("step", "CAPABILITY_WRITE");
            // Snapshot.capability() synthesizes UNVERIFIED when no durable result exists.
            // CAS must compare a stored result, not that screen fallback; first verification uses the null expectation.
            ChannelCapability expected = null;
            for (ChannelCapability value : channel.capabilities)
                if (value.operation == SocialOperation.READ_COMMENTS) expected = value;
            report.addProperty("capabilityStoredBefore", expected != null);
            assertTrue("Revision changed during capability verification", app.channels.recordCapability(channel.scope,
                    expected, new ChannelCapability(SocialOperation.READ_COMMENTS,
                            CapabilityAvailability.AVAILABLE, null, utc())));
            var access = new ChannelCommentAccess(app.channels, http);
            report.addProperty("step", "IMPORT_POST");
            var imported = access.importPost(app.publishedPosts, PublishedPostScope.from(channel.info), query.postId);
            report.addProperty("importStatus", imported.status.name());
            assertEquals(PublishedPostRepository.Status.COMMITTED, imported.status);
            report.addProperty("localPostId", imported.entries.get(0).post.id);
            var repo = access.repository(new CommentRoomStore(app.database).comments,
                    KeystoreRecordCipher.commentCursors(), () -> NetworkStatus.of(context).isOnline(), io, 300000);
            stage = "INITIAL_SYNC";
            sync(repo, query);
            List<String> initial = ids(repo.loadCached(query, CommentStore.Handled.ALL));
            long count;
            synchronized (pages) { count = pages.stream().filter(p -> "INITIAL_SYNC".equals(p.get("stage").getAsString())).count(); }
            report.addProperty("initialPageCount", count);
            assertTrue("Choose a target requiring at least two pages", count >= 2);
            stage = "REFRESH";
            sync(repo, query);
            List<String> refreshed = ids(repo.loadCached(query, CommentStore.Handled.ALL));
            assertTrue("Refresh lost previously cached IDs", refreshed.containsAll(initial));
            report.add("initialIds", json.toJsonTree(initial));
            report.add("ids", json.toJsonTree(refreshed));
            assertEquals(CommentCheckpoint.State.COMPLETE,
                    repo.loadCached(query, CommentStore.Handled.ALL).paging());
            report.add("checkpoint", checkpoint(app, query));
        } finally {
            io.shutdownNow();
            http.dispatcher().executorService().shutdown();
            http.connectionPool().evictAll();
        }
    }

    private void offlineReadback(AppContainer app, CommentPageRequest query, String platform) throws Exception {
        assertFalse("Disable device network before offline readback", NetworkStatus.of(context).isOnline());
        JsonObject previous;
        try (Reader reader = new InputStreamReader(new FileInputStream(file(platform + "-collect")), StandardCharsets.UTF_8)) {
            previous = JsonParser.parseReader(reader).getAsJsonObject();
        }
        assertEquals("Collection must have passed", "PASS", previous.get("status").getAsString());
        assertNotEquals("Force-stop app before readback", previous.get("pid").getAsInt(), Process.myPid());
        assertEquals(previous.get("queryFingerprint").getAsString(), query.queryFingerprint);
        var repo = app.comments();
        var view = repo.loadCached(query, CommentStore.Handled.ALL);
        assertEquals(CommentRepository.State.OFFLINE_CACHED, view.state());
        assertEquals(previous.get("ids"), json.toJsonTree(ids(view)));
        JsonObject cached = checkpoint(app, query);
        assertEquals(previous.get("checkpoint"), cached);
        report.add("ids", json.toJsonTree(ids(view)));
        report.add("checkpoint", cached);
        report.addProperty("localPostId", previous.get("localPostId").getAsString());
        report.addProperty("collectionPid", previous.get("pid").getAsInt());
    }

    private void sync(CommentRepository repo, CommentPageRequest query) throws Exception {
        report.addProperty("step", stage);
        BlockingQueue<CommentSyncCoordinator.Result> done = new ArrayBlockingQueue<>(1);
        var handle = repo.refresh(query, done::offer);
        try {
            var result = done.poll(90, TimeUnit.SECONDS);
            assertNotNull("Comment sync timed out", result);
            report.addProperty("lastSyncState", result.state().name());
            report.addProperty("lastSyncReason", result.reason());
            if (result.error() != null) report.addProperty("lastSyncErrorCode", result.error().code.name());
            assertEquals("Comment sync did not reach terminal page", CommentSyncCoordinator.State.COMPLETE, result.state());
        } finally { handle.cancel(); }
    }

    private static List<String> ids(CommentRepository.View view) {
        SortedSet<String> ids = new TreeSet<>();
        for (var row : view.rows()) {
            assertEquals(CommentRecord.Source.API_THAT, row.observation.source);
            ids.add(row.observation.commentId);
        }
        assertEquals("Duplicate cached comment IDs", view.rows().size(), ids.size());
        return new ArrayList<>(ids);
    }

    private static JsonObject checkpoint(AppContainer app, CommentPageRequest query) {
        String stored = app.database.commentSync().checkpoint(query.queryFingerprint);
        assertNotNull("Persisted checkpoint required", stored);
        JsonObject value = JsonParser.parseString(stored).getAsJsonObject();
        JsonObject result = new JsonObject();
        for (String field : List.of("state", "generation", "lastPageAt", "lastCompleteSyncAt", "completedChains"))
            result.add(field, value.get(field));
        result.addProperty("continuationStored", value.has("continuation") && !value.get("continuation").isJsonNull());
        return result;
    }

    private static String utc() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date());
    }

    private File file(String suffix) { return new File(context.getFilesDir(), "sp041-live-" + suffix + ".json"); }
    private void save(String suffix) throws IOException {
        try (Writer writer = new OutputStreamWriter(new FileOutputStream(file(suffix)), StandardCharsets.UTF_8)) {
            json.toJson(report, writer);
        }
    }
}
