package com.socialpilot.app.data.local;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import androidx.room.Room;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.ai.image.ImageStore;
import com.socialpilot.app.data.repository.EditorHistoryRepository;
import com.socialpilot.app.domain.contract.social.ConnectionLifecycle.Scope;
import com.socialpilot.app.domain.editor.ContentVersion;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class EditorPersistenceInstrumentedTest {
    @Rule public final MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), AppDatabase.class);

    @Test public void editingApprovedVersionInvalidatesOnlyItsChannel() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase database = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
        try {
            seedBrief(database);
            EditorDao editor = database.editor();
            editor.saveVersion(version("fb-v1", "fb", null, "Facebook text"), null, 100);
            editor.saveVersion(version("li-v1", "li", null, "LinkedIn text"), null, 100);
            editor.approve("brief-1", "fb", "fb-v1", 101);
            editor.approve("brief-1", "li", "li-v1", 101);

            editor.saveVersion(version("fb-v2", "fb", "fb-v1", "Edited text"), "fb-v1", 100);
            assertNull(editor.link("brief-1", "fb").approvedVersionId);
            assertEquals("li-v1", editor.requireEnqueueable("brief-1", "li", "li-v1").versionId);
            assertThrows(IllegalStateException.class,
                    () -> editor.requireEnqueueable("brief-1", "fb", "fb-v1"));
            assertThrows(IllegalStateException.class,
                    () -> editor.requireEnqueueable("brief-1", "fb", "fb-v2"));
            assertEquals(1, editor.approvalCount("fb-v1"));
            assertEquals(Collections.singletonList("fb-v1"), editor.approvedHistory("brief-1", "fb"));
            assertEquals(Collections.singletonList("li-v1"), editor.approvedHistory("brief-1", "li"));
            editor.approve("brief-1", "fb", "fb-v2", 102);
            assertEquals("fb-v2", editor.requireEnqueueable("brief-1", "fb", "fb-v2").versionId);
        } finally {
            database.close();
        }
    }

    @Test public void assignInitialTargetsChecksRevisionAndPreservesTheOfflineBrief() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase database = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
        try {
            BriefDao dao = database.briefs();
            dao.insert(new BriefEntity("offline", null, "Topic", "Goal", "Audience", "Tone", "vi", 100, 100),
                    Collections.singletonList(new BriefSourceEntity("source", "offline", "TEXT", "Notes", 0)),
                    Collections.emptyList());
            ChannelEntity channel = new ChannelEntity();
            channel.channelId = "fb";
            channel.platform = "FACEBOOK";
            channel.accountType = "PAGE";
            channel.externalAccountId = "page-1";
            channel.displayName = "Page";
            channel.status = "CONNECTED";
            channel.connectionRevision = 2;
            database.channels().save(channel);
            var targets = Collections.singletonList(new BriefTargetEntity("offline", "fb", "FACEBOOK"));
            var retired = Collections.singletonList(new Scope("FACEBOOK", "fb", 1));
            var current = Collections.singletonList(new Scope("FACEBOOK", "fb", 2));
            assertThrows(IllegalStateException.class, () -> dao.assignInitialTargets("offline", 100, targets, retired));
            assertEquals(0, dao.targets("offline").size());
            assertEquals(100, dao.get("offline").updatedAt);

            dao.assignInitialTargets("offline", 100, targets, current);
            long revision = dao.get("offline").updatedAt;
            assertThrows(IllegalStateException.class, () -> dao.assignInitialTargets("offline", revision, targets, current));
            assertEquals(1, dao.countByTopic("Topic"));
            assertEquals("fb", dao.targets("offline").get(0).channelId);
            assertEquals("Notes", dao.sources("offline").get(0).value);
            assertEquals(100, dao.get("offline").createdAt);
        } finally {
            database.close();
        }
    }

    @Test public void staleCallbackAndWrongChannelCannotReplaceApproval() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase database = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
        try {
            seedBrief(database);
            EditorDao editor = database.editor();
            editor.saveVersion(version("fb-v1", "fb", null, "First"), null, 100);
            editor.saveVersion(version("fb-v2", "fb", "fb-v1", "Current"), "fb-v1", 100);
            editor.approve("brief-1", "fb", "fb-v2", 101);
            assertThrows(IllegalStateException.class,
                    () -> editor.saveVersion(version("fb-late", "fb", "fb-v1", "Late"),
                            "fb-v1", 100));
            assertThrows(IllegalArgumentException.class,
                    () -> editor.approve("brief-1", "li", "fb-v2", 102));
            assertThrows(IllegalStateException.class,
                    () -> editor.saveVersion(version("fb-old-brief", "fb", "fb-v2", "Late"),
                            "fb-v2", 99));
            assertNull(editor.version("fb-late"));
            assertNull(editor.version("fb-old-brief"));
            assertEquals(2, editor.history("brief-1", "fb").size());
            assertEquals("fb-v2", editor.requireEnqueueable("brief-1", "fb", "fb-v2").versionId);
        } finally {
            database.close();
        }
    }

    @Test public void aiResultFromDisconnectedOrOldConnectionCannotReplaceApproval() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase database = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
        try {
            seedBrief(database);
            ChannelEntity channel = new ChannelEntity();
            channel.channelId = "fb";
            channel.platform = "FACEBOOK";
            channel.accountType = "PAGE";
            channel.externalAccountId = "page-1";
            channel.displayName = "Page";
            channel.status = "CONNECTED";
            channel.sessionId = "session-1";
            channel.tokenType = "PAGE";
            channel.connectionRevision = 1;
            database.channels().save(channel);
            EditorDao editor = database.editor();
            editor.saveVersion(version("fb-v1", "fb", null, "Approved"), null, 100);
            editor.approve("brief-1", "fb", "fb-v1", 101);

            channel.status = "DISCONNECTED";
            database.channels().save(channel);
            assertThrows(IllegalStateException.class,
                    () -> editor.saveGeneratedVersion(version("fb-late-disconnected", "fb",
                            "fb-v1", "Late AI"), "fb-v1", 100, 1));

            channel.status = "CONNECTED";
            channel.connectionRevision = 2;
            database.channels().save(channel);
            assertThrows(IllegalStateException.class,
                    () -> editor.saveGeneratedVersion(version("fb-late-reconnect", "fb",
                            "fb-v1", "Late AI"), "fb-v1", 100, 1));
            assertNull(editor.version("fb-late-disconnected"));
            assertNull(editor.version("fb-late-reconnect"));
            assertEquals(1, editor.history("brief-1", "fb").size());
            assertEquals("fb-v1", editor.link("brief-1", "fb").currentVersionId);
            assertEquals("fb-v1", editor.link("brief-1", "fb").approvedVersionId);

            editor.saveGeneratedVersion(version("fb-v2", "fb", "fb-v1", "Current AI"),
                    "fb-v1", 100, 2);
            assertEquals("fb-v2", editor.link("brief-1", "fb").currentVersionId);
            assertNull(editor.link("brief-1", "fb").approvedVersionId);
        } finally {
            database.close();
        }
    }

    @Test public void restoreCreatesNewUnapprovedVersion() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase database = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
        try {
            seedBrief(database);
            EditorDao editor = database.editor();
            editor.saveVersion(new ContentVersion("fb-v1", "brief-1", "fb", null,
                    "Original", "image-original", 200), null, 100);
            editor.saveVersion(version("fb-v2", "fb", "fb-v1", "Edited"), "fb-v1", 100);
            editor.approve("brief-1", "fb", "fb-v2", 101);
            editor.restoreVersion("brief-1", "fb", "fb-v1", "fb-v3", "fb-v2", 100, 300);
            assertEquals("fb-v3", editor.link("brief-1", "fb").currentVersionId);
            assertEquals("Original", editor.version("fb-v3").text);
            assertEquals("image-original", editor.version("fb-v3").imageReference);
            assertEquals("fb-v1", editor.version("fb-v3").parentVersionId);
            assertNull(editor.link("brief-1", "fb").approvedVersionId);
            assertEquals(1, editor.approvalCount("fb-v2"));
            assertThrows(IllegalStateException.class,
                    () -> editor.restoreVersion("brief-1", "fb", "fb-v1", "fb-stale",
                            "fb-v2", 100, 301));
            assertNull(editor.version("fb-stale"));
            assertEquals("fb-v3", editor.link("brief-1", "fb").currentVersionId);
            assertThrows(IllegalArgumentException.class,
                    () -> editor.restoreVersion("brief-1", "li", "fb-v1", "li-bad",
                            null, 100, 301));
            assertNull(editor.version("li-bad"));
            assertThrows(IllegalStateException.class,
                    () -> editor.requireEnqueueable("brief-1", "fb", "fb-v2"));
        } finally {
            database.close();
        }
    }

    @Test public void v3MigratesLinksThenKeepsApprovalAfterReopen() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "sp036-migration.db";
        context.deleteDatabase(name);
        SupportSQLiteDatabase old = helper.createDatabase(name, 3);
        old.execSQL("INSERT INTO briefs VALUES ('brief-1', NULL, 'Topic', 'Goal', "
                + "'Audience', 'Tone', 'vi', 100, 100)");
        old.execSQL("INSERT INTO brief_targets VALUES ('brief-1', 'fb', 'FACEBOOK')");
        old.close();
        SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(name, 4, true,
                AppDatabase.MIGRATION_3_4);
        migrated.close();

        AppDatabase database = AppDatabase.open(context, name);
        try {
            assertNull(database.editor().link("brief-1", "fb").currentVersionId);
            database.editor().saveVersion(version("fb-v1", "fb", null, "Text"), null, 100);
            database.editor().approve("brief-1", "fb", "fb-v1", 101);
        } finally {
            database.close();
        }
        database = AppDatabase.open(context, name);
        try {
            assertEquals("fb-v1", database.editor()
                    .requireEnqueueable("brief-1", "fb", "fb-v1").versionId);
            assertEquals(1, database.editor().approvalCount("fb-v1"));
        } finally {
            database.close();
            context.deleteDatabase(name);
        }
    }

    @Test public void migrationFromV4KeepsPngHistoryRestorable() throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name = "sp040-v4-image.db";
        context.deleteDatabase(name);
        var imageRoot = new File(context.getCacheDir(), "sp040-migration-images");
        var images = new ImageStore(imageRoot);
        var png = new ByteArrayOutputStream();
        var bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        try {
            bitmap.eraseColor(Color.BLUE);
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, png));
        } finally {
            bitmap.recycle();
        }
        String ref = images.save(png.toByteArray()).ref;
        try {
            try (SupportSQLiteDatabase old = helper.createDatabase(name, 4)) {
                old.execSQL("INSERT INTO briefs VALUES ('brief-1', NULL, 'Topic', 'Goal', "
                        + "'Audience', 'Tone', 'vi', 100, 100)");
                old.execSQL("INSERT INTO brief_targets VALUES ('brief-1', 'fb', 'FACEBOOK', 'v2', 'v2')");
                old.execSQL("INSERT INTO content_versions VALUES "
                        + "('v1','brief-1','fb',NULL,'Original',?,100,200),"
                        + "('v2','brief-1','fb','v1','Edited',?,100,201)", new Object[]{ref, ref});
                old.execSQL("INSERT INTO version_approvals VALUES ('v2',202)");
            }
            AppDatabase migrated = AppDatabase.open(context, name);
            try {
                var history = new EditorHistoryRepository(migrated, images);
                var before = history.load("brief-1", "fb");
                assertEquals(2, before.entries().size());
                assertEquals("v2", before.approvedVersionId());
                var preview = history.loadImage(before.entries().get(0).version().imageReference);
                assertNotNull(preview);
                try {
                    assertEquals(Color.BLUE, preview.getPixel(0, 0));
                } finally {
                    preview.recycle();
                }
                assertEquals(EditorHistoryRepository.RestoreResult.RESTORED,
                        history.restore("brief-1", "fb", "v1", before.currentVersionId(), before.briefUpdatedAt()));
                var after = history.load("brief-1", "fb");
                assertEquals(3, after.entries().size());
                assertNull(after.approvedVersionId());
                assertEquals("Original", migrated.editor().version(after.currentVersionId()).text);
                assertEquals(ref, migrated.editor().version(after.currentVersionId()).imageReference);
            } finally {
                migrated.close();
            }
        } finally {
            images.delete(ref);
            context.deleteDatabase(name);
        }
    }

    private static void seedBrief(AppDatabase database) {
        database.briefs().insert(new BriefEntity("brief-1", null, "Topic", "Goal",
                "Audience", "Tone", "vi", 100, 100), Collections.emptyList(),
                Arrays.asList(new BriefTargetEntity("brief-1", "fb", "FACEBOOK"),
                        new BriefTargetEntity("brief-1", "li", "LINKEDIN")));
    }

    private static ContentVersion version(String id, String channelId, String parentId,
            String text) {
        return new ContentVersion(id, "brief-1", channelId, parentId, text, null, 200);
    }
}
