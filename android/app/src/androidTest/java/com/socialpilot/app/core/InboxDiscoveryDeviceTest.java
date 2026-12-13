package com.socialpilot.app.core;

import android.content.Context;
import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.Gson;
import com.socialpilot.app.data.local.*;
import com.socialpilot.app.data.local.commentsync.*;
import com.socialpilot.app.data.remote.social.CommentPageRequest;
import org.junit.Test;
import static org.junit.Assert.*;

/** Isolated in-memory Room fixture. Never reads app accounts or calls providers. */
public class InboxDiscoveryDeviceTest {
    @Test public void onlyCurrentRevisionNonDisconnectedQueriesAreDiscovered() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db=Room.inMemoryDatabaseBuilder(context,AppDatabase.class).build();
        try {
            ChannelEntity channel=new ChannelEntity();
            channel.channelId="fixture-channel"; channel.platform="FACEBOOK"; channel.accountType="PAGE";
            channel.externalAccountId="fixture-account"; channel.connectionRevision=1; channel.status="CONNECTED";
            db.channels().save(channel);
            CommentTables.Post post=new CommentTables.Post();
            post.id="fixture-post"; post.channelId=channel.channelId; post.externalPostId="external"; post.payload="{}";
            db.commentSync().insert(post);
            var query=new CommentPageRequest(CommentPageRequest.Account.FACEBOOK_PAGE, channel.channelId,1,
                    channel.externalAccountId,"external",CommentPageRequest.Target.POST,"external",null,
                    CommentPageRequest.Query.FB_TOPLEVEL,10,null,"v27.0",null);
            CommentTables.QueryState row=new CommentTables.QueryState();
            row.fingerprint=query.queryFingerprint; row.localPostId=post.id; row.channelId=channel.channelId;
            row.revision=1; row.definition=new Gson().toJson(query); db.commentSync().remember(row);
            assertEquals(query.queryFingerprint,new CommentRoomStore(db).inboxQueries().get(0).queryFingerprint);
            channel.connectionRevision=2; db.channels().save(channel);
            assertTrue(new CommentRoomStore(db).inboxQueries().isEmpty());
            channel.connectionRevision=1; channel.status="REAUTH_REQUIRED"; db.channels().save(channel);
            assertEquals(1,new CommentRoomStore(db).inboxQueries().size());
            channel.status="DISCONNECTED"; db.channels().save(channel);
            assertTrue(new CommentRoomStore(db).inboxQueries().isEmpty());
        } finally { db.close(); }
    }
}