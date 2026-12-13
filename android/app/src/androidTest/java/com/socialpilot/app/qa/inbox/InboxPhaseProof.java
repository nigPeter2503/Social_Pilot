package com.socialpilot.app.qa.inbox;

import android.content.Context;
import android.content.pm.PackageManager;
import com.google.gson.Gson;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.publishedpost.PublishedPost;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.domain.contract.secret.SecretRead;
import com.socialpilot.app.domain.contract.social.*;
import java.io.*;
import java.security.MessageDigest;

/** Local re-read for both admission and network dispatch; no provider calls or restore hooks. */
public final class InboxPhaseProof {
    private InboxPhaseProof() {}
    public static InboxRequestGate.Proof read(Context context,AppDatabase db,ChannelRepository channels,
            InboxRequestGate.Scope target,String verifiedBuildSourceSha256) {
        try {
            // Source digest is pinned by the host build receipt; APK + signer are independently rehashed here.
            String apk=hash(new FileInputStream(context.getApplicationInfo().sourceDir));
            @SuppressWarnings("deprecation") var info=context.getPackageManager().getPackageInfo(context.getPackageName(),PackageManager.GET_SIGNATURES);
            @SuppressWarnings("deprecation") byte[] signature=info.signatures[0].toByteArray();
            String signer=hash(new ByteArrayInputStream(signature));
            var channel=channels.find(target.channel());var stored=db.channels().find(target.channel());
            if(channel==null||stored==null)return null;
            String payload=db.commentSync().post(target.channel(),target.post());
            PublishedPost post=payload==null?null:new Gson().fromJson(payload,PublishedPost.class);
            String local=post!=null&&post.scope.connectionRevision==channel.info.connectionRevision
                    &&post.scope.platform==channel.info.platform&&post.scope.externalAccountId.equals(channel.info.externalAccountId)
                    &&post.source==com.socialpilot.app.data.local.publishedpost.PublishedPostInput.Source.API_THAT?post.id:null;
            var actual=new InboxRequestGate.Scope(channel.info.platform.name(),channel.info.channelId,channel.info.connectionRevision,
                    channel.info.externalAccountId,target.post(),local);
            boolean workClear=db.publishJobs().unfinishedJobIds().isEmpty();
            File work=context.getDatabasePath("androidx.work.workdb");
            if(work.exists())try(var raw=android.database.sqlite.SQLiteDatabase.openDatabase(work.getPath(),null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY);
                    var cursor=raw.rawQuery("SELECT COUNT(*) FROM workspec WHERE state NOT IN (2,3,5)",null)) {
                cursor.moveToFirst();workClear&=cursor.getLong(0)==0;
            }
            return new InboxRequestGate.Proof(actual,context.getPackageName(),verifiedBuildSourceSha256,apk,signer,
                    channel.verificationIdentity(),db.getOpenHelper().getReadableDatabase().getVersion(),
                    channel.credentialStatus==SecretRead.Status.SUCCESS,stored.effectiveExpiresAtMillis,stored.tokenExpiresAtMillis,stored.dataAccessExpiresAtMillis,
                    channel.info.connectionStatus==ConnectionStatus.CONNECTED,
                    channel.capability(SocialOperation.READ_COMMENTS).availability==CapabilityAvailability.AVAILABLE,workClear);
        }catch(Exception failure){throw new IllegalStateException("SP042_LOCAL_PROOF_UNREADABLE");}
    }
    private static String hash(InputStream input) throws Exception {
        try(input){MessageDigest digest=MessageDigest.getInstance("SHA-256");byte[] bytes=new byte[65536];int count;
            while((count=input.read(bytes))!=-1)digest.update(bytes,0,count);
            StringBuilder result=new StringBuilder();for(byte value:digest.digest())result.append(String.format(java.util.Locale.ROOT,"%02x",value&255));return result.toString();}
    }
}
