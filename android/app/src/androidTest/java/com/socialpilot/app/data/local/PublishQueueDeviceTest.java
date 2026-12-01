package com.socialpilot.app.data.local;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.commentsync.CommentSyncDao;
import com.socialpilot.app.data.local.commentsync.CommentTables;
import com.socialpilot.app.data.local.publishedpost.PublishedPostInput;
import com.socialpilot.app.data.local.publishedpost.PublishedPostRepository;
import com.socialpilot.app.data.local.publishedpost.PublishedPostScope;
import com.socialpilot.app.domain.contract.social.AccountType;
import com.socialpilot.app.domain.contract.social.Platform;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import com.socialpilot.app.domain.contract.social.PublishResult;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;

import static com.socialpilot.app.data.local.PublishJobDao.Decision.APPROVAL_REQUIRED;
import static com.socialpilot.app.data.local.PublishJobDao.Decision.CONNECTION_CHANGED;
import static com.socialpilot.app.data.local.PublishJobDao.Decision.CREATED;
import static com.socialpilot.app.data.local.PublishJobDao.Decision.EXISTING;
import static com.socialpilot.app.data.local.PublishJobDao.Decision.REQUEST_CONFLICT;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class PublishQueueDeviceTest {
    @Database(entities = {BriefEntity.class, BriefTargetEntity.class, ContentVersionEntity.class,
            ChannelEntity.class, ChannelSecretCleanup.class, PublishJobEntity.class, PublishRequestKeyEntity.class,
            CommentTables.Post.class, CommentTables.Comment.class, CommentTables.QueryState.class,
            CommentTables.Membership.class},
            version = 1, exportSchema = false)
    public abstract static class QueueTestDatabase extends RoomDatabase {
        public abstract PublishJobDao publishJobs();
        public abstract ChannelDao channels();
        public abstract CommentSyncDao commentSync();
    }

    @Test public void approvedVersionReturnsTheSamePersistedJobAfterReopening() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "publish-queue-" + UUID.randomUUID() + ".db";
        QueueTestDatabase db = Room.databaseBuilder(context, QueueTestDatabase.class, name).build();
        try {
            seed(db);
            PublishJobDao.Admission first = db.publishJobs().admit(request("first", 2), 10);
            assertEquals(CREATED, first.decision);
            String jobId = first.jobId;
            assertEquals(jobId, db.publishJobs().admit(request("double-tap", 2), 11).jobId);

            db.close();
            db = Room.databaseBuilder(context, QueueTestDatabase.class, name).build();
            assertEquals(EXISTING, db.publishJobs().admit(request("double-tap", 2), 12).decision);
            assertEquals(REQUEST_CONFLICT, db.publishJobs().admit(request("double-tap", 3), 12).decision);
            assertEquals(jobId, db.publishJobs().admit(request("new-id", 2), 12).jobId);
            assertEquals("version", db.publishJobs().job(jobId).approvedVersionId);
            PublishRequest dispatch = db.publishJobs().claimForDispatch(jobId, null, 12);
            assertNotNull(dispatch);

            db.close();
            db = Room.databaseBuilder(context, QueueTestDatabase.class, name).build();
            assertEquals("DISPATCHING", db.publishJobs().job(jobId).state);
            assertNull(db.publishJobs().claimForDispatch(jobId, null, 13));
            assertFalse(db.publishJobs().markInterrupted(jobId, "wrong-dispatch"));
            assertTrue(db.publishJobs().markInterrupted(jobId, dispatch.requestId));
            assertEquals("UNKNOWN", db.publishJobs().job(jobId).state);
            assertNull(db.publishJobs().claimForDispatch(jobId, null, 14));

            assertTrue(db.publishJobs().recordResult(jobId, PublishResult.publishedUrlPending(dispatch, "post")));
            assertFalse(db.publishJobs().recordResult(jobId, PublishResult.unknown(dispatch)));
            assertFalse(db.publishJobs().recordResult(jobId,
                    PublishResult.success(dispatch, "other-post", "https://example.test/post")));
            PublishedPostRepository posts = PublishedPostRepository.forSimulation(
                    new CommentRoomStore(db, db.channels(), db.commentSync()).posts);
            PublishedPostScope scope = new PublishedPostScope(Platform.FACEBOOK, AccountType.PAGE, "page", 2, "123456");
            String link = "https://example.test/post";
            PublishedPostInput input = new PublishedPostInput(scope, "post",
                    new PublishedPostInput.Ownership(scope, "post", "fixture-verified"), null,
                    link, null, null, 14, PublishedPostInput.Source.MO_PHONG, "fixture");
            PublishResult result = PublishResult.success(dispatch, "post", link);
            assertFalse(db.publishJobs().recordResult(jobId, result));

            SupportSQLiteDatabase sql = db.getOpenHelper().getWritableDatabase();
            sql.execSQL("CREATE TRIGGER fail_completion BEFORE UPDATE ON publish_jobs "
                    + "WHEN NEW.state = 'SUCCESS' BEGIN SELECT RAISE(ABORT, 'fixture'); END");
            QueueTestDatabase current = db;
            assertThrows(android.database.sqlite.SQLiteException.class,
                    () -> current.publishJobs().complete(jobId, result, input, posts));
            assertEquals(PublishedPostRepository.Status.MISSING, posts.lookupByExternalId(scope, "post").status);
            assertEquals("PUBLISHED_URL_PENDING", db.publishJobs().job(jobId).state);
            sql.execSQL("DROP TRIGGER fail_completion");

            String localId = db.publishJobs().complete(jobId, result, input, posts);
            assertNotNull(localId);
            assertEquals("SUCCESS", db.publishJobs().job(jobId).state);
            assertEquals(link, db.publishJobs().job(jobId).permalink);
            assertEquals(localId, db.publishJobs().job(jobId).localPostId);
            assertEquals(localId, posts.lookupByExternalId(scope, "post").post.id);
        } finally {
            db.close();
            context.deleteDatabase(name);
        }
    }

    @Test public void staleRevisionAndUnapprovedVersionRejectAdmission() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        QueueTestDatabase db = Room.inMemoryDatabaseBuilder(context, QueueTestDatabase.class).build();
        try {
            seed(db);
            PublishJobDao.Admission stale = db.publishJobs().admit(request("stale", 1), 10);
            assertEquals(CONNECTION_CHANGED, stale.decision);
            assertNull(stale.jobId);
            PublishJobDao.Admission approved = db.publishJobs().admit(request("approved", 2), 10);
            assertEquals(CREATED, approved.decision);
            db.getOpenHelper().getWritableDatabase().execSQL("UPDATE brief_targets SET approvedVersionId = NULL");
            assertNull(db.publishJobs().claimForDispatch(approved.jobId, null, 11));
            PublishJobDao.Admission unapproved = db.publishJobs().admit(request("unapproved", 2), 10);
            assertEquals(APPROVAL_REQUIRED, unapproved.decision);
            assertNull(unapproved.jobId);
        } finally {
            db.close();
        }
    }

    @Test public void instagramRequiresContainerAndRejectsResultsForRetiredConnection() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        QueueTestDatabase db = Room.inMemoryDatabaseBuilder(context, QueueTestDatabase.class).build();
        try {
            seed(db);
            SupportSQLiteDatabase sql = db.getOpenHelper().getWritableDatabase();
            sql.execSQL("UPDATE channels SET platform = 'INSTAGRAM', accountType = 'PROFESSIONAL'");
            sql.execSQL("UPDATE brief_targets SET platform = 'INSTAGRAM'");
            String jobId = db.publishJobs().admit(request("instagram", 2), 10).jobId;
            assertNull(db.publishJobs().claimForDispatch(jobId, null, 11));
            PublishRequest dispatch = db.publishJobs().claimForDispatch(jobId, "123456", 11);
            assertNotNull(dispatch);
            assertEquals("123456", db.publishJobs().job(jobId).containerId);

            sql.execSQL("UPDATE channels SET status = 'DISCONNECTED'");
            assertFalse(db.publishJobs().recordResult(jobId, PublishResult.publishedUrlPending(dispatch, "post")));
            assertNull(db.publishJobs().job(jobId).postId);
        } finally {
            db.close();
        }
    }

    private static PublishRequest request(String id, long revision) {
        return new PublishRequest(id, "page", revision, "version");
    }

    private static void seed(QueueTestDatabase db) {
        SupportSQLiteDatabase sql = db.getOpenHelper().getWritableDatabase();
        sql.execSQL("INSERT INTO channels (channelId,platform,accountType,externalAccountId,displayName,"
                + "status,sessionId,tokenType,scopesJson,capabilitiesJson,connectionRevision,selected,"
                + "credentialRef,credentialRevision) VALUES "
                + "('page','FACEBOOK','PAGE','123456','Page','CONNECTED','session','bearer','[]','[]',2,1,'ref','rev')");
        sql.execSQL("INSERT INTO briefs (briefId,topic,goal,audience,tone,contentLanguage,createdAt,updatedAt) "
                + "VALUES ('brief','topic','goal','audience','tone','vi',1,1)");
        sql.execSQL("INSERT INTO brief_targets (briefId,channelId,platform,currentVersionId,approvedVersionId) "
                + "VALUES ('brief','page','FACEBOOK','version','version')");
        sql.execSQL("INSERT INTO content_versions (versionId,briefId,channelId,text,briefUpdatedAt,createdAt) "
                + "VALUES ('version','brief','page','Approved caption',1,1)");
    }
}
