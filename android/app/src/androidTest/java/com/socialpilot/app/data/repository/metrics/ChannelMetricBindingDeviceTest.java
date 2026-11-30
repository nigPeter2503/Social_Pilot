package com.socialpilot.app.data.repository.metrics;

import android.content.Context;
import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.*;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.*;
import org.junit.*;
import static org.junit.Assert.*;

/** FAKE transport through production binding/candidate Room. No Meta request, no live evidence. */
public class ChannelMetricBindingDeviceTest {
    private SnapshotCandidateDatabase database;
    private ChannelRepository channels;
    private ChannelRepository.Snapshot connected;
    private ChannelMetricProvider provider;
    private RoomSnapshotDao store;
    private AtomicInteger calls;
    private int responseCode;
    private String body;
    private Snapshot.Scope scope;

    @Before public void setup() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        database = Room.inMemoryDatabaseBuilder(context, SnapshotCandidateDatabase.class).build();
        SecretStore secrets = new SecretStore() {
            private final Map<SecretRef, SecretRead> records = new HashMap<>();
            @Override public SecretNamespace namespace() { return SecretNamespace.SOCIAL_TOKEN; }
            @Override public String write(SecretRef reference, String value) {
                String revision = UUID.randomUUID().toString(); records.put(reference, SecretRead.success(value, revision)); return revision;
            }
            @Override public SecretRead read(SecretRef reference) { return records.getOrDefault(reference, SecretRead.missing()); }
            @Override public void delete(SecretRef reference) { records.remove(reference); }
        };
        channels = new ChannelRepository(database, secrets);
        connected = channels.save(new OAuthExchangeResponse(UUID.randomUUID().toString(), "INSTAGRAM", "17841459976957663",
                "PROFESSIONAL", "MO_PHONG", "FAKE-NOT-A-CREDENTIAL", null, "bearer", null, "1234567890",
                Collections.singletonList("instagram_basic"), "v27.0"));
        scope = new Snapshot.Scope(Platform.INSTAGRAM, FollowerRequest.Account.INSTAGRAM_PROFESSIONAL,
                connected.info.channelId, connected.info.externalAccountId, connected.info.connectionRevision);
        calls = new AtomicInteger(); responseCode = 200;
        body = "{\"id\":\"17841459976957663\",\"followers_count\":0}";
        OkHttpClient client = new OkHttpClient.Builder().addInterceptor(chain -> {
            calls.incrementAndGet();
            assertEquals("/v27.0/17841459976957663", chain.request().url().encodedPath());
            assertEquals("id,followers_count", chain.request().url().queryParameter("fields"));
            assertEquals("Bearer FAKE-NOT-A-CREDENTIAL", chain.request().header("Authorization"));
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(responseCode).message("MO_PHONG").body(ResponseBody.create(body, MediaType.get("application/json"))).build();
        }).build();
        provider = new ChannelMetricProvider(channels, client);
        store = new RoomSnapshotDao(database, FollowerResult.Source.API_THAT, RoomSnapshotDao.PostOwnership.UNAVAILABLE);
    }
    @After public void close() { database.close(); }
    private MetricCollectionCoordinator collector() {
        return new MetricCollectionCoordinator(store, FollowerResult.Source.API_THAT, provider,
                System::currentTimeMillis, () -> true, provider::afterCommit);
    }
    private MetricJob job() { return MetricJob.fresh(System.currentTimeMillis(), scope, "v27.0", true, Collections.emptyList()); }
    private void grant() {
        assertTrue(channels.recordCapability(connected.scope, new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT,
                CapabilityAvailability.AVAILABLE, "MO_PHONG-TEST-ONLY", "2026-11-30T00:00:00Z")));
    }

    @Test public void unverifiedDoesNotCallHttpOrPromoteExplorerEvidence() {
        collector().run(job(), 0, new MetricCollectionCoordinator.Control());
        assertEquals(0, calls.get());
        assertEquals(CapabilityAvailability.UNVERIFIED, channels.find(scope.channelId()).capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        SnapshotDao.History cache = store.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
        assertTrue(cache.lastGood().isEmpty()); assertNotNull(cache.lastAttempt());
    }

    @Test public void scopedCredentialFollowerZeroPersistsAndReplayDoesNoHttp() {
        grant(); MetricJob job = job();
        assertEquals(MetricCollectionCoordinator.State.COMPLETE, collector().run(job, 0, new MetricCollectionCoordinator.Control()).state());
        assertEquals(MetricCollectionCoordinator.State.COMPLETE, collector().run(job, 0, new MetricCollectionCoordinator.Control()).state());
        assertEquals(1, calls.get());
        SnapshotDao.History cache = store.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
        assertEquals(Long.valueOf(0), cache.lastGood().get(0).sample().value());
        assertEquals(scope.channelId(), cache.lastGood().get(0).key().subjectId());
        assertEquals(job.collectionId(), cache.lastAttempt().key().collectionId());
        String persisted = database.snapshotQueries().collectionAttempts("API_THAT", scope.channelId(), "CHANNEL", scope.channelId(), job.collectionId()).get(0).payload;
        assertFalse(persisted.contains("FAKE-NOT-A-CREDENTIAL")); assertFalse(persisted.contains("secret://"));
    }

    @Test public void authDiagnosticCommitsBeforeChannelRequiresReconnect() {
        grant(); responseCode = 401; body = "{\"error\":{\"code\":190}}";
        collector().run(job(), 0, new MetricCollectionCoordinator.Control());
        assertEquals(1, calls.get());
        assertEquals(ConnectionStatus.REAUTH_REQUIRED, channels.find(scope.channelId()).info.connectionStatus);
        SnapshotDao.History cache = store.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
        assertEquals(SocialError.Code.AUTH_REQUIRED, cache.lastAttempt().outcomes().get(0).error().code);
        assertTrue(cache.lastGood().isEmpty());
        collector().run(job(), 0, new MetricCollectionCoordinator.Control()); assertEquals(1, calls.get());
    }

    @Test public void wrongVersionAndRetiredRevisionRejectBeforeHttp() {
        grant();
        MetricJob wrong = MetricJob.fresh(System.currentTimeMillis(), scope, "v26.0", true, Collections.emptyList());
        collector().run(wrong, 0, new MetricCollectionCoordinator.Control()); assertEquals(0, calls.get());
        assertEquals(ChannelRepository.DisconnectResult.DISCONNECTED, channels.disconnect(connected.scope));
        collector().run(job(), 0, new MetricCollectionCoordinator.Control()); assertEquals(0, calls.get());
    }
}
