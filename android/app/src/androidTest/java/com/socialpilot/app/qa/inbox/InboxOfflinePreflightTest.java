package com.socialpilot.app.qa.inbox;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.*;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.security.EncryptedSecretStore;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import com.socialpilot.app.domain.contract.social.SocialOperation;
import java.io.*;
import java.net.*;
import java.util.*;
import okhttp3.Request;
import org.junit.*;
import static org.junit.Assert.*;

/** Explicit offline clone only; never calls restore(), importPost(), refresh() or a provider. */
public final class InboxOfflinePreflightTest {
    @Test public void inventoryCredentialAndPendingWorkWithoutProvider() throws Exception {
        var args=InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Offline-only opt-in required","true".equals(args.getString("sp042Offline")));
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(InboxPreflightRunner.OfflineApplication.class,context.getApplicationContext().getClass());
        assertEquals("com.socialpilot.app.manualqa",context.getPackageName());
        assertEquals(1,android.provider.Settings.Global.getInt(context.getContentResolver(),"airplane_mode_on",0));
        JsonObject report=new JsonObject();report.addProperty("at",Long.toString(System.currentTimeMillis()));
        report.addProperty("pid",android.os.Process.myPid());report.addProperty("package",context.getPackageName());
        report.addProperty("mode","OFFLINE_ONLY_NO_PROVIDER_BINDING");
        // Count original persisted jobs with raw read-only SQLite before the isolated scheduler is used.
        File workFile=context.getDatabasePath("androidx.work.workdb");
        if(workFile.exists())try(SQLiteDatabase raw=SQLiteDatabase.openDatabase(workFile.getPath(),null,SQLiteDatabase.OPEN_READONLY);
                var cursor=raw.rawQuery("SELECT COUNT(*) FROM workspec WHERE state NOT IN (2,3,5)",null)) {
            cursor.moveToFirst();report.addProperty("persistedUnfinishedWork",cursor.getLong(0));
        } else report.addProperty("persistedUnfinishedWork",0);
        AppDatabase db=AppDatabase.open(context);
        try {
            // Existing registered v6→v7 migration happens only on the disposable clone.
            report.addProperty("databaseVersion",db.getOpenHelper().getReadableDatabase().getVersion());
            report.addProperty("pendingPublishJobs",db.publishJobs().unfinishedJobIds().size());
            var channels=new ChannelRepository(db,new EncryptedSecretStore(context,SecretNamespace.SOCIAL_TOKEN));
            JsonArray rows=new JsonArray();
            for(var channel:channels.list()) {
                var stored=db.channels().find(channel.info.channelId);JsonObject row=new JsonObject();
                row.addProperty("channelId",channel.info.channelId);row.addProperty("revision",channel.info.connectionRevision);
                row.addProperty("platform",channel.info.platform.name());row.addProperty("account",channel.info.externalAccountId);
                row.addProperty("effectiveStatus",channel.info.connectionStatus.name());row.addProperty("credentialStatus",channel.credentialStatus.name());
                row.addProperty("effectiveExpiresAtMillis",stored.effectiveExpiresAtMillis);
                row.addProperty("tokenExpiresAtMillis",stored.tokenExpiresAtMillis);row.addProperty("dataAccessExpiresAtMillis",stored.dataAccessExpiresAtMillis);
                row.addProperty("expiryKnownAndFuture",stored.effectiveExpiresAtMillis!=null&&stored.effectiveExpiresAtMillis>System.currentTimeMillis());
                row.addProperty("readComments",channel.capability(SocialOperation.READ_COMMENTS).availability.name());
                row.addProperty("readReason",channel.capability(SocialOperation.READ_COMMENTS).reasonCode);
                row.addProperty("grantIdentitySha256",channel.verificationIdentity());
                String target=channel.info.platform.name().equals("FACEBOOK")?"1427548503779474_122109617565532657":"18111630677338097";
                var scope=new InboxRequestGate.Scope(channel.info.platform.name(),channel.info.channelId,channel.info.connectionRevision,
                        channel.info.externalAccountId,target,null);
                var proof=InboxPhaseProof.read(context,db,channels,scope,args.getString("sp042SourceSha256"));
                assertNotNull(proof);assertNotNull(proof.apkSha256());assertEquals(64,proof.signerSha256().length());
                row.add("localPhaseProof",new GsonBuilder().serializeNulls().create().toJsonTree(proof));
                row.add("grantedScopes",new Gson().toJsonTree(channel.grantedScopes));rows.add(row);
            }
            report.add("channels",rows);
            for(String table:new String[]{"published_posts","comments","comment_queries","comment_membership"}) {
                try(var cursor=db.getOpenHelper().getReadableDatabase().query("SELECT COUNT(*) FROM "+table)) {
                    cursor.moveToFirst();report.addProperty(table,cursor.getLong(0));
                }
            }
        }
        finally { db.close(); }
        var gate=InboxRequestGate.locked();
        try {gate.client(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",18896)))
                .newCall(new Request.Builder().url("https://graph.facebook.com/v27.0/blocked-probe").build()).execute();fail("Must deny");}
        catch(InboxRequestGate.Denied expected){assertEquals("LOCKED",expected.reason);}
        report.addProperty("gateDispatched",gate.dispatched());assertEquals(0,gate.dispatched());
        report.addProperty("providerPhase","NONE");report.addProperty("status","PREFLIGHT_RECORDED_LIVE_STILL_LOCKED");
        try(Writer out=new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(),"sp042-offline-preflight.json")),"UTF-8")) {
            new GsonBuilder().serializeNulls().create().toJson(report,out);
        }
    }
}
