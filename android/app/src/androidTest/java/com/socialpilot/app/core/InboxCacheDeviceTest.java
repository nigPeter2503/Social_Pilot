package com.socialpilot.app.core;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.Gson;
import com.socialpilot.app.data.local.*;
import com.socialpilot.app.data.local.comment.*;
import com.socialpilot.app.data.local.commentsync.*;
import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.data.repository.comment.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;
import static org.junit.Assert.*;

/** MO_PHONG named database only. No fixture is placed in socialpilot.db or labelled API_THAT. */
public class InboxCacheDeviceTest {
    private static final String NAME="sp042-mo-phong-cache";
    private final Gson json=new Gson();
    private CommentPageRequest query(boolean ig) {
        return new CommentPageRequest(ig?CommentPageRequest.Account.INSTAGRAM_PROFESSIONAL:CommentPageRequest.Account.FACEBOOK_PAGE,
                ig?"fixture-ig":"fixture-fb",1,"account","external",CommentPageRequest.Target.POST,"external",null,
                ig?CommentPageRequest.Query.IG_COMMENTS:CommentPageRequest.Query.FB_TOPLEVEL,2,null,"v27.0",null);
    }
    private void seed(AppDatabase db,CommentPageRequest q) {
        ChannelEntity channel=new ChannelEntity();channel.channelId=q.channelId;channel.platform=q.platform.name();
        channel.accountType=q.account.type.name();channel.externalAccountId="account";channel.displayName="MO_PHONG "+q.platform;
        channel.connectionRevision=1;channel.status="REAUTH_REQUIRED";db.channels().save(channel);
        CommentTables.Post post=new CommentTables.Post();post.id="local-"+q.channelId;post.channelId=q.channelId;post.externalPostId=q.postId;
        post.payload="{\"id\":\""+post.id+"\",\"scope\":{\"platform\":\""+q.platform+"\",\"accountType\":\""+q.account.type+"\","
                +"\"channelId\":\""+q.channelId+"\",\"connectionRevision\":1,\"externalAccountId\":\"account\"},"
                +"\"externalPostId\":\"external\",\"source\":\"MO_PHONG\"}";db.commentSync().insert(post);
        CommentTables.QueryState query=new CommentTables.QueryState();query.fingerprint=q.queryFingerprint;query.channelId=q.channelId;
        query.revision=1;query.localPostId=post.id;query.definition=json.toJson(q);
        query.checkpoint="{\"state\":\"COMPLETE\",\"lastCompleteSyncAt\":123,\"completedChains\":2}";
        query.attempt="{\"lastAttemptAt\":200}";db.commentSync().remember(query);
        for(String id:new String[]{"same","other"}) {
            CommentTables.Comment c=new CommentTables.Comment();c.platform=q.platform.name();c.channelId=q.channelId;c.revision=1;
            c.localPostId=post.id;c.commentId=id;c.handled=id.equals("same");
            c.payload="{\"localPostId\":\""+post.id+"\",\"parentState\":\"UNKNOWN\",\"message\":\"MO_PHONG\",\"observation\":{"
                    +"\"scope\":{\"platform\":\""+q.platform+"\",\"channelId\":\""+q.channelId+"\",\"connectionRevision\":1},"
                    +"\"postId\":\"external\",\"commentId\":\""+id+"\",\"source\":\"MO_PHONG\"}}";
            db.commentSync().save(c);CommentTables.Membership member=new CommentTables.Membership();member.fingerprint=q.queryFingerprint;
            member.commentId=id;db.commentSync().include(member);
        }
    }
    private CommentRepository repo(AppDatabase db) {
        var store=new CommentRoomStore(db);
        var writer=CommentPageWriter.forSimulation(store.comments,new CommentCursorCodec(new SecretKeySpec(new byte[16],"AES")));
        return new CommentRepository(new CommentSyncCoordinator(new CommentCache(writer),q->{throw new AssertionError("No provider");},
                ()->500L,()->false,Runnable::run,2),1000);
    }
    private List<String> ids(CommentInbox.Snapshot snapshot) {
        List<String> ids=new ArrayList<>();for(var row:snapshot.rows())ids.add(row.query().platform+":"+row.comment().observation.commentId);
        Collections.sort(ids);return ids;
    }
    @Test public void threeFiltersReturnExactIdsWithReauthAndCleanupKeepsOtherChannel() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();String name=NAME+"-"+UUID.randomUUID();
        AppDatabase db=AppDatabase.open(context,name);
        try {
            var fb=query(false);var ig=query(true);seed(db,fb);seed(db,ig);var repository=repo(db);
            var queries=new CommentRoomStore(db).inboxQueries();
            var inbox=new InboxRepository(db,()->repository);
            for(var handled:CommentStore.Handled.values()) {
                var snapshot=inbox.load(new CommentInbox.Filter(null,null,handled)).snapshot();
                assertEquals(handled==CommentStore.Handled.ALL?Arrays.asList("FACEBOOK:other","FACEBOOK:same","INSTAGRAM:other","INSTAGRAM:same"):
                        handled==CommentStore.Handled.HANDLED?Arrays.asList("FACEBOOK:same","INSTAGRAM:same"):
                        Arrays.asList("FACEBOOK:other","INSTAGRAM:other"),ids(snapshot));
                var only=inbox.load(new CommentInbox.Filter(ig.channelId,"local-"+ig.channelId,handled)).snapshot();
                assertEquals(handled==CommentStore.Handled.ALL?Arrays.asList("INSTAGRAM:other","INSTAGRAM:same"):
                        Collections.singletonList(handled==CommentStore.Handled.HANDLED?"INSTAGRAM:same":"INSTAGRAM:other"),ids(only));
                assertEquals(123L,(long)only.threads().get(0).view().lastCompleteSyncAt());
                assertEquals(200L,(long)only.threads().get(0).view().lastAttemptAt());
                var selection=inbox.select(new CommentInbox.Filter(ig.channelId,"local-"+ig.channelId,handled),only.rows().get(0));
                assertNotNull(selection);assertEquals("local-"+ig.channelId,selection.postContext().id);
                assertNull(selection.currentReplyCapability());
                assertEquals(1,inbox.refreshQueries(new CommentInbox.Filter(ig.channelId,"local-"+ig.channelId,handled)).size());
            }
            db.runInTransaction(()->{db.commentSync().deleteQueries(fb.channelId,1);db.commentSync().deleteComments(fb.channelId,1);});
            assertEquals(Arrays.asList("INSTAGRAM:other","INSTAGRAM:same"),ids(CommentInbox.load(new CommentRoomStore(db).inboxQueries(),
                    new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),repository::loadCached)));
        } finally {db.close();context.deleteDatabase(name);}
    }
    @Test public void explicitHandlingSurvivesReopenAndRejectsRetiredSelection() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="handled-"+UUID.randomUUID()+".db";
        AppDatabase db=AppDatabase.open(context,name);
        try {
            var q=query(false);seed(db,q);
            db.getOpenHelper().getWritableDatabase().execSQL("UPDATE channels SET status='CONNECTED' WHERE channelId=?",new Object[]{q.channelId});
            var filter=new CommentInbox.Filter(q.channelId,null,CommentStore.Handled.ALL);
            var row=CommentInbox.load(List.of(q),filter,repo(db)::loadCached).rows().stream()
                    .filter(r->r.comment().observation.commentId.equals("other")).findFirst().orElseThrow();
            var store=new CommentRoomStore(db);
            assertTrue(store.markHandled(row,true));
            assertEquals(2,repo(db).loadCached(q,CommentStore.Handled.HANDLED).rows().size());
            store.comments.transaction(tx->{tx.putComment(row.comment());return null;});
            assertEquals(2,repo(db).loadCached(q,CommentStore.Handled.HANDLED).rows().size());
            db.close();db=AppDatabase.open(context,name);
            assertEquals(2,repo(db).loadCached(q,CommentStore.Handled.HANDLED).rows().size());
            assertTrue(new CommentRoomStore(db).markHandled(row,false));
            assertEquals(1,repo(db).loadCached(q,CommentStore.Handled.UNHANDLED).rows().size());
            db.getOpenHelper().getWritableDatabase().execSQL("UPDATE channels SET connectionRevision=2 WHERE channelId=?",new Object[]{q.channelId});
            assertFalse(new CommentRoomStore(db).markHandled(row,true));
        } finally {db.close();context.deleteDatabase(name);}
    }

    @Test public void cacheAndTimestampsSurviveNewProcessOffline() {
        String phase=InstrumentationRegistry.getArguments().getString("inboxPhase");if(phase==null)return;
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();AppDatabase db=AppDatabase.open(context,NAME);
        try {
            if(phase.equals("seed")) {seed(db,query(false));seed(db,query(true));
                context.getSharedPreferences(NAME,0).edit().putInt("pid",android.os.Process.myPid()).commit();}
            else {
                assertNotEquals(context.getSharedPreferences(NAME,0).getInt("pid",0),android.os.Process.myPid());
                var snapshot=CommentInbox.load(new CommentRoomStore(db).inboxQueries(),new CommentInbox.Filter(null,null,CommentStore.Handled.ALL),repo(db)::loadCached);
                assertEquals(Arrays.asList("FACEBOOK:other","FACEBOOK:same","INSTAGRAM:other","INSTAGRAM:same"),ids(snapshot));
                for(var t:snapshot.threads()){assertEquals(123L,(long)t.view().lastCompleteSyncAt());assertEquals(200L,(long)t.view().lastAttemptAt());}
            }
        } finally {db.close();if(phase.equals("resume"))context.deleteDatabase(NAME);}
    }
}
