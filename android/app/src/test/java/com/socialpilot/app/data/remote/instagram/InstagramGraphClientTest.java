package com.socialpilot.app.data.remote.instagram;

import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import com.socialpilot.app.domain.contract.social.PublishResult;
import com.socialpilot.app.domain.contract.social.AccountType;
import com.socialpilot.app.domain.contract.social.Platform;
import com.socialpilot.app.data.local.publishedpost.PublishedPostScope;
import com.socialpilot.app.data.local.publishedpost.PublishedPostInput;
import java.io.File;
import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.file.Files;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public final class InstagramGraphClientTest {
    @Rule public final TemporaryFolder files = new TemporaryFolder();
    private static final OAuthExchangeResponse CONNECTION = new OAuthExchangeResponse("test-session",
            "INSTAGRAM", "9876543210", "PROFESSIONAL", "demo_user", "test-page-token",
            null, "bearer", null, "1234567890", Collections.singletonList("instagram_basic"), "v27.0");

    @Test public void lostPublishResponseIsFollowedByAReadOnlyStatusCheck() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        InstagramGraphClient graph = new InstagramGraphClient(new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    Request request = chain.request();
                    int count = requests.incrementAndGet();
                    assertEquals("Bearer test-page-token", request.header("Authorization"));
                    if (count == 1) {
                        assertEquals("POST", request.method());
                        assertEquals("/v27.0/9876543210/media_publish", request.url().encodedPath());
                        assertTrue(request.body().isOneShot());
                        Buffer body = new Buffer();
                        request.body().writeTo(body);
                        assertEquals("creation_id=4567890123", body.readUtf8());
                        throw new IOException("Simulated lost publish response");
                    }
                    assertEquals("GET", request.method());
                    assertEquals("/v27.0/4567890123", request.url().encodedPath());
                    assertEquals("status_code", request.url().queryParameter("fields"));
                    return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                            .code(200).message("OK")
                            .body(ResponseBody.create("{\"status_code\":\"PUBLISHED\"}", null)).build();
                }).build());
        assertThrows(IOException.class, () -> graph.publishContainer(CONNECTION, "4567890123"));
        assertEquals(1, requests.get());
        assertEquals("PUBLISHED", graph.containerStatus(CONNECTION, "4567890123"));
        assertEquals(2, requests.get());
    }

    @Test public void graphRejectsRevokedTokensEvenWhenHttpStatusIsBadRequest() {
        InstagramGraphClient graph = new InstagramGraphClient(new OkHttpClient.Builder()
                .addInterceptor(chain -> new Response.Builder().request(chain.request())
                        .protocol(Protocol.HTTP_1_1).code(400).message("Bad Request")
                        .body(ResponseBody.create("{\"error\":{\"code\":190}}", null)).build()).build());
        assertThrows(InstagramGraphClient.AuthorizationExpired.class, () -> graph.validateConnection(CONNECTION));
    }

    @Test public void pageVerificationUsesReadOnlyGraphRequestAndDistinguishesRevocation() throws Exception {
        OAuthExchangeResponse page = new OAuthExchangeResponse("page-session", "FACEBOOK", "1234567890",
                "PAGE", "Page", "test-page-token", null, "bearer", null);
        AtomicInteger calls = new AtomicInteger();
        InstagramGraphClient graph = new InstagramGraphClient(new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    Request request = chain.request();
                    assertEquals("GET", request.method());
                    assertEquals("graph.facebook.com", request.url().host());
                    assertEquals("/v27.0/1234567890", request.url().encodedPath());
                    assertEquals(Collections.singleton("fields"), request.url().queryParameterNames());
                    assertEquals("Bearer test-page-token", request.header("Authorization"));
                    int response = calls.getAndIncrement();
                    if (response == 4) throw new SocketTimeoutException("fixture");
                    int[] statuses = {200, 403, 401, 200};
                    String[] bodies = {"{\"id\":\"1234567890\"}", "{\"error\":{\"code\":200}}",
                            "{\"error\":{\"code\":190}}", "{\"id\":\"9999999999\"}"};
                    return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                            .code(statuses[response]).message("Fixture")
                            .body(ResponseBody.create(bodies[response], null)).build();
                }).build());
        graph.validatePageConnection(page);
        assertThrows(InstagramGraphClient.PermissionDenied.class, () -> graph.validatePageConnection(page));
        assertThrows(InstagramGraphClient.AuthorizationExpired.class, () -> graph.validatePageConnection(page));
        assertEquals("Unexpected Graph account",
                assertThrows(IOException.class, () -> graph.validatePageConnection(page)).getMessage());
        assertThrows(SocketTimeoutException.class, () -> graph.validatePageConnection(page));
    }

    @Test public void pagePermissionErrorsUseGraphCodesAcrossHttpStatuses() {
        OAuthExchangeResponse page = new OAuthExchangeResponse("page-session", "FACEBOOK", "1234567890",
                "PAGE", "Page", "test-page-token", null, "bearer", null);
        int[][] permissionErrors = {{400, 200}, {403, 10}, {400, 299}};
        for (int[] error : permissionErrors) {
            InstagramGraphClient graph = graphError(error[0], error[1]);
            assertThrows(InstagramGraphClient.PermissionDenied.class, () -> graph.validatePageConnection(page));
        }
        assertEquals(IOException.class,
                assertThrows(IOException.class, () -> graphError(403, 300).validatePageConnection(page)).getClass());
    }

    @Test public void pagePhotoReturnsPostIdAndFetchesPermalinkWithoutResending() throws Exception {
        OAuthExchangeResponse page = new OAuthExchangeResponse("page-session", "FACEBOOK", "1234567890",
                "PAGE", "Page", "test-page-token", null, "bearer", null);
        File image = files.newFile("approved.jpg");
        Files.write(image.toPath(), new byte[] {1, 2, 3});
        String postId = "1234567890_4567890123";
        String permalink = "https://www.facebook.com/permalink.php?story_fbid=4567890123&id=1234567890";
        AtomicInteger calls = new AtomicInteger();
        InstagramGraphClient graph = new InstagramGraphClient(new OkHttpClient.Builder().addInterceptor(chain -> {
            Request request = chain.request();
            assertEquals("Bearer test-page-token", request.header("Authorization"));
            String response;
            if (calls.getAndIncrement() == 0) {
                assertEquals("POST", request.method());
                assertEquals("/v27.0/1234567890/photos", request.url().encodedPath());
                assertTrue(request.body().isOneShot());
                Buffer body = new Buffer();
                request.body().writeTo(body);
                String multipart = body.readUtf8();
                assertTrue(multipart.contains("name=\"source\""));
                assertTrue(multipart.contains("image/jpeg"));
                assertTrue(multipart.contains("Approved caption"));
                response = "{\"id\":\"9999999999\",\"post_id\":\"" + postId + "\"}";
            } else {
                assertEquals("GET", request.method());
                assertEquals("/v27.0/" + postId, request.url().encodedPath());
                assertEquals("id,permalink_url", request.url().queryParameter("fields"));
                response = "{\"id\":\"" + postId + "\",\"permalink_url\":\"" + permalink + "\"}";
            }
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(ResponseBody.create(response, null)).build();
        }).build());

        assertEquals(postId, graph.publishPagePhoto(page, image, "image/jpeg", "Approved caption"));
        assertThrows(IllegalArgumentException.class,
                () -> graph.publishPagePhoto(CONNECTION, image, "image/jpeg", "Wrong platform"));
        assertThrows(IOException.class, () -> graph.pagePostPermalink(page, "8888888888_4567890123"));
        assertEquals(permalink, graph.pagePostPermalink(page, postId));
        assertEquals(2, calls.get());
    }

    @Test public void adapterPreservesKnownPostIdWhenPermalinkReadFails() {
        PublishRequest job = new PublishRequest("request", "channel", 1, "approved-version");
        AtomicInteger calls = new AtomicInteger();
        MetaPublishAdapter adapter = new MetaPublishAdapter(new InstagramGraphClient(
                new OkHttpClient.Builder().addInterceptor(chain -> {
                    Request request = chain.request();
                    if (calls.getAndIncrement() > 0) {
                        assertEquals("GET", request.method());
                        throw new SocketTimeoutException("fixture");
                    }
                    assertEquals("POST", request.method());
                    return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                            .code(200).message("OK")
                            .body(ResponseBody.create("{\"id\":\"4567890123\"}", null)).build();
                }).build()));
        PublishResult sent = adapter.publishInstagram(job, CONNECTION, "1234567890");
        assertEquals(PublishResult.Outcome.PUBLISHED_URL_PENDING, sent.outcome);
        PublishResult pending = adapter.readPermalink(job, CONNECTION, sent.postId);
        assertEquals(PublishResult.Outcome.PUBLISHED_URL_PENDING, pending.outcome);
        assertEquals("4567890123", pending.postId);
        assertEquals(2, calls.get());
    }

    @Test public void adapterKeepsPostPendingWhenInstagramPermalinkIsNull() {
        PublishRequest job = new PublishRequest("request", "channel", 1, "approved-version");
        String postId = "4567890123";
        AtomicInteger calls = new AtomicInteger();
        MetaPublishAdapter adapter = new MetaPublishAdapter(new InstagramGraphClient(
                new OkHttpClient.Builder().addInterceptor(chain -> {
                    Request request = chain.request();
                    calls.incrementAndGet();
                    assertEquals("GET", request.method());
                    assertEquals("/v27.0/" + postId, request.url().encodedPath());
                    assertEquals("id,permalink", request.url().queryParameter("fields"));
                    String json = "{\"id\":\"" + postId + "\",\"permalink\":null}";
                    return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                            .code(200).message("OK").body(ResponseBody.create(json, null)).build();
                }).build()));

        PublishResult pending = adapter.readPermalink(job, CONNECTION, postId);

        assertEquals(PublishResult.Outcome.PUBLISHED_URL_PENDING, pending.outcome);
        assertEquals(postId, pending.postId);
        assertNull(pending.postUrl);
        assertEquals(1, calls.get());
    }

    @Test public void publishCompletionVerifiesOwnerBeforeCreatingSharedPostInput() throws Exception {
        OAuthExchangeResponse page = new OAuthExchangeResponse("page-session", "FACEBOOK", "1234567890",
                "PAGE", "Page", "test-page-token", null, "bearer", null);
        PublishedPostScope scope = new PublishedPostScope(Platform.FACEBOOK, AccountType.PAGE,
                "channel", 1, page.externalAccountId);
        String postId = "1234567890_4567890123";
        PublishResult result = PublishResult.success(new PublishRequest("job", "channel", 1, "approved"),
                postId, "https://www.facebook.com/permalink.php?story_fbid=4567890123&id=1234567890");
        AtomicInteger reads = new AtomicInteger();
        MetaPublishAdapter adapter = new MetaPublishAdapter(new InstagramGraphClient(
                new OkHttpClient.Builder().addInterceptor(chain -> {
                    Request request = chain.request();
                    assertEquals("GET", request.method());
                    assertEquals("id,from{id}", request.url().queryParameter("fields"));
                    String owner = reads.incrementAndGet() == 1 ? page.externalAccountId : "8888888888";
                    String json = "{\"id\":\"" + postId + "\",\"from\":{\"id\":\"" + owner + "\"}}";
                    return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                            .code(200).message("OK").body(ResponseBody.create(json, null)).build();
                }).build()));
        PublishedPostInput input = adapter.verifyPublishedPost(result, scope, page, 15);
        assertEquals(PublishedPostInput.Source.API_THAT, input.source);
        assertEquals(postId, input.ownership.externalPostId);
        assertNull(input.permalink);
        assertThrows(IOException.class, () -> adapter.verifyPublishedPost(result, scope, page, 16));
        assertEquals(2, reads.get());
    }

    private static InstagramGraphClient graphError(int status, int code) {
        return new InstagramGraphClient(new OkHttpClient.Builder()
                .addInterceptor(chain -> new Response.Builder().request(chain.request())
                        .protocol(Protocol.HTTP_1_1).code(status).message("Fixture")
                        .body(ResponseBody.create("{\"error\":{\"code\":" + code + "}}", null)).build()).build());
    }

    @Test public void injectedOwnershipClientRechecksGrantBeforeEveryGet() throws Exception {
        var current = new java.util.concurrent.atomic.AtomicBoolean(true);
        AtomicInteger requests = new AtomicInteger();
        var http = new OkHttpClient.Builder().addInterceptor(chain -> {
            requests.incrementAndGet();
            assertEquals("INSTAGRAM:9876543210", chain.request().tag(String.class));
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("fixture").body(ResponseBody.create(
                            "{\"id\":\"12345\",\"owner\":{\"id\":\"9876543210\"}}", null)).build();
        }).build();
        var graph = new InstagramGraphClient(http, connection -> current.get());
        graph.verifyPostOwner(CONNECTION, "v27.0", "12345");
        current.set(false);
        assertEquals("Stale Graph connection", assertThrows(IOException.class,
                () -> graph.verifyPostOwner(CONNECTION, "v27.0", "12345")).getMessage());
        assertEquals(1, requests.get());
    }
}
