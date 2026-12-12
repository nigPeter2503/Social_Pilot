package com.socialpilot.app.core;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.*;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.snapshot.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.metrics.ChannelMetricProvider;
import com.socialpilot.app.data.security.EncryptedSecretStore;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.junit.*;
import static org.junit.Assert.*;

/** Explicit offline preparation of the authorized upgraded clone; never creates a measurement. */
public final class MetricPreparationInstrumentedTest {
    @Test public void migrateAndReopenSharedProductionDatabase() throws Exception {
        var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit SP-045 opt-in required", "true".equals(args.getString("sp045Live")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(MetricLiveRunner.IsolatedApplication.class, context.getApplicationContext().getClass());
        JsonObject before = MetricInventory.read(context);
        assertEquals(Integer.parseInt(args.getString("metricFromVersion")), before.get("appDatabaseVersion").getAsInt());
        JsonObject report = new JsonObject();
        report.add("before", before);
        // A deliberate, explicit schema-preparation step; inventory/readback never migrate implicitly.
        for (int pass = 0; pass < 2; pass++) {
            AppDatabase database = AppDatabase.open(context);
            try {
                assertEquals(7, database.getOpenHelper().getWritableDatabase().getVersion());
                assertEquals("socialpilot.db", new File(database.getOpenHelper().getDatabaseName()).getName());
                ChannelRepository channels = new ChannelRepository(database,
                        new EncryptedSecretStore(context, SecretNamespace.SOCIAL_TOKEN));
                RoomSnapshotDao snapshots = new RoomSnapshotDao(database, FollowerResult.Source.API_THAT,
                        new RoomPostOwnership(database, FollowerResult.Source.API_THAT));
                JsonArray counts = new JsonArray();
                for (var channel : channels.list()) {
                    var account = ChannelMetricProvider.account(channel.info);
                    if (account == null) continue;
                    Snapshot.Scope scope = new Snapshot.Scope(channel.info.platform, account, channel.info.channelId,
                            channel.info.externalAccountId, channel.info.connectionRevision);
                    var history = snapshots.read(scope, FollowerResult.Source.API_THAT, 0, Long.MAX_VALUE);
                    JsonObject row = new JsonObject(); row.addProperty("channelId", scope.channelId());
                    row.addProperty("revision", scope.connectionRevision()); row.addProperty("snapshots", history.snapshots().size());
                    row.addProperty("attempts", history.attempts().size()); counts.add(row);
                }
                report.add("readback" + pass, counts);
            } finally { database.close(); }
        }
        JsonObject after = MetricInventory.read(context);
        assertEquals(before.get("channels"), after.get("channels"));
        assertEquals(report.get("readback0"), report.get("readback1"));
        report.add("after", after); report.addProperty("sentRequests", 0);
        report.addProperty("status", "PRODUCTION_V7_PREPARED_REOPENED_NO_MEASUREMENT_CREATED");
        try (Writer out = new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(), "sp045-prepare-report.json")), StandardCharsets.UTF_8)) {
            out.write(new Gson().toJson(report));
        }
    }
}
