package com.socialpilot.app.data.repository;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.os.Handler;
import android.os.Looper;
import com.google.gson.Gson;
import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.ChannelSecretCleanup;
import com.socialpilot.app.data.repository.ChannelRepository.ExpiredGrantException;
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
import com.socialpilot.app.domain.contract.social.SocialOperation;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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

    private ChannelRepository open() {
        database = Room.databaseBuilder(context, AppDatabase.class, databaseName)
                .addMigrations(AppDatabase.MIGRATION_1_2).build();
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
