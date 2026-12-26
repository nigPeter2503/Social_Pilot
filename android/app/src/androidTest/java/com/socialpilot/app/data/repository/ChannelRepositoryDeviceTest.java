package com.socialpilot.app.data.repository;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import androidx.core.util.Supplier;
import com.google.gson.Gson;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.image.BitmapTemplateRenderer;
import com.socialpilot.app.data.ai.image.ImageService;
import com.socialpilot.app.data.ai.image.ImageStore;
import com.socialpilot.app.data.ai.pipeline.ChannelPipeline;
import com.socialpilot.app.data.ai.pipeline.CheckpointStore;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.ImageSpec;
import com.socialpilot.app.domain.agent.PipelineInput;
import com.socialpilot.app.domain.agent.PipelineSnapshot;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.data.local.EditorDao;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.ChannelSecretCleanup;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.local.DraftEntity;
import com.socialpilot.app.data.local.PublishJobDao;
import com.socialpilot.app.data.repository.ChannelRepository.ExpiredGrantException;
import com.socialpilot.app.data.repository.ChannelRepository.DisconnectResult;
import com.socialpilot.app.data.remote.instagram.ControlledInstagramGraph;
import com.socialpilot.app.data.security.EncryptedOAuthStore;
import com.socialpilot.app.data.security.EncryptedSecretStore;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import com.socialpilot.app.domain.contract.secret.SecretRead;
import com.socialpilot.app.domain.contract.secret.SecretRef;
import com.socialpilot.app.domain.contract.secret.SecretStore;
import com.socialpilot.app.domain.contract.secret.SecretStoreException;
import com.socialpilot.app.domain.contract.social.CapabilityAvailability;
import com.socialpilot.app.domain.contract.social.ChannelCapability;
import com.socialpilot.app.domain.contract.social.ConnectionStatus;
import com.socialpilot.app.domain.contract.social.Platform;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import com.socialpilot.app.domain.contract.social.PublishResult;
import com.socialpilot.app.domain.contract.social.SocialOperation;
import com.socialpilot.app.domain.editor.ContentVersion;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class ChannelRepositoryDeviceTest {
    private Context context;
    private String databaseName;
    private AppDatabase database;
    private SecretStore secrets;

    @Before public void setUp() {
        databaseName = "sp022-" + UUID.randomUUID() + ".db";
        context = new ContextWrapper(InstrumentationRegistry.getInstrumentation().getTargetContext()) {
            @Override public Context getApplicationContext() { return this; }
            @Override public SharedPreferences getSharedPreferences(String name, int mode) {
                return super.getSharedPreferences(databaseName + name, mode);
            }
        };
        secrets = new EncryptedSecretStore(context, SecretNamespace.SOCIAL_TOKEN);
    }

    @After public void tearDown() {
        if (database != null) database.close();
        context.deleteDatabase(databaseName);
        context.getSharedPreferences("oauth_secure_v1", Context.MODE_PRIVATE).edit().clear().commit();
        context.getSharedPreferences("secrets_social_v1", Context.MODE_PRIVATE).edit().clear().commit();
        context.getSharedPreferences("instagram_feed_spike", Context.MODE_PRIVATE).edit().clear().commit();
    }

    @Test public void directoryReadsReopenedChannelsAndOnlyCurrentCapabilityEvidence() throws Exception {
        ChannelRepository channels = open();
        ChannelRepository.Snapshot page = channels.save(page("fb-a", "facebook-fixture"));
        ChannelRepository.Snapshot instagram = channels.save(instagram("ig-a", "instagram-fixture"));
        String verified = "2026-11-25T08:00:00Z";
        ChannelCapability comments = new ChannelCapability(SocialOperation.READ_COMMENTS,
                CapabilityAvailability.AVAILABLE, null, verified);
        assertTrue(channels.recordCapability(page.scope, comments));
        assertTrue(channels.recordCapability(instagram.scope, comments));
        ChannelRepository.Snapshot renewed = channels.save(instagram("ig-b", "renewed-fixture"));
        assertFalse(channels.recordCapability(instagram.scope, comments));
        ChannelCapability followers = new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT,
                CapabilityAvailability.PERMISSION_REQUIRED, "MISSING_FOLLOWER_PERMISSION", verified);
        assertTrue(channels.recordCapability(renewed.scope, followers));
        assertTrue(channels.requireReconnect(renewed.scope));
        database.close();

        ChannelRepository reopened = open();
        ChannelDirectoryRepository directory = new ChannelDirectoryRepository(
                context, reopened, new EncryptedOAuthStore(context, reopened), Runnable::run);
        AtomicReference<List<ChannelDirectory.Channel>> rows = new AtomicReference<>();
        CountDownLatch finished = new CountDownLatch(1);
        directory.load(new ChannelDirectoryRepository.Callback() {
            @Override public void onLoaded(List<ChannelDirectory.Channel> loaded, boolean online) {
                rows.set(loaded);
                finished.countDown();
            }

            @Override public void onFailure() {
                finished.countDown();
            }
        });

        assertTrue(finished.await(5, TimeUnit.SECONDS));
        assertNotNull(rows.get());
        assertEquals(2, rows.get().size());
        ChannelDirectory.Channel pageRow = rows.get().get(0);
        ChannelDirectory.Channel instagramRow = rows.get().get(1);
        assertEquals(page.info.externalAccountId, pageRow.externalAccountId);
        assertEquals(ConnectionStatus.CONNECTED, pageRow.status);
        assertEquals(verified, pageRow.capability(SocialOperation.READ_COMMENTS).verifiedAt);
        assertEquals(CapabilityAvailability.UNVERIFIED,
                pageRow.capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        assertEquals(renewed.info.externalAccountId, instagramRow.externalAccountId);
        assertEquals(renewed.scope.connectionRevision, instagramRow.connectionRevision);
        assertEquals(ConnectionStatus.REAUTH_REQUIRED, instagramRow.status);
        assertEquals(CapabilityAvailability.PERMISSION_REQUIRED,
                instagramRow.capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        assertEquals(verified, instagramRow.capability(SocialOperation.READ_FOLLOWER_COUNT).verifiedAt);
        assertEquals(CapabilityAvailability.UNVERIFIED,
                instagramRow.capability(SocialOperation.READ_COMMENTS).availability);
    }

    @Test public void migrationPreservesDraftsAndImportsBothLegacyConnectionsOnce() {
        try (SQLiteDatabase v1 = context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null)) {
            v1.execSQL("CREATE TABLE drafts (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,"
                    + " topic TEXT, createdAt INTEGER NOT NULL)");
            v1.execSQL("INSERT INTO drafts (id, topic, createdAt) VALUES (7, 'Keep', 100), (11, NULL, 200)");
            v1.setVersion(1);
        }
        EncryptedOAuthStore legacy = new EncryptedOAuthStore(context);
        legacy.saveConnected(page("fb-old", "facebook-fake"));
        legacy.saveConnected(instagram("ig-old", "instagram-fake"));
        legacy.savePending("pending-session", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "INSTAGRAM");
        ChannelRepository channels = open();
        EncryptedOAuthStore store = new EncryptedOAuthStore(context, channels);
        database.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER reject_facebook BEFORE INSERT ON channels"
                        + " WHEN NEW.platform = 'FACEBOOK' BEGIN SELECT RAISE(ABORT, 'fixture'); END");
        assertEquals(Collections.singleton(Platform.FACEBOOK), store.restoreChannels());
        assertEquals("facebook-fake", legacy.accessToken());
        assertNull(store.accessToken());
        assertEquals("instagram-fake", store.instagramConnection().accessToken);
        assertEquals(1, channels.selected(Platform.INSTAGRAM).scope.connectionRevision);

        try (android.database.Cursor rows = database.getOpenHelper().getReadableDatabase()
                .query("SELECT id, topic, createdAt FROM drafts ORDER BY id")) {
            assertTrue(rows.moveToFirst());
            assertEquals(7, rows.getLong(0));
            assertEquals("Keep", rows.getString(1));
            assertEquals(100, rows.getLong(2));
            assertTrue(rows.moveToNext());
            assertEquals(11, rows.getLong(0));
            assertTrue(rows.isNull(1));
            assertEquals(200, rows.getLong(2));
        }
        assertEquals("pending-session", store.getPending().sessionId);
        assertNull(legacy.instagramConnection());
        String channelId = channels.selected(Platform.INSTAGRAM).info.channelId;
        assertEquals(1, channels.list().size());
        assertTrue(database.channels().pendingCleanup().isEmpty());
        database.getOpenHelper().getWritableDatabase().execSQL("DROP TRIGGER reject_facebook");

        database.close();
        ChannelRepository reopened = open();
        EncryptedOAuthStore restored = new EncryptedOAuthStore(context, reopened);
        assertTrue(restored.restoreChannels().isEmpty());
        assertEquals("facebook-fake", restored.accessToken());
        assertEquals("instagram-fake", restored.instagramConnection().accessToken);
        assertNull(legacy.accessToken());
        assertEquals(1, reopened.selected(Platform.FACEBOOK).scope.connectionRevision);
        assertEquals(channelId, reopened.selected(Platform.INSTAGRAM).info.channelId);
        assertEquals(1, reopened.find(channelId).scope.connectionRevision);
        assertTrue(restored.restoreChannels().isEmpty());
        assertEquals(2, reopened.list().size());
        assertEquals(1, reopened.selected(Platform.FACEBOOK).scope.connectionRevision);
        assertEquals(1, reopened.selected(Platform.INSTAGRAM).scope.connectionRevision);
    }

    @Test public void expiredAndRevokedInstagramKeepDisplayIdentityAfterRestart() {
        ChannelRepository channels = open();
        EncryptedOAuthStore store = new EncryptedOAuthStore(context, channels);
        assertNull(store.selectedInstagramMetadata());
        ChannelRepository.Snapshot page = channels.save(page("fb-a", "facebook-fake"));
        OAuthExchangeResponse profile = instagram("ig-old", "expired-fake");
        ChannelRepository.Snapshot expired = channels.importLegacy(new OAuthExchangeResponse(profile.sessionId,
                profile.provider, profile.externalAccountId, profile.accountType, profile.displayName,
                profile.accessToken, null, "bearer", "2020-01-01T00:00:00Z",
                profile.linkedPageId, profile.grantedScopes, profile.graphApiVersion));
        database.close();

        ChannelRepository reopened = open();
        EncryptedOAuthStore restored = new EncryptedOAuthStore(context, reopened);
        assertTrue(restored.restoreChannels().isEmpty());
        assertEquals(profile.externalAccountId, restored.selectedInstagramMetadata().externalAccountId);
        assertTrue(expired.scope.matches(restored.selectedInstagramMetadata().scope));
        assertFalse(restored.selectedInstagramMetadata().connected);
        assertNull(restored.instagramSession().sessionId);
        assertNull(restored.instagramConnection());

        ChannelRepository.Snapshot next = reopened.save(instagram("ig-new", "new-fake"));
        assertEquals(expired.scope.channelId, next.scope.channelId);
        assertEquals(2, next.scope.connectionRevision);
        assertTrue(restored.selectedInstagramMetadata().connected);
        restored.invalidateInstagram(next.sessionId);
        database.close();

        ChannelRepository afterRevocation = open();
        EncryptedOAuthStore revoked = new EncryptedOAuthStore(context, afterRevocation);
        assertTrue(revoked.restoreChannels().isEmpty());
        assertTrue(next.scope.matches(revoked.selectedInstagramMetadata().scope));
        assertFalse(revoked.selectedInstagramMetadata().connected);
        assertNull(revoked.instagramConnection());
        assertEquals("facebook-fake", afterRevocation.credential(page.scope).accessToken);
    }

    @Test public void instagramImportFailureKeepsFacebookUsable() {
        EncryptedOAuthStore legacy = new EncryptedOAuthStore(context);
        legacy.saveConnected(page("fb-old", "facebook-fake"));
        legacy.saveConnected(instagram("ig-old", "instagram-fake"));
        ChannelRepository channels = open();
        database.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER reject_instagram BEFORE INSERT ON channels"
                        + " WHEN NEW.platform = 'INSTAGRAM' BEGIN SELECT RAISE(ABORT, 'fixture'); END");
        EncryptedOAuthStore store = new EncryptedOAuthStore(context, channels);
        assertEquals(Collections.singleton(Platform.INSTAGRAM), store.restoreChannels());
        assertEquals("facebook-fake", store.accessToken());
        assertEquals("instagram-fake", legacy.instagramConnection().accessToken);
        assertTrue(database.channels().pendingCleanup().isEmpty());
    }

    @Test public void deniedPageIdentityCheckDoesNotRevokeConnectionOrChangeCapabilities() {
        open();
        AtomicInteger checks = new AtomicInteger();
        ChannelRepository channels = new ChannelRepository(database, secrets,
                ControlledInstagramGraph.withResponse(chain -> {
                    boolean first = checks.getAndIncrement() == 0;
                    return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                            .code(first ? 400 : 403).message("Fixture")
                            .body(ResponseBody.create(first ? "{\"error\":{\"code\":200}}"
                                    : "{\"error\":{\"code\":10}}", null)).build();
                }));
        ChannelRepository.Snapshot page = channels.save(page("fb-a", "facebook-fake"));
        ChannelCapability verified = new ChannelCapability(SocialOperation.READ_COMMENTS,
                CapabilityAvailability.AVAILABLE, "VERIFIED", "2026-11-25T08:00:00Z");
        assertTrue(channels.recordCapability(page.scope, verified));
        assertEquals(ChannelRepository.PageCheck.PERMISSION_REQUIRED, channels.checkFacebookPage(page.scope));
        assertEquals(ChannelRepository.PageCheck.PERMISSION_REQUIRED, channels.checkFacebookPage(page.scope));
        assertEquals("facebook-fake", channels.credential(page.scope).accessToken);
        assertEquals(CapabilityAvailability.AVAILABLE,
                channels.find(page.scope.channelId).capability(SocialOperation.READ_COMMENTS).availability);
    }

    @Test public void reconnectReusesIdentityAndRejectsOldScopeWhileCleaningSecrets() throws Exception {
        ChannelRepository channels = open();
        ChannelRepository.Snapshot page = channels.save(page("fb-a", "facebook-fake"));
        ChannelRepository.Snapshot prior = channels.save(instagram("ig-a", "instagram-old"));
        ChannelCapability permission = new ChannelCapability(SocialOperation.READ_COMMENTS,
                CapabilityAvailability.PERMISSION_REQUIRED, "MISSING_SCOPE", "2026-11-25T08:00:00Z");
        assertTrue(channels.recordCapability(prior.scope, permission));
        assertEquals(CapabilityAvailability.PERMISSION_REQUIRED,
                channels.find(prior.info.channelId).capability(SocialOperation.READ_COMMENTS).availability);
        ChannelRepository.Snapshot next = channels.save(instagram("ig-b", "instagram-new"));
        assertEquals(prior.info.channelId, next.info.channelId);
        assertEquals(2, next.scope.connectionRevision);
        assertNull(channels.credential(prior.scope));
        assertFalse(channels.recordCapability(prior.scope, permission));
        assertFalse(channels.requireReconnect(prior.scope));
        assertEquals(CapabilityAvailability.UNVERIFIED,
                channels.find(next.info.channelId).capability(SocialOperation.READ_COMMENTS).availability);
        assertEquals("facebook-fake", channels.credential(page.scope).accessToken);
        assertEquals(SecretRead.Status.MISSING, secrets.read(SecretRef.parse(prior.info.tokenReference)).status);
        assertEquals("instagram-new", channels.credential(next.scope).accessToken);

        SecretRef leftover = new SecretRef(SecretNamespace.SOCIAL_TOKEN, "interrupted-save");
        database.channels().queueCleanup(new ChannelSecretCleanup(leftover.opaque()));
        secrets.write(leftover, "fixture");
        channels.restore();
        assertEquals(SecretRead.Status.MISSING, secrets.read(leftover).status);
        assertTrue(database.channels().pendingCleanup().isEmpty());
        secrets.delete(SecretRef.parse(next.info.tokenReference));
        assertNull(channels.credential(next.scope));
        assertEquals(ConnectionStatus.REAUTH_REQUIRED, channels.find(next.info.channelId).info.connectionStatus);
        assertEquals(SecretRead.Status.MISSING, channels.find(next.info.channelId).credentialStatus);
    }

    @Test public void expiredPageReconnectPreservesTheWorkingCredentialAfterRestart() {
        ChannelRepository channels = open();
        ChannelRepository.Snapshot previous = channels.save(page("page-working", "old-fake"));
        OAuthExchangeResponse exchange = new Gson().fromJson("""
                {"sessionId":"page-expired","provider":"FACEBOOK","externalAccountId":"1234567890",
                "accountType":"PAGE","displayName":"Test Page","accessToken":"fake-page-token",
                "tokenType":"bearer","expiresAt":"2020-01-01T00:00:00Z",
                "tokenExpiresAt":"2030-01-01T00:00:00Z","dataAccessExpiresAt":"2020-01-01T00:00:00Z"}
                """, OAuthExchangeResponse.class);
        exchange.validate();
        assertThrows(ExpiredGrantException.class, () -> channels.save(exchange));
        assertSame(previous, channels.selected(Platform.FACEBOOK));
        assertEquals("old-fake", channels.credential(previous.scope).accessToken);
        assertTrue(database.channels().pendingCleanup().isEmpty());
        database.close();

        ChannelRepository reopened = open();
        reopened.restore();
        ChannelRepository.Snapshot restored = reopened.selected(Platform.FACEBOOK);
        assertTrue(previous.scope.matches(restored.scope));
        assertEquals("page-working", restored.sessionId);
        assertEquals(ConnectionStatus.CONNECTED, restored.info.connectionStatus);
        assertEquals("old-fake", reopened.credential(previous.scope).accessToken);
    }

    @Test public void unexpiredPageReconnectPromotesTheNewRevision() {
        ChannelRepository channels = open();
        ChannelRepository.Snapshot previous = channels.save(page("page-working", "old-fake"));
        OAuthExchangeResponse exchange = new OAuthExchangeResponse(
                "page-replacement", "FACEBOOK", "1234567890", "PAGE", "Test Page",
                "new-fake", null, "bearer", "2099-01-01T00:00:00Z", null, null, null,
                "2099-02-01T00:00:00Z", "2099-01-01T00:00:00Z");
        ChannelRepository.Snapshot next = channels.save(exchange);

        assertEquals(previous.scope.channelId, next.scope.channelId);
        assertEquals(2, next.scope.connectionRevision);
        assertTrue(next.connected());
        assertEquals("2099-01-01T00:00:00Z", next.expiresAt);
        assertNull(channels.credential(previous.scope));
        assertEquals(SecretRead.Status.MISSING, secrets.read(SecretRef.parse(previous.info.tokenReference)).status);
        assertEquals("new-fake", channels.credential(next.scope).accessToken);

        database.close();
        ChannelRepository reopened = open();
        reopened.restore();
        assertTrue(next.scope.matches(reopened.selected(Platform.FACEBOOK).scope));
        assertEquals("new-fake", reopened.credential(next.scope).accessToken);
    }

    @Test public void failedSecretWriteLeavesOldChannelAndCredentialUsable() {
        ChannelRepository channels = open();
        ChannelRepository.Snapshot previous = channels.save(page("fb-a", "old-fake"));
        SecretStore failing = new SecretStore() {
            @Override public SecretNamespace namespace() { return secrets.namespace(); }
            @Override public String write(SecretRef ref, String value) throws SecretStoreException {
                throw new SecretStoreException(SecretStoreException.Reason.WRITE_FAILED);
            }
            @Override public SecretRead read(SecretRef ref) { return secrets.read(ref); }
            @Override public void delete(SecretRef ref) throws SecretStoreException { secrets.delete(ref); }
        };
        ChannelRepository replacing = new ChannelRepository(database, failing);
        assertThrows(IllegalStateException.class, () -> replacing.save(page("fb-b", "new-fake")));
        assertEquals("old-fake", channels.credential(previous.scope).accessToken);
        assertEquals(1, channels.find(previous.info.channelId).scope.connectionRevision);
        assertTrue(database.channels().pendingCleanup().isEmpty());
    }

    @Test public void failedRoomPromotionRollsBackSelectionAndCleansNewReference() {
        ChannelRepository channels = open();
        ChannelRepository.Snapshot previous = channels.save(page("fb-a", "old-fake"));
        database.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER reject_channel_update BEFORE UPDATE ON channels"
                        + " WHEN NEW.connectionRevision > 1 BEGIN SELECT RAISE(ABORT, 'fixture'); END");
        assertThrows(RuntimeException.class, () -> channels.save(page("fb-b", "new-fake")));
        assertEquals(previous.scope.channelId, database.channels().selected("FACEBOOK").channelId);
        assertEquals("old-fake", channels.credential(previous.scope).accessToken);
        assertTrue(database.channels().pendingCleanup().isEmpty());
    }

    @Test public void cleanupJournalFailureDoesNotUndoCommittedSelection() {
        ChannelRepository channels = open();
        ChannelRepository.Snapshot old = channels.save(page("fb-a", "old-fake"));
        String ref = old.info.tokenReference;
        database.getOpenHelper().getWritableDatabase().execSQL(
                "CREATE TRIGGER reject_cleanup BEFORE DELETE ON channel_secret_cleanup"
                        + " WHEN OLD.credentialRef = '" + ref + "' BEGIN SELECT RAISE(ABORT, 'fixture'); END");

        ChannelRepository.Snapshot next = channels.save(page("fb-b", "new-fake"));

        assertEquals(2, next.scope.connectionRevision);
        assertTrue(next.scope.matches(channels.selected(Platform.FACEBOOK).scope));
        assertEquals(2, database.channels().selected("FACEBOOK").connectionRevision);
        assertEquals("new-fake", channels.credential(next.scope).accessToken);
        assertEquals(SecretRead.Status.MISSING, secrets.read(SecretRef.parse(ref)).status);
        assertEquals(Collections.singletonList(ref), database.channels().pendingCleanup());
        database.close();

        ChannelRepository reopened = open();
        reopened.restore();
        assertTrue(next.scope.matches(reopened.selected(Platform.FACEBOOK).scope));
        database.getOpenHelper().getWritableDatabase().execSQL("DROP TRIGGER reject_cleanup");
        reopened.restore();
        reopened.restore();
        assertTrue(database.channels().pendingCleanup().isEmpty());
        assertEquals("new-fake", reopened.credential(next.scope).accessToken);
    }

    @Test public void mainReadsCommittedSnapshotWhileCredentialCleanupWaits() throws Exception {
        open();
        CountDownLatch deleting = new CountDownLatch(1);
        CountDownLatch resume = new CountDownLatch(1);
        SecretStore blockedCleanup = new SecretStore() {
            @Override public SecretNamespace namespace() { return secrets.namespace(); }
            @Override public String write(SecretRef ref, String value) throws SecretStoreException {
                return secrets.write(ref, value);
            }
            @Override public SecretRead read(SecretRef ref) { return secrets.read(ref); }
            @Override public void delete(SecretRef ref) throws SecretStoreException {
                deleting.countDown();
                try {
                    assertTrue("Test did not release cleanup", resume.await(10, TimeUnit.SECONDS));
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(failure);
                }
                secrets.delete(ref);
            }
        };
        ChannelRepository channels = new ChannelRepository(database, blockedCleanup);
        EncryptedOAuthStore oauth = new EncryptedOAuthStore(context, channels);
        oauth.saveConnected(instagram("ig-reused-session", "old-fake"));
        EncryptedOAuthStore.InstagramSession old = oauth.instagramSession();
        FutureTask<Void> reconnect = new FutureTask<>(() -> {
            oauth.saveConnected(instagram("ig-reused-session", "new-fake"));
            return null;
        });
        new Thread(reconnect, "fixture-reconnect").start();
        try {
            assertTrue(deleting.await(5, TimeUnit.SECONDS));
            FutureTask<Long> readOnMain = new FutureTask<>(() -> {
                assertFalse(oauth.isCurrentInstagramSession(old));
                return oauth.selectedInstagramMetadata().scope.connectionRevision;
            });
            new Handler(Looper.getMainLooper()).post(readOnMain);
            assertEquals(Long.valueOf(2), readOnMain.get(5, TimeUnit.SECONDS));
        } finally {
            resume.countDown();
            reconnect.get(10, TimeUnit.SECONDS);
        }
    }

    @Test public void disconnectDeletesOnlyUnsentPublishJobsAndTheirRequestKeys() {
        ChannelRepository channels = open();
        ChannelRepository.Snapshot page = channels.save(page("fb-a", "facebook-fixture"));
        ChannelRepository.Snapshot profile = channels.save(instagram("ig-a", "instagram-fixture"));
        long now = System.currentTimeMillis();
        PublishRequest unsent = approvedPhotoRequest(page, now);
        PublishRequest rejected = approvedPhotoRequest(page, now);
        PublishRequest sending = approvedPhotoRequest(page, now);
        PublishRequest other = approvedPhotoRequest(profile, now);
        PublishJobDao jobs = database.publishJobs();
        String queuedId = jobs.admit(unsent, now).jobId;
        String rejectedId = jobs.admit(rejected, now).jobId;
        String sendingId = jobs.admit(sending, now).jobId;
        String otherId = jobs.admit(other, now).jobId;
        assertNotNull(queuedId);
        assertNotNull(otherId);
        jobs.rejectBeforeSend(rejectedId, "NETWORK_ERROR");
        PublishRequest dispatch = jobs.claimForDispatch(sendingId, null, now);
        assertNotNull(dispatch);

        assertEquals(DisconnectResult.DISCONNECTED, channels.disconnect(page.scope));
        assertNull(jobs.claimForDispatch(queuedId, null, now));
        assertFalse(jobs.recordResult(sendingId, PublishResult.publishedUrlPending(dispatch, "fixture-post")));
        database.close();

        ChannelRepository reopened = open();
        jobs = database.publishJobs();
        assertNull(jobs.job(queuedId));
        assertNull(jobs.job(rejectedId));
        assertEquals("DISPATCHING", jobs.job(sendingId).state);
        assertEquals("QUEUED", jobs.job(otherId).state);
        assertNotNull(database.briefs().snapshot("brief-" + unsent.approvedVersionId));

        ChannelRepository.Snapshot connected = reopened.save(page("fb-new", "facebook-renewed"));
        PublishRequest replacement = new PublishRequest(unsent.requestId, connected.scope.channelId,
                connected.scope.connectionRevision, unsent.approvedVersionId);
        PublishJobDao.Admission newJob = jobs.admit(replacement, System.currentTimeMillis());
        assertEquals(PublishJobDao.Decision.CREATED, newJob.decision);
        assertNotEquals(queuedId, newJob.jobId);
    }

    private PublishRequest approvedPhotoRequest(ChannelRepository.Snapshot channel, long now) {
        String versionId = UUID.randomUUID().toString();
        String briefId = "brief-" + versionId;
        String channelId = channel.scope.channelId;
        database.briefs().insert(new BriefEntity(briefId, null, "Topic", "Goal", "Audience",
                        "Tone", "vi", now, now), Collections.emptyList(),
                Collections.singletonList(new BriefTargetEntity(briefId, channelId, channel.scope.platform)));
        database.editor().saveVersion(new ContentVersion(versionId, briefId, channelId, null,
                "Approved fixture caption", null, now), null, now);
        database.editor().approve(briefId, channelId, versionId, now);
        return new PublishRequest(UUID.randomUUID().toString(), channelId, channel.scope.connectionRevision, versionId);
    }

    @Test public void disconnectFencesOldOAuthAndKeepsOtherChannelAndDraftAcrossReopen() {
        ChannelRepository channels = open();
        EncryptedOAuthStore store = new EncryptedOAuthStore(context, channels);
        ChannelRepository.Snapshot page = channels.save(page("fb-a", "facebook-fake"));
        ChannelRepository.Snapshot profile = channels.save(instagram("ig-a", "instagram-old"));
        long draftId = database.drafts().insert(new DraftEntity("Shared draft", 42));
        String verifier = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        store.savePending("ig-late", verifier, "INSTAGRAM");
        EncryptedOAuthStore.Pending inFlight = store.takePending("ig-late");
        store.savePending("fb-pending", verifier, "FACEBOOK");

        assertEquals(DisconnectResult.DISCONNECTED, store.disconnect(profile.scope));
        assertEquals(DisconnectResult.STALE, store.disconnect(profile.scope));
        assertThrows(IllegalStateException.class, () -> store.saveConnected(inFlight, instagram("ig-late", "old")));
        assertEquals("fb-pending", store.getPending().sessionId);
        assertNull(channels.credential(profile.scope));
        assertFalse(channels.requireReconnect(profile.scope));
        assertEquals(SecretRead.Status.MISSING, secrets.read(SecretRef.parse(profile.info.tokenReference)).status);
        database.close();

        ChannelRepository reopened = open();
        EncryptedOAuthStore restored = new EncryptedOAuthStore(context, reopened);
        assertTrue(restored.restoreChannels().isEmpty());
        assertNull(restored.selectedInstagramMetadata());
        assertEquals("facebook-fake", reopened.credential(page.scope).accessToken);
        try (android.database.Cursor drafts = database.getOpenHelper().getReadableDatabase()
                .query("SELECT id, topic FROM drafts")) {
            assertTrue(drafts.moveToFirst());
            assertEquals(draftId, drafts.getLong(0));
            assertEquals("Shared draft", drafts.getString(1));
            assertFalse(drafts.moveToNext());
        }
        ChannelRepository.Snapshot reconnected = reopened.save(instagram("ig-new", "instagram-new"));
        assertEquals(profile.scope.channelId, reconnected.scope.channelId);
        assertEquals(profile.scope.connectionRevision + 1, reconnected.scope.connectionRevision);
        assertEquals(DisconnectResult.STALE, reopened.disconnect(profile.scope));
        assertEquals("instagram-new", reopened.credential(reconnected.scope).accessToken);
    }

    @Test public void cleanupCanResumeAndKeepsOnlyMinimalInstagramEvidence() {
        open();
        AtomicInteger cleanups = new AtomicInteger();
        ChannelRepository channels = new ChannelRepository(database, secrets, (scope, account, retiredAt) -> {
            if (cleanups.getAndIncrement() < 2) throw new IllegalStateException("fixture");
            InstagramPublishRepository.retireAttempt(context, scope, account, retiredAt);
        });
        ChannelRepository.Snapshot profile = channels.save(instagram("ig-a", "instagram-old"));
        SharedPreferences attempts = context.getSharedPreferences("instagram_feed_spike", Context.MODE_PRIVATE);
        attempts.edit().putString(profile.info.externalAccountId,
                "{\"versionId\":\"v1\",\"containerId\":\"private-container\",\"mediaId\":\"post-1\","
                        + "\"permalink\":\"https://example.test/private-link\"}").commit();

        assertEquals(DisconnectResult.CLEANUP_PENDING, channels.disconnect(profile.scope));
        assertNull(channels.credential(profile.scope));
        assertThrows(IllegalStateException.class, () -> channels.save(instagram("ig-too-early", "ig-new")));
        assertNull(channels.selected(Platform.INSTAGRAM));
        channels.restore();
        assertEquals(3, cleanups.get());
        assertNull(attempts.getString(profile.info.externalAccountId, null));
        String evidence = attempts.getString("retained:" + profile.scope.channelId + ":v1", null);
        assertNotNull(evidence);
        assertTrue(evidence.contains("post-1"));
        assertFalse(evidence.contains("private-container"));
        assertFalse(evidence.contains("private-link"));
        assertTrue(attempts.contains("needs-check:" + profile.scope.channelId));
        channels.restore();
        assertEquals(3, cleanups.get());
        ChannelRepository.Snapshot reconnected = channels.save(instagram("ig-new", "instagram-new"));
        assertEquals(profile.scope.connectionRevision + 1, reconnected.scope.connectionRevision);
        assertEquals("instagram-new", channels.credential(reconnected.scope).accessToken);
    }

    @Test public void latePublishResponseCannotUpdateAttemptWhileCleanupIsPending() throws Exception {
        open();
        CountDownLatch responding = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger posts = new AtomicInteger();
        AtomicInteger cleanup = new AtomicInteger();
        ChannelRepository channels = new ChannelRepository(database, secrets, (scope, account, retiredAt) -> {
            if (cleanup.getAndIncrement() == 0) throw new IllegalStateException("fixture cleanup failure");
            InstagramPublishRepository.retireAttempt(context, scope, account, retiredAt);
        });
        EncryptedOAuthStore store = new EncryptedOAuthStore(context, channels);
        ChannelRepository.Snapshot channel = channels.save(instagram("ig-original", "instagram-old"));
        EncryptedOAuthStore.InstagramSession session = store.instagramSession();
        InstagramPublishRepository publisher = new InstagramPublishRepository(context, store,
                ControlledInstagramGraph.withResponse(chain -> {
                    boolean publish = chain.request().url().encodedPath().endsWith("/media_publish");
                    if (publish) {
                        posts.incrementAndGet();
                        responding.countDown();
                        try {
                            assertTrue(release.await(5, TimeUnit.SECONDS));
                        } catch (InterruptedException failure) {
                            Thread.currentThread().interrupt();
                            throw new java.io.IOException(failure);
                        }
                    }
                    String id = publish ? "876543210"
                            : "GET".equals(chain.request().method()) ? session.accountId : "123456789";
                    return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                            .code(200).message("Fixture").body(ResponseBody.create(
                                    "{\"id\":\"" + id + "\"}", null)).build();
                }));
        FutureTask<InstagramPublishRepository.Result> publish = new FutureTask<>(() -> publisher.publish(
                new ContentVersion("v1", "b1", session.accountId, null,
                        "Fixture post", "https://example.test/photo.jpg", 1L), session));
        new Thread(publish).start();
        SharedPreferences preferences = context.getSharedPreferences("instagram_feed_spike", Context.MODE_PRIVATE);
        String before;
        try {
            assertTrue(responding.await(5, TimeUnit.SECONDS));
            before = preferences.getString(session.accountId, null);
            assertNotNull(before);
            assertEquals(DisconnectResult.CLEANUP_PENDING, store.disconnect(channel.scope));
        } finally {
            release.countDown();
        }
        assertEquals(InstagramPublishRepository.Status.CANCELLED, publish.get(5, TimeUnit.SECONDS).status);
        assertEquals(before, preferences.getString(session.accountId, null));
        assertEquals(1, posts.get());
        channels.restore();
        assertFalse(preferences.contains(session.accountId));
        String retained = preferences.getString("retained:" + channel.scope.channelId + ":v1", null);
        assertNotNull(retained);
        assertFalse(retained.contains("123456789"));
        assertFalse(retained.contains("876543210"));
    }

    @Test public void choosingImmediateEraseKeepsOnlyTheManualCheckAfterReconnect() {
        open();
        ChannelRepository channels = new ChannelRepository(database, secrets, (scope, account, retiredAt) ->
                InstagramPublishRepository.retireAttempt(context, scope, account, retiredAt));
        EncryptedOAuthStore store = new EncryptedOAuthStore(context, channels);
        InstagramPublishRepository publisher = new InstagramPublishRepository(context, store,
                ControlledInstagramGraph.withResponse(chain -> {
                    throw new AssertionError("Checking a retired attempt must not send a request");
                }));
        ChannelRepository.Snapshot initial = channels.save(instagram("ig-original", "instagram-old"));
        SharedPreferences attempts = context.getSharedPreferences("instagram_feed_spike", Context.MODE_PRIVATE);
        attempts.edit().putString(initial.info.externalAccountId,
                "{\"versionId\":\"v1\",\"containerId\":\"private-container\"}").commit();
        publisher.setDisconnectChoice(initial.scope, true);
        assertEquals(DisconnectResult.DISCONNECTED, store.disconnect(initial.scope));
        assertFalse(attempts.contains(initial.info.externalAccountId));
        assertFalse(attempts.contains("retained:" + initial.scope.channelId + ":v1"));

        channels.save(instagram("ig-new", "instagram-new"));
        EncryptedOAuthStore.InstagramSession session = store.instagramSession();
        assertEquals(InstagramPublishRepository.Status.CONFIRM_PRIOR_POST, publisher.reconcile(session).status);
        assertNull(publisher.confirmPriorPostChecked(publisher.reconcile(session)));
        assertFalse(attempts.contains("needs-check:" + initial.scope.channelId));
    }

    @Test public void publishAtThirtyDaysRequiresFreshConfirmation() {
        assertExpiryRequiresConfirmation(false);
    }

    @Test public void expirySweepOnStartAlsoRequiresFreshConfirmation() {
        assertExpiryRequiresConfirmation(true);
    }

    @Test public void queuedPipelineSnapshotDropsRetiredBranchBeforeCleanupRuns() {
        open();
        java.util.ArrayDeque<Runnable> queued = new java.util.ArrayDeque<>();
        java.util.List<PipelineSnapshot> observed = new java.util.ArrayList<>();
        ChannelRepository channels = new ChannelRepository(database, secrets, (scope, account, retiredAt) -> {
            assertFalse(database.channels().isConnectedRevision(scope.channelId, scope.connectionRevision, retiredAt));
            assertTrue(observed.isEmpty());
            queued.removeFirst().run();
        });
        ChannelRepository.Snapshot a = channels.save(instagram("ig-a", "instagram-fake"));
        ChannelRepository.Snapshot b = channels.save(page("fb-b", "facebook-fake"));
        AiGateway gateway = new AiGateway(task -> null, new java.util.EnumMap<>(AiRequest.Provider.class),
                provider -> false, null, queued::addLast, System::currentTimeMillis,
                (id, revision) -> database.channels().isConnectedRevision(id, revision, System.currentTimeMillis()));
        ChannelPipeline pipeline = new ChannelPipeline(gateway, queued::addLast, System::currentTimeMillis,
                CheckpointStore.NONE, channels::wasRetired);
        ChannelPipeline.Session session = pipeline.start(new PipelineInput(
                "fixture-brief", "Topic", "Goal", "Audience", "Neutral", "vi", Collections.emptyList(),
                java.util.Arrays.asList(
                        new ChannelTarget(a.scope.channelId, ChannelPlatform.INSTAGRAM, a.scope.connectionRevision),
                        new ChannelTarget(b.scope.channelId, ChannelPlatform.FACEBOOK, b.scope.connectionRevision))),
                observed::add);
        assertNotNull(session.snapshot().branch(a.scope.channelId));
        assertEquals(DisconnectResult.DISCONNECTED, channels.disconnect(a.scope));
        assertEquals(1, observed.size());
        assertNull(observed.get(0).branch(a.scope.channelId));
        assertNotNull(observed.get(0).branch(b.scope.channelId));
        assertNull(session.snapshot().branch(a.scope.channelId));
        assertNotNull(channels.credential(b.scope));
    }

    @Test public void imageDeliveryRejectsRoomRevisionEvenWhenCleanupIsDeferred() throws Exception {
        open();
        File files = new File(context.getCacheDir(), databaseName + "-images");
        ImageStore images = new ImageStore(files);
        ChannelRepository channels = new ChannelRepository(database, secrets, (scope, account, retiredAt) -> {
            throw new IllegalStateException("fixture cleanup deferred");
        });
        ChannelRepository.Snapshot a = channels.save(instagram("ig-a", "instagram-fake"));
        ChannelRepository.Snapshot b = channels.save(page("fb-b", "facebook-fake"));
        String briefId = "fixture-img-brief";
        long briefUpdatedAt = 100;
        String channelA = a.scope.channelId;
        String channelB = b.scope.channelId;
        database.briefs().insert(new BriefEntity(briefId, null, "Topic", "Goal", "Audience",
                "Tone", "vi", briefUpdatedAt, briefUpdatedAt), Collections.emptyList(), Arrays.asList(
                new BriefTargetEntity(briefId, channelA, a.scope.platform),
                new BriefTargetEntity(briefId, channelB, b.scope.platform)));
        BitmapTemplateRenderer renderer = new BitmapTemplateRenderer();
        ImageSpec siblingSpec = ImageSpec.defaults(ChannelPlatform.FACEBOOK);
        String shared = images.save(renderer.render(siblingSpec, "Shared fixture", "")).ref;
        EditorDao editor = database.editor();
        editor.saveVersion(new ContentVersion("ig-current", briefId, channelA, null,
                "Instagram", shared, 110), null, briefUpdatedAt);
        editor.saveVersion(new ContentVersion("fb-current", briefId, channelB, null,
                "Facebook", shared, 110), null, briefUpdatedAt);
        editor.approve(briefId, channelB, "fb-current", 111);
        CountDownLatch readyToClaim = new CountDownLatch(1);
        CountDownLatch allowClaim = new CountDownLatch(1);
        AtomicReference<ImageService.Result> result = new AtomicReference<>();
        ImageService.RevisionCheck revisions = new ImageService.RevisionCheck() {
            @Override public boolean current(String id, long revision) {
                return database.channels().isConnectedRevision(id, revision, System.currentTimeMillis());
            }

            @Override public ImageService.Result claimIfCurrent(String id, long revision,
                    Supplier<ImageService.Result> claim) {
                assertTrue(current(id, revision));
                readyToClaim.countDown();
                try {
                    assertTrue(allowClaim.await(10, TimeUnit.SECONDS));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(interrupted);
                }
                return channels.claimIfConnectedRevision(id, revision, claim);
            }
        };
        AtomicReference<Runnable> queued = new AtomicReference<>();
        ImageService service = new ImageService(task -> null, Collections.emptyMap(), provider -> false,
                null, images, renderer, revisions, queued::set, System::currentTimeMillis);
        ChannelTarget target = new ChannelTarget(a.scope.channelId, ChannelPlatform.INSTAGRAM,
                a.scope.connectionRevision);
        service.template(new ImageService.Request("fixture-img", target, "image",
                ImageSpec.defaults(target.platform), "", "Fixture", "SocialPilot"), result::set);
        FutureTask<Void> task = new FutureTask<>(queued.get(), null);
        Thread worker = new Thread(task, "sp024-image-delivery-test");
        worker.start();
        try {
            assertTrue(readyToClaim.await(10, TimeUnit.SECONDS));
            String[] saved = files.list();
            assertNotNull(saved);
            assertEquals(2, saved.length);
            String late = saved[0].equals(shared) ? saved[1] : saved[0];
            assertNotNull(images.file(late));
            assertEquals(1, editor.history(briefId, channelA).size());
            assertEquals(1, editor.history(briefId, channelB).size());
            assertEquals(DisconnectResult.CLEANUP_PENDING, channels.disconnect(a.scope));
            assertNotNull(channels.credential(b.scope));
            allowClaim.countDown();
            task.get(10, TimeUnit.SECONDS);
            assertEquals(ImageService.Result.Status.STALE, result.get().status);
            assertNull(result.get().asset);
            assertNull(images.file(late));
            assertArrayEquals(new String[] {shared}, files.list());
            assertThrows(IllegalStateException.class, () -> editor.saveGeneratedVersion(
                    new ContentVersion("ig-late", briefId, channelA, "ig-current", "Late",
                            shared, 120), "ig-current", briefUpdatedAt, a.scope.connectionRevision));
            assertNull(editor.version("ig-late"));
            assertEquals(1, editor.history(briefId, channelA).size());
            assertEquals(1, editor.history(briefId, channelB).size());
            assertEquals(shared, editor.version("ig-current").imageReference);
            assertEquals(shared, editor.version("fb-current").imageReference);
            assertEquals("fb-current", editor.requireEnqueueable(briefId, channelB, "fb-current").versionId);

            File siblingFile = images.file(shared);
            assertNotNull(siblingFile);
            Bitmap sibling = BitmapFactory.decodeFile(siblingFile.getAbsolutePath());
            assertNotNull(sibling);
            try {
                assertEquals(siblingSpec.widthPx, sibling.getWidth());
                assertEquals(siblingSpec.heightPx, sibling.getHeight());
            } finally {
                sibling.recycle();
            }
        } finally {
            allowClaim.countDown();
            worker.join(10000);
            String[] saved = files.list();
            if (saved != null) for (String ref : saved) images.delete(ref);
            files.delete();
        }
    }

    @Test public void expiryDuringContainerCreationBlocksPublishUntilFreshConfirmation() {
        open();
        AtomicLong clock = new AtomicLong();
        AtomicInteger containers = new AtomicInteger();
        AtomicInteger publishes = new AtomicInteger();
        ChannelRepository channels = new ChannelRepository(database, secrets, (scope, account, retiredAt) -> {
            InstagramPublishRepository.retireAttempt(context, scope, account, retiredAt);
            clock.set(retiredAt + TimeUnit.DAYS.toMillis(30) - 1);
        });
        EncryptedOAuthStore store = new EncryptedOAuthStore(context, channels);
        ChannelRepository.Snapshot original = channels.save(instagram("ig-original", "instagram-old"));
        SharedPreferences attempts = context.getSharedPreferences("instagram_feed_spike", Context.MODE_PRIVATE);
        assertTrue(attempts.edit().putString(original.info.externalAccountId,
                "{\"versionId\":\"old\",\"containerId\":\"123456789\"}").commit());
        assertEquals(DisconnectResult.DISCONNECTED, store.disconnect(original.scope));
        channels.save(instagram("ig-new", "instagram-new"));
        EncryptedOAuthStore.InstagramSession session = store.instagramSession();
        InstagramPublishRepository publisher = new InstagramPublishRepository(context, store,
                ControlledInstagramGraph.withResponse(chain -> {
                    String path = chain.request().url().encodedPath();
                    String body;
                    if (path.endsWith("/media")) {
                        if (containers.incrementAndGet() == 1) clock.incrementAndGet();
                        body = "{\"id\":\"123456789\"}";
                    } else if (path.endsWith("/media_publish")) {
                        publishes.incrementAndGet();
                        body = "{\"id\":\"987654321\"}";
                    } else if (path.endsWith("/987654321")) {
                        body = "{\"id\":\"987654321\",\"permalink\":\"https://www.instagram.com/p/fixture/\"}";
                    } else {
                        body = "{\"id\":\"" + session.accountId + "\"}";
                    }
                    return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                            .code(200).message("Fixture").body(ResponseBody.create(body, null)).build();
                }), clock::get);
        assertNull(publisher.confirmPriorPostChecked(publisher.reconcile(session)));
        ContentVersion version = new ContentVersion("new", "b1", session.accountId, null,
                "Fixture post", "https://example.test/photo.jpg", clock.get());
        InstagramPublishRepository.Result blocked = publisher.publish(version, session);
        assertEquals(InstagramPublishRepository.Status.CONFIRM_PRIOR_POST, blocked.status);
        assertEquals(1, containers.get());
        assertEquals(0, publishes.get());
        assertFalse(attempts.contains(session.accountId));
        assertNull(publisher.confirmPriorPostChecked(blocked));
        assertEquals(InstagramPublishRepository.Status.PUBLISHED, publisher.publish(version, session).status);
        assertEquals(1, publishes.get());
    }

    private void assertExpiryRequiresConfirmation(boolean startupSweep) {
        open();
        AtomicLong disconnectedAt = new AtomicLong();
        ChannelRepository channels = new ChannelRepository(database, secrets, (scope, account, retiredAt) -> {
            disconnectedAt.set(retiredAt);
            InstagramPublishRepository.retireAttempt(context, scope, account, retiredAt);
        });
        EncryptedOAuthStore store = new EncryptedOAuthStore(context, channels);
        AtomicLong clock = new AtomicLong(System.currentTimeMillis());
        InstagramPublishRepository publisher = new InstagramPublishRepository(context, store,
                ControlledInstagramGraph.withResponse(chain -> {
                    throw new AssertionError("Retained or expired evidence must block the Graph request");
                }), clock::get);
        ChannelRepository.Snapshot initial = channels.save(instagram("ig-original", "instagram-old"));
        SharedPreferences attempts = context.getSharedPreferences("instagram_feed_spike", Context.MODE_PRIVATE);
        String key = "retained:" + initial.scope.channelId + ":v1";
        attempts.edit().putString(initial.info.externalAccountId,
                "{\"versionId\":\"v1\",\"containerId\":\"private-container\"}").commit();
        assertEquals(DisconnectResult.DISCONNECTED, store.disconnect(initial.scope));
        assertTrue(attempts.contains(key));
        channels.save(instagram("ig-reconnect", "instagram-new"));
        EncryptedOAuthStore.InstagramSession session = store.instagramSession();
        ContentVersion version = new ContentVersion("v1", "b1", session.accountId, null,
                "Fixture post", "https://example.test/photo.jpg", clock.get());
        assertNull(publisher.confirmPriorPostChecked(publisher.reconcile(session)));

        long boundary = disconnectedAt.get() + TimeUnit.DAYS.toMillis(30);
        clock.set(boundary - 1);
        assertEquals(InstagramPublishRepository.Status.PRIOR_VERSION_BLOCKED, publisher.publish(version, session).status);
        assertTrue(attempts.contains(key));
        attempts.edit().putBoolean("needs-check:" + initial.scope.channelId, true).commit();
        InstagramPublishRepository.Result shown = publisher.reconcile(session);
        assertEquals(InstagramPublishRepository.Status.CONFIRM_PRIOR_POST, shown.status);
        clock.incrementAndGet();
        if (startupSweep) publisher.purgeExpiredEvidence();
        assertEquals(InstagramPublishRepository.Status.CONFIRM_PRIOR_POST,
                publisher.confirmPriorPostChecked(shown).status);
        assertEquals(InstagramPublishRepository.Status.CONFIRM_PRIOR_POST, publisher.publish(version, session).status);
        assertFalse(attempts.contains(key));
        assertNull(publisher.confirmPriorPostChecked(publisher.reconcile(session)));
        assertFalse(attempts.contains("needs-check:" + initial.scope.channelId));
    }

    private ChannelRepository open() {
        database = AppDatabase.open(context, databaseName);
        return new ChannelRepository(database, secrets);
    }

    private static OAuthExchangeResponse page(String session, String token) {
        return new OAuthExchangeResponse(session, "FACEBOOK", "1234567890", "PAGE", "Page",
                token, null, "bearer", null);
    }

    private static OAuthExchangeResponse instagram(String session, String token) {
        return new OAuthExchangeResponse(session, "INSTAGRAM", "17841459976957663", "PROFESSIONAL",
                "Instagram", token, null, "bearer", null, "1234567890",
                Collections.singletonList("instagram_basic"), "v27.0");
    }
}
