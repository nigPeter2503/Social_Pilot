package com.socialpilot.app.data.remote.instagram;

import static org.junit.Assert.*;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.PublishedPostRepository;
import com.socialpilot.app.data.local.publishedpost.PublishedPostScope;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.*;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.*;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Room and grant races with a fixture HTTP response; no provider traffic. */
public class InstagramPostOwnershipAccessDeviceTest {
    private static final String MEDIA_ID = "18111630677338097";
    private static final String ACCOUNT_ID = "17841459976957663";
    private AppDatabase db;
    private ChannelRepository channels;
    private ChannelRepository.Snapshot connected;
    private PublishedPostRepository posts;
    private Context context;
    private String databaseName;
    private final AtomicInteger requests = new AtomicInteger();

    private static final class MemorySecrets implements SecretStore {
        final Map<SecretRef, SecretRead> values = new HashMap<>();
        @Override public SecretNamespace namespace() { return SecretNamespace.SOCIAL_TOKEN; }
        @Override public String write(SecretRef ref, String value) {
            String revision = UUID.randomUUID().toString();
            values.put(ref, SecretRead.success(value, revision));
            return revision;
        }
        @Override public SecretRead read(SecretRef ref) {
            SecretRead value = values.get(ref);
            return value == null ? SecretRead.missing() : value;
        }
        @Override public void delete(SecretRef ref) { values.remove(ref); }
    }

    @Before public void setup() {
        context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        databaseName = "sp045-owner-" + UUID.randomUUID() + ".db";
        db = AppDatabase.open(context, databaseName);
        channels = new ChannelRepository(db, new MemorySecrets());
        connected = channels.save(connection("session-one"));
        posts = PublishedPostRepository.forProduction(new CommentRoomStore(db).posts);
    }

    @After public void close() {
        if (db != null) db.close();
        if (context != null && databaseName != null) context.deleteDatabase(databaseName);
    }

    private static OAuthExchangeResponse connection(String session) {
        return new OAuthExchangeResponse(session, "INSTAGRAM", ACCOUNT_ID, "PROFESSIONAL", "MO_PHONG",
                "FAKE-token", null, "bearer", null, "999000000000002",
                Arrays.asList("instagram_basic", "instagram_manage_insights"), "v27.0");
    }

    private InstagramPostOwnershipAccess access(String returnedOwner, Runnable duringGet) {
        OkHttpClient http = new OkHttpClient.Builder().addInterceptor(chain -> {
            assertFalse("Owner GET must precede Room write", db.inTransaction());
            requests.incrementAndGet();
            assertEquals("GET", chain.request().method());
            assertEquals("/v27.0/" + MEDIA_ID, chain.request().url().encodedPath());
            assertEquals("id,owner{id}", chain.request().url().queryParameter("fields"));
            duringGet.run();
            String body = "{\"id\":\"" + MEDIA_ID + "\",\"owner\":{\"id\":\"" + returnedOwner + "\"}}";
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("MO_PHONG")
                    .body(ResponseBody.create(body, MediaType.get("application/json"))).build();
        }).build();
        return new InstagramPostOwnershipAccess(channels, http);
    }

    private void assertNoPostRows() {
        try (android.database.Cursor rows = db.getOpenHelper().getReadableDatabase()
                .query("SELECT COUNT(*) FROM published_posts")) {
            assertTrue(rows.moveToFirst());
            assertEquals(0, rows.getInt(0));
        }
    }

    @Test public void exactOwnerCreatesDurableRootWithoutMintingCapability() throws Exception {
        PublishedPostScope scope = PublishedPostScope.from(connected.info);
        var result = access(ACCOUNT_ID, () -> {}).importPost(posts, scope, MEDIA_ID);
        assertEquals(PublishedPostRepository.Status.COMMITTED, result.status);
        String localId = result.entries.get(0).post.id;
        assertEquals(1, requests.get());
        assertEquals(PublishedPostRepository.Status.FOUND, posts.lookupByExternalId(scope, MEDIA_ID).status);
        assertTrue(channels.find(scope.channelId).capabilities.isEmpty());
        db.close();
        db = AppDatabase.open(context, databaseName);
        posts = PublishedPostRepository.forProduction(new CommentRoomStore(db).posts);
        assertEquals(localId, posts.lookupByExternalId(scope, MEDIA_ID).post.id);
    }

    @Test public void wrongOwnerCannotCreateRoot() {
        PublishedPostScope scope = PublishedPostScope.from(connected.info);
        assertThrows(IOException.class, () -> access("8888888888", () -> {}).importPost(posts, scope, MEDIA_ID));
        assertNoPostRows();
        assertEquals(1, requests.get());
    }

    @Test public void rotatedGrantDuringGetCannotCreateRoot() {
        PublishedPostScope scope = PublishedPostScope.from(connected.info);
        assertThrows(IOException.class, () -> access(ACCOUNT_ID, () -> channels.save(connection("session-two")))
                .importPost(posts, scope, MEDIA_ID));
        assertNoPostRows();
        assertEquals(1, requests.get());
    }
}
