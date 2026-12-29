package com.socialpilot.app.core;

import android.content.Context;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.Data;
import androidx.work.testing.TestWorkerBuilder;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.ai.image.ImageStore;
import com.socialpilot.app.data.remote.instagram.InstagramGraphClient;
import com.socialpilot.app.data.remote.instagram.MetaPublishAdapter;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import com.socialpilot.app.domain.editor.ContentVersion;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.MultipartReader;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;
import okio.ByteString;
import okio.Okio;
import org.junit.Test;
import static org.junit.Assert.*;

public final class FacebookPhotoWorkerDeviceTest {
    private static final String CAPTION = "Ảnh đã duyệt 📸\nDòng 2 & dấu +";
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final AppContainer app = ((SocialPilotApplication) context.getApplicationContext()).container();

    @Test public void jpegMultipartMatchesApproval() throws Exception {
        exercise("approved.jpg", "image/jpeg", "af29d1b6271ce443646b47ca9bb00894c3c19dc992def9d8fe65d325d2e2aa6a");
    }

    @Test public void pngMultipartMatchesApproval() throws Exception {
        exercise("approved.png", "image/png", "f0bf94e598b8941b9461ed8438aae8709932cde903f6c5573ee660cf1a23a15f");
    }

    @Test public void unrecognizedBytesRejectedBeforeAnyGraphCall() throws Exception {
        exercise(null, null, null);
    }

    private void exercise(String asset, String expectedMime, String expectedHash) throws Exception {
        ByteString input = ByteString.encodeUtf8("invalid image");
        if (asset != null) {
            try (okio.BufferedSource source = Okio.buffer(Okio.source(InstrumentationRegistry
                    .getInstrumentation().getContext().getAssets().open("sp025/" + asset)))) {
                input = source.readByteString();
            }
            assertEquals(expectedHash, input.sha256().hex());
        }
        String page = Long.toString(System.nanoTime());
        String post = page + "_123456";
        ChannelRepository.Snapshot channel = app.channels.save(new OAuthExchangeResponse(
                UUID.randomUUID().toString(), "FACEBOOK", page, "PAGE", "QA Page", "fixture-only",
                null, "bearer", null, null, Arrays.asList("pages_manage_posts", "pages_read_engagement",
                "pages_show_list"), "v27.0"));
        String brief = UUID.randomUUID().toString();
        assertTrue(app.channels.recordCapability(channel.scope,new com.socialpilot.app.domain.contract.social.ChannelCapability(
                com.socialpilot.app.domain.contract.social.SocialOperation.READ_COMMENTS,
                com.socialpilot.app.domain.contract.social.CapabilityAvailability.AVAILABLE,null,"2026-12-28T00:00:00Z")));
        String version = UUID.randomUUID().toString();
        ImageStore.Stored image = app.imageStore.save(input.toByteArray());
        SupportSQLiteDatabase db = app.database.getOpenHelper().getWritableDatabase();
        try (MockWebServer server = new MockWebServer()) {
            db.execSQL("INSERT INTO briefs (briefId,topic,goal,audience,tone,contentLanguage,createdAt,updatedAt)"
                    + " VALUES (?,'QA','QA','QA','QA','vi',1,1)", new Object[]{brief});
            db.execSQL("INSERT INTO brief_targets (briefId,channelId,platform) VALUES (?,?,'FACEBOOK')",
                    new Object[]{brief, channel.info.channelId});
            app.database.editor().saveVersion(new ContentVersion(version, brief, channel.info.channelId,
                    null, CAPTION, image.ref, 2), null, 1);
            app.database.editor().approve(brief, channel.info.channelId, version, 3);
            String job = app.database.publishJobs().admit(new PublishRequest(UUID.randomUUID().toString(),
                    channel.info.channelId, channel.scope.connectionRevision, version), 4).jobId;
            assertNotNull(job);
            HeldCertificate cert = new HeldCertificate.Builder().addSubjectAlternativeName("localhost").build();
            HandshakeCertificates tls = new HandshakeCertificates.Builder()
                    .heldCertificate(cert).addTrustedCertificate(cert.certificate()).build();
            server.useHttps(tls.sslSocketFactory(), false);
            HttpUrl local = server.url("/").newBuilder().host("localhost").build();
            OkHttpClient client = new OkHttpClient.Builder()
                    .sslSocketFactory(tls.sslSocketFactory(), tls.trustManager())
                    .addInterceptor(chain -> chain.proceed(chain.request().newBuilder()
                            .url(chain.request().url().newBuilder().host(local.host()).port(local.port()).build())
                            .build())).build();
            server.enqueue(json("{\"id\":\"" + page + "\"}"));
            server.enqueue(json("{\"post_id\":\"" + post + "\"}"));
            server.enqueue(json("{\"id\":\"" + post + "\",\"permalink_url\":\"https://www.facebook.com/" + post + "\"}"));
            server.enqueue(json("{\"id\":\"" + post + "\",\"from\":{\"id\":\"" + page + "\"}}"));
            PublishJobWorker worker = TestWorkerBuilder.from(context, PublishJobWorker.class, Runnable::run)
                    .setInputData(new Data.Builder().putString("jobId", job).build()).build();
            worker.runJob(app, new MetaPublishAdapter(new InstagramGraphClient(client)));
            if (expectedMime == null) {
                assertEquals("INVALID_CONTENT", app.database.publishJobs().job(job).errorCode);
                assertEquals(0, server.getRequestCount());
                return;
            }
            assertEquals("SUCCESS", app.database.publishJobs().job(job).state);
            assertEquals(1,new com.socialpilot.app.data.local.commentsync.CommentRoomStore(app.database).inboxQueries().stream()
                    .filter(q->q.channelId.equals(channel.scope.channelId)&&q.postId.equals(post)).count());
            assertEquals(4, server.getRequestCount());
            assertEquals("GET", server.takeRequest(2, TimeUnit.SECONDS).getMethod());
            RecordedRequest upload = server.takeRequest(2, TimeUnit.SECONDS);
            assertEquals("POST", upload.getMethod());
            assertEquals("/v27.0/" + page + "/photos", upload.getPath());
            String boundary = MediaType.get(upload.getHeader("Content-Type")).parameter("boundary");
            try (MultipartReader parts = new MultipartReader(upload.getBody(), boundary)) {
                assertEquals(CAPTION, part(parts, "caption").body().readUtf8());
                assertEquals("true", part(parts, "published").body().readUtf8());
                MultipartReader.Part photo = part(parts, "source");
                assertEquals(expectedMime, photo.headers().get("Content-Type"));
                ByteString received = photo.body().readByteString();
                assertEquals(image.sha256, received.sha256().hex());
                assertEquals(expectedHash, received.sha256().hex());
                assertEquals(input, received);
                assertNull(parts.nextPart());
            }
        } finally {
            db.execSQL("DELETE FROM briefs WHERE briefId=?", new Object[]{brief});
            app.channels.disconnect(channel.scope);
            app.imageStore.delete(image.ref);
        }
    }

    private static MultipartReader.Part part(MultipartReader parts, String name) throws Exception {
        MultipartReader.Part part = parts.nextPart();
        assertNotNull(part);
        assertTrue(part.headers().get("Content-Disposition").contains("name=\"" + name + "\""));
        return part;
    }

    private static MockResponse json(String json) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(json);
    }
}
