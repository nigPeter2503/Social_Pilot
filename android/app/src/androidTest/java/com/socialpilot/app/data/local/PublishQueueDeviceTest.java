package com.socialpilot.app.data.local;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.domain.contract.social.PublishRequest;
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
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public final class PublishQueueDeviceTest {
    @Database(entities = {BriefEntity.class, BriefTargetEntity.class, ContentVersionEntity.class,
            ChannelEntity.class, PublishJobEntity.class, PublishRequestKeyEntity.class},
            version = 1, exportSchema = false)
    public abstract static class QueueTestDatabase extends RoomDatabase {
        public abstract PublishJobDao publishJobs();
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
            assertTrue(db.publishJobs().claimForDispatch(jobId, 12));

            db.close();
            db = Room.databaseBuilder(context, QueueTestDatabase.class, name).build();
            assertEquals("DISPATCHING", db.publishJobs().job(jobId).state);
            assertFalse(db.publishJobs().claimForDispatch(jobId, 13));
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
            assertFalse(db.publishJobs().claimForDispatch(approved.jobId, 11));
            PublishJobDao.Admission unapproved = db.publishJobs().admit(request("unapproved", 2), 10);
            assertEquals(APPROVAL_REQUIRED, unapproved.decision);
            assertNull(unapproved.jobId);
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
                + "status,sessionId,tokenType,scopesJson,capabilitiesJson,connectionRevision,selected,credentialRef) "
                + "VALUES ('page','FACEBOOK','PAGE','123456','Page','CONNECTED','session','bearer','[]','[]',2,1,'ref')");
        sql.execSQL("INSERT INTO briefs (briefId,topic,goal,audience,tone,contentLanguage,createdAt,updatedAt) "
                + "VALUES ('brief','topic','goal','audience','tone','vi',1,1)");
        sql.execSQL("INSERT INTO brief_targets (briefId,channelId,platform,currentVersionId,approvedVersionId) "
                + "VALUES ('brief','page','FACEBOOK','version','version')");
        sql.execSQL("INSERT INTO content_versions (versionId,briefId,channelId,text,briefUpdatedAt,createdAt) "
                + "VALUES ('version','brief','page','Approved caption',1,1)");
    }
}
