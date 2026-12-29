package com.socialpilot.app.core;

import static org.junit.Assert.*;
import android.content.*;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.work.Data;
import androidx.work.testing.TestListenableWorkerBuilder;
import com.socialpilot.app.data.remote.instagram.*;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.social.*;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import java.io.File;
import java.util.UUID;
import okhttp3.*;
import org.junit.*;

/** Actual publish completion -> production post/query stores. Graph intercepted locally, no network. */
public final class PublishedCommentHandoffDeviceTest {
    private AppContainer app;
    private Context context;
    private InstagramGraphClient graph;
    @Before public void open() {
        Context target=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertFalse("Run this QA class with airplane mode on", NetworkStatus.of(target).isOnline());
        String prefix="n1-"+UUID.randomUUID()+"-";
        context=new ContextWrapper(target){
            @Override public Context getApplicationContext(){return this;}
            @Override public File getDatabasePath(String name){return super.getDatabasePath(prefix+name);}
            @Override public SharedPreferences getSharedPreferences(String name,int mode){return super.getSharedPreferences(prefix+name,mode);}
        };
        graph=ControlledInstagramGraph.withResponse(chain->{
            var request=chain.request();
            assertEquals("GET",request.method());
            String post=request.url().pathSegments().get(1);
            String field=request.url().queryParameter("fields");
            String json=field!=null&&field.contains("permalink")
                    ? "{\"id\":\""+post+"\",\"permalink_url\":\"https://www.facebook.com/fixture/posts/1\",\"permalink\":\"https://www.instagram.com/p/fixture/\"}"
                    : "{\"id\":\""+post+"\",\"from\":{\"id\":\"123456\"},\"owner\":{\"id\":\"987654\"}}";
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("fixture")
                    .body(ResponseBody.create(json,MediaType.get("application/json"))).build();
        });
        app=new AppContainer(context,null,null,graph);
    }
    @After public void close(){if(app!=null){app.io.shutdownNow();app.database.close();app.prototypeDatabase.close();}}
    private com.socialpilot.app.data.repository.ChannelRepository.Snapshot channel(boolean allow){
        var c=app.channels.save(new OAuthExchangeResponse("n1-fb","FACEBOOK","123456","PAGE","Fixture","synthetic",null,"bearer",null));
        if(allow) app.channels.recordCapability(c.scope,new ChannelCapability(SocialOperation.READ_COMMENTS,CapabilityAvailability.AVAILABLE,null,"2026-12-28T00:00:00Z"));
        return app.channels.find(c.scope.channelId);
    }
    private PublishJobWorker completion(String channel,long revision){
        app.database.getOpenHelper().getWritableDatabase().execSQL("INSERT INTO publish_jobs(jobId,channelId,briefId,approvedVersionId,connectionRevision,createdAt,state,dispatchId,postId) VALUES('job',?,'brief','version',?,1,'PUBLISHED_URL_PENDING','dispatch','123456_1234567')",new Object[]{channel,revision});
        return TestListenableWorkerBuilder.from(context,PublishJobWorker.class).setInputData(new Data.Builder().putString("jobId","job").build()).build();
    }
    @Test public void facebookCompletionCreatesOneQueryAndRepeatedSuccessDoesNotRepublish(){
        var c=channel(true);var worker=completion(c.scope.channelId,c.scope.connectionRevision);
        worker.runJob(app,new MetaPublishAdapter(graph));
        assertEquals("SUCCESS",app.database.publishJobs().job("job").state);
        var store=new CommentRoomStore(app.database);assertEquals(1,store.inboxQueries().size());
        assertNotNull(app.database.publishJobs().job("job").localPostId);
        worker.runJob(app,new MetaPublishAdapter(graph));assertEquals(1,store.inboxQueries().size());
    }
    @Test public void missingReadPermissionKeepsPublishedPostWithoutCreatingQuery(){
        var c=channel(false);completion(c.scope.channelId,c.scope.connectionRevision).runJob(app,new MetaPublishAdapter(graph));
        assertEquals("SUCCESS",app.database.publishJobs().job("job").state);
        assertNotNull(app.database.publishJobs().job("job").localPostId);
        assertTrue(new CommentRoomStore(app.database).inboxQueries().isEmpty());
    }
    @Test public void instagramReconciliationRegistersOwnedMediaAndItsQueryWithoutPublishingAgain(){
        app.oauthStore.saveConnected(new OAuthExchangeResponse("n1-ig","INSTAGRAM","987654","PROFESSIONAL","Fixture IG",
                "synthetic-ig",null,"bearer",null,"123456",java.util.List.of("instagram_basic","instagram_manage_comments"),"v27.0"));
        var session=app.oauthStore.instagramSession();
        app.channels.recordCapability(session.scope(),new ChannelCapability(SocialOperation.READ_COMMENTS,CapabilityAvailability.AVAILABLE,null,"2026-12-28T00:00:00Z"));
        context.getSharedPreferences("instagram_feed_spike",0).edit().putString("987654",
                "{\"versionId\":\"v1\",\"containerId\":\"998000\",\"mediaId\":\"999000\",\"dispatched\":true}").commit();
        assertEquals(com.socialpilot.app.data.repository.InstagramPublishRepository.Status.PUBLISHED,app.instagram.reconcile(session).status);
        assertEquals(1,new CommentRoomStore(app.database).inboxQueries().size());
        assertEquals("999000",new CommentRoomStore(app.database).inboxQueries().get(0).postId);
        assertEquals(com.socialpilot.app.data.repository.InstagramPublishRepository.Status.PUBLISHED,app.instagram.reconcile(session).status);
        assertEquals(1,new CommentRoomStore(app.database).inboxQueries().size());
    }
}
