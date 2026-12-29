package com.socialpilot.app.data.local;

import android.content.Context;
import androidx.room.Room;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.PublishedPostInput;
import com.socialpilot.app.data.local.publishedpost.PublishedPostRepository;
import com.socialpilot.app.data.local.publishedpost.PublishedPostScope;
import com.socialpilot.app.domain.contract.social.AccountType;
import com.socialpilot.app.domain.contract.social.Platform;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import com.socialpilot.app.domain.contract.social.PublishResult;
import com.socialpilot.app.domain.editor.ContentVersion;
import java.util.Collections;
import java.util.UUID;
import org.junit.Test;
import org.junit.Rule;
import org.junit.runner.RunWith;

import static com.socialpilot.app.data.local.PublishJobDao.Decision.APPROVAL_REQUIRED;
import static com.socialpilot.app.data.local.PublishJobDao.Decision.CONNECTION_CHANGED;
import static com.socialpilot.app.data.local.PublishJobDao.Decision.CREATED;
import static com.socialpilot.app.data.local.PublishJobDao.Decision.EXISTING;
import static com.socialpilot.app.data.local.PublishJobDao.Decision.REQUEST_CONFLICT;
import static com.socialpilot.app.data.local.PublishJobDao.Decision.RETRY_UNAVAILABLE;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class PublishQueueDeviceTest {
    @Rule public final MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), AppDatabase.class);

    @Test public void migrationKeepsLegacyDispatchAndRelatedProductionData() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "publish-v8-" + UUID.randomUUID() + ".db";
        try {
            try (SupportSQLiteDatabase old = helper.createDatabase(name, 8)) {
                old.execSQL("INSERT INTO drafts(id,topic,createdAt) VALUES(42,'keep draft',1)");
                old.execSQL("INSERT INTO metric_definitions VALUES('definition','snapshot fixture')");
                old.execSQL("INSERT INTO analytics_projection_executions VALUES('commit','query','projection fixture')");
                old.execSQL("INSERT INTO publish_jobs(jobId, channelId, briefId, approvedVersionId, "
                        + "connectionRevision, createdAt, state, dispatchId, containerId) "
                        + "VALUES('job','ig','brief','version',2,1,'UNKNOWN','dispatch','123456')");
                old.execSQL("INSERT INTO publish_request_keys VALUES('request','job',2)");
            }
            AppDatabase upgraded = AppDatabase.open(context, name);
            try {
                PublishJobEntity job = upgraded.publishJobs().job("job");
                assertEquals("UNKNOWN", job.state);
                assertEquals("dispatch", job.dispatchId);
                assertEquals("123456", job.containerId);
                assertNull(job.preparedInstagramContainerId);
                assertEquals(0, job.instagramStepAttempts);
                assertEquals(0, job.instagramRetryAtMillis);
                SupportSQLiteDatabase sql = upgraded.getOpenHelper().getReadableDatabase();
                assertEquals(AppDatabase.VERSION, sql.getVersion());
                try (var rows = sql.query("SELECT topic, payload, "
                        + "(SELECT payload FROM analytics_projection_executions WHERE commitId='commit'), "
                        + "(SELECT jobId FROM publish_request_keys WHERE requestId='request') "
                        + "FROM drafts, metric_definitions WHERE id=42 AND definitionId='definition'")) {
                    assertTrue(rows.moveToFirst());
                    assertEquals("keep draft", rows.getString(0));
                    assertEquals("snapshot fixture", rows.getString(1));
                    assertEquals("projection fixture", rows.getString(2));
                    assertEquals("job", rows.getString(3));
                }
                try (var violations = sql.query("PRAGMA foreign_key_check")) {
                    assertFalse(violations.moveToFirst());
                }
            } finally {
                upgraded.close();
            }
        } finally {
            context.deleteDatabase(name);
        }
    }
    @Test public void restartFindsPendingPermalinkAfterSavingNewVersion() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "publish-permalink-" + UUID.randomUUID() + ".db";
        AppDatabase db = AppDatabase.open(context, name);
        try {
            seed(db);
            PublishJobDao dao = db.publishJobs();
            String jobId = dao.admit(request("first", 2), 10).jobId;
            PublishRequest dispatch = dao.claimForDispatch(jobId, null, 11);
            assertNotNull(dispatch);
            assertTrue(dao.recordResult(jobId, PublishResult.publishedUrlPending(dispatch, "post")));
            db.editor().saveVersion(new ContentVersion(
                    "v2", "brief", "page", "version", "Updated caption", null, 12), "version", 1);

            db.close();
            db = AppDatabase.open(context, name);
            dao = db.publishJobs();
            assertEquals("v2", db.editor().link("brief", "page").currentVersionId);
            assertEquals(Collections.singletonList(jobId), dao.unfinishedJobIds());
            assertEquals("post", dao.job(jobId).postId);
            assertNull(dao.claimForDispatch(jobId, null, 13));

            PublishedPostRepository posts = PublishedPostRepository.forSimulation(
                    new CommentRoomStore(db).posts);
            PublishedPostScope scope = new PublishedPostScope(Platform.FACEBOOK, AccountType.PAGE, "page", 2, "123456");
            String link = "https://example.test/post";
            PublishedPostInput verified = new PublishedPostInput(scope, "post",
                    new PublishedPostInput.Ownership(scope, "post", "fixture-verified"), null,
                    link, null, null, 14, PublishedPostInput.Source.MO_PHONG, "fixture");
            PublishResult result = PublishResult.success(dispatch, "post", link);
            SupportSQLiteDatabase sql = db.getOpenHelper().getWritableDatabase();
            sql.execSQL("UPDATE channels SET connectionRevision = 3");
            assertNull(dao.complete(jobId, result, verified, posts));
            assertEquals("post", dao.job(jobId).postId);
            assertEquals("PUBLISHED_URL_PENDING", dao.job(jobId).state);

            sql.execSQL("UPDATE channels SET connectionRevision = 2");
            String localId = dao.complete(jobId, result, verified, posts);
            assertNotNull(localId);
            assertEquals("SUCCESS", dao.job(jobId).state);
            assertEquals(link, dao.job(jobId).permalink);
            assertEquals(localId, posts.lookupByExternalId(scope, "post").post.id);
            assertTrue(dao.unfinishedJobIds().isEmpty());
        } finally {
            db.close();
            context.deleteDatabase(name);
        }
    }

    @Test public void explicitRetryReplacesUnsentJobAndSurvivesReopening() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "publish-retry-" + UUID.randomUUID() + ".db";
        AppDatabase db = AppDatabase.open(context, name);
        try {
            seed(db);
            PublishJobDao dao = db.publishJobs();
            String oldId = dao.admit(request("first", 2), 10).jobId;
            dao.rejectBeforeSend(oldId, "NETWORK_ERROR");
            assertTrue(dao.job(oldId).canRetryBeforeDispatch());
            assertEquals(oldId, dao.admit(request("ordinary", 2), 11).jobId);

            PublishJobDao.Admission retry = dao.retryBeforeDispatch(request("retry", 2), 12, oldId);
            assertEquals(CREATED, retry.decision);
            assertNull(dao.job(oldId));
            assertEquals(RETRY_UNAVAILABLE, dao.retryBeforeDispatch(request("double", 2), 13, oldId).decision);
            assertEquals(retry.jobId, dao.retryBeforeDispatch(request("retry", 2), 13, oldId).jobId);
            assertEquals(retry.jobId, dao.admit(request("first", 2), 13).jobId);
            assertEquals(REQUEST_CONFLICT, dao.admit(request("first", 3), 13).decision);

            db.close();
            db = AppDatabase.open(context, name);
            dao = db.publishJobs();
            assertEquals(Collections.singletonList(retry.jobId), dao.unfinishedJobIds());
            dao.rejectBeforeSend(oldId, "NETWORK_ERROR");
            assertNull(dao.claimForDispatch(oldId, null, 14));
            assertNotNull(dao.claimForDispatch(retry.jobId, null, 14));
            assertNull(dao.claimForDispatch(retry.jobId, null, 14));
        } finally {
            db.close();
            context.deleteDatabase(name);
        }
    }

    @Test public void reconnectRequiresNewAdmissionAndCurrentApproval() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
        try {
            seed(db);
            PublishJobDao dao = db.publishJobs();
            String oldId = dao.admit(request("first", 2), 10).jobId;
            dao.rejectBeforeSend(oldId, "PERMISSION_REQUIRED");
            SupportSQLiteDatabase sql = db.getOpenHelper().getWritableDatabase();
            sql.execSQL("UPDATE channels SET connectionRevision = 3");
            assertEquals(RETRY_UNAVAILABLE, dao.retryBeforeDispatch(request("retry", 3), 11, oldId).decision);
            sql.execSQL("UPDATE brief_targets SET approvedVersionId = NULL");
            assertEquals(APPROVAL_REQUIRED, dao.admit(request("new", 3), 12).decision);
            sql.execSQL("UPDATE brief_targets SET approvedVersionId = 'version'");
            PublishJobDao.Admission fresh = dao.admit(request("new", 3), 13);
            assertEquals(CREATED, fresh.decision);
            assertNull(dao.job(oldId));
            assertEquals(3, dao.job(fresh.jobId).connectionRevision);
            assertEquals(3, dao.claimForDispatch(fresh.jobId, null, 14).connectionRevision);
        } finally {
            db.close();
        }
    }

    @Test public void reconnectPreservesLockForRejectedDispatchAndKnownOrUncertainResults() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        for (String state : new String[]{"DISPATCHING", "REJECTED", "UNKNOWN", "PUBLISHED_URL_PENDING", "SUCCESS"}) {
            AppDatabase db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
            try {
                seed(db);
                PublishJobDao dao = db.publishJobs();
                String oldId = dao.admit(request("first", 2), 10).jobId;
                assertNotNull(dao.claimForDispatch(oldId, null, 11));
                SupportSQLiteDatabase sql = db.getOpenHelper().getWritableDatabase();
                sql.execSQL("UPDATE publish_jobs SET state = ?, errorCode = 'NETWORK_ERROR', postId = ?",
                        new Object[]{state, "SUCCESS".equals(state) || "PUBLISHED_URL_PENDING".equals(state) ? "post" : null});
                assertFalse(dao.job(oldId).canRetryBeforeDispatch());
                assertEquals(RETRY_UNAVAILABLE, dao.retryBeforeDispatch(request("retry", 2), 12, oldId).decision);
                sql.execSQL("UPDATE channels SET connectionRevision = 3");
                PublishJobDao.Admission admission = dao.admit(request("new", 3), 13);
                assertEquals(EXISTING, admission.decision);
                assertEquals(oldId, admission.jobId);
                assertEquals(state, dao.job(oldId).state);
                assertNull(dao.claimForDispatch(oldId, null, 14));
            } finally {
                db.close();
            }
        }
    }

    @Test public void approvedVersionReturnsTheSamePersistedJobAfterReopening() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "publish-queue-" + UUID.randomUUID() + ".db";
        AppDatabase db = AppDatabase.open(context, name);
        try {
            seed(db);
            PublishJobDao.Admission first = db.publishJobs().admit(request("first", 2), 10);
            assertEquals(CREATED, first.decision);
            String jobId = first.jobId;
            assertEquals(jobId, db.publishJobs().admit(request("double-tap", 2), 11).jobId);

            db.close();
            db = AppDatabase.open(context, name);
            assertEquals(EXISTING, db.publishJobs().admit(request("double-tap", 2), 12).decision);
            assertEquals(REQUEST_CONFLICT, db.publishJobs().admit(request("double-tap", 3), 12).decision);
            assertEquals(jobId, db.publishJobs().admit(request("new-id", 2), 12).jobId);
            assertEquals("version", db.publishJobs().job(jobId).approvedVersionId);
            PublishRequest dispatch = db.publishJobs().claimForDispatch(jobId, null, 12);
            assertNotNull(dispatch);

            db.close();
            db = AppDatabase.open(context, name);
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
                    new CommentRoomStore(db).posts);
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
            AppDatabase current = db;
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
        AppDatabase db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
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
        AppDatabase db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
        try {
            seed(db);
            SupportSQLiteDatabase sql = db.getOpenHelper().getWritableDatabase();
            sql.execSQL("UPDATE channels SET platform = 'INSTAGRAM', accountType = 'PROFESSIONAL'");
            sql.execSQL("UPDATE brief_targets SET platform = 'INSTAGRAM'");
            String jobId = db.publishJobs().admit(request("instagram", 2), 10).jobId;
            assertNull(db.publishJobs().claimForDispatch(jobId, null, 11));
            assertNull(db.publishJobs().claimForDispatch(jobId, "123456", 11));
            assertTrue(db.publishJobs().prepareInstagramDispatch(jobId, "123456", 11));
            assertFalse(db.publishJobs().prepareInstagramDispatch(jobId, "123457", 11));
            assertNull(db.publishJobs().job(jobId).dispatchId);
            assertNull(db.publishJobs().claimForDispatch(jobId, "123457", 11));
            PublishRequest dispatch = db.publishJobs().claimForDispatch(jobId, "123456", 11);
            assertNotNull(dispatch);
            assertEquals("123456", db.publishJobs().job(jobId).containerId);
            assertNull(db.publishJobs().job(jobId).preparedInstagramContainerId);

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

    private static void seed(AppDatabase db) {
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
