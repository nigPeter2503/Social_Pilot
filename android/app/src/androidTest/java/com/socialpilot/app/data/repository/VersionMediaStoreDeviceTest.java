package com.socialpilot.app.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.local.VersionMediaEntity;
import com.socialpilot.app.domain.editor.ContentVersion;
import com.socialpilot.app.domain.editor.VersionMedia;
import java.util.Arrays;
import java.util.Collections;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class VersionMediaStoreDeviceTest {
    private static final VersionMedia SHARED = media("shared.png", 'a');
    private static final VersionMedia OTHER = media("other.png", 'b');
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final String name = "media-" + UUID.randomUUID() + ".db";
    private AppDatabase db;
    private VersionMediaStore store;
    @Rule public final MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), AppDatabase.class);

    @Before public void open() {
        db = AppDatabase.open(context, name);
        store = new VersionMediaStore(db);
        connect("fb", "FACEBOOK", 3);
        connect("ig", "INSTAGRAM", 2);
        db.briefs().insert(new BriefEntity("brief", null, "Topic", "Goal", "Audience", "Tone", "vi", 100, 100),
                Collections.emptyList(), Arrays.asList(new BriefTargetEntity("brief", "fb", "FACEBOOK"),
                        new BriefTargetEntity("brief", "ig", "INSTAGRAM")));
    }

    @After public void close() {
        db.close();
        context.deleteDatabase(name);
    }

    @Test public void twoChannelsShareOneImageWithTheirOwnDescriptions() {
        first("fb");
        first("ig");
        store.describe("brief", "fb", "fb2", "  Quầy sách  ", SHARED, "fb1", 100, 2);
        store.describe("brief", "ig", "ig2", "Bìa sách đỏ", SHARED, "ig1", 100, 2);
        assertEquals("Quầy sách", store.find("fb2").altText);
        assertEquals("Bìa sách đỏ", store.find("ig2").altText);
        assertNull(store.find("fb1").altText);
        assertEquals(store.find("fb2").imageReference, store.find("ig2").imageReference);

        db.close();
        db = AppDatabase.open(context, name);
        store = new VersionMediaStore(db);
        assertEquals("Quầy sách", store.find("fb2").altText);
        assertEquals("fb2", db.editor().link("brief", "fb").currentVersionId);
    }

    @Test public void describingAnApprovedVersionLeavesItUntouchedAndNeedsNewApproval() {
        first("fb");
        db.editor().approve("brief", "fb", "fb1", 5);
        store.describe("brief", "fb", "fb2", "Mô tả", SHARED, "fb1", 100, 6);
        assertNull(db.editor().link("brief", "fb").approvedVersionId);
        assertEquals(0, db.editor().approvalCount("fb2"));
        assertEquals("fb1", db.editor().version("fb2").parentVersionId);
        assertEquals(db.editor().version("fb1").text, db.editor().version("fb2").text);
        assertNull(store.find("fb1").altText);
    }

    @Test public void textEditKeepsTheDescriptionAndNewImageDropsIt() {
        described();
        store.saveVersion(version("fb3", "fb", "fb2", "Sửa chữ", SHARED), null, "fb2", 100);
        assertEquals("Mô tả", store.find("fb3").altText);
        store.saveVersion(version("fb4", "fb", "fb3", "Sửa chữ", OTHER), OTHER, "fb3", 100);
        assertNull(store.find("fb4").altText);
        assertEquals(OTHER.sha256(), store.find("fb4").sha256);
        store.describe("brief", "fb", "fb5", " ", OTHER, "fb4", 100, 6);
        assertNull(store.find("fb5").altText);
    }

    @Test public void restoreCopiesTheDescriptionWithoutApproval() {
        described();
        db.editor().approve("brief", "fb", "fb2", 5);
        store.saveVersion(version("fb3", "fb", "fb2", "Ảnh khác", OTHER), OTHER, "fb2", 100);
        store.restoreVersion("brief", "fb", "fb2", "fb4", "fb3", 100, 6);
        VersionMediaEntity restored = store.find("fb4");
        assertEquals("Mô tả", restored.altText);
        assertEquals(SHARED.sha256(), restored.sha256);
        assertNull(db.editor().link("brief", "fb").approvedVersionId);
        assertEquals(0, db.editor().approvalCount("fb4"));
    }

    @Test public void staleSuggestionsCreateNoVersion() {
        described();
        // Older current version, changed brief, retired connection and a disconnected channel.
        assertThrows(RuntimeException.class, () -> suggest("fb1", 100, 3));
        assertThrows(RuntimeException.class, () -> suggest("fb2", 99, 3));
        assertThrows(RuntimeException.class, () -> suggest("fb2", 100, 2));
        ChannelEntity row = db.channels().find("fb");
        row.status = "DISCONNECTED";
        db.channels().save(row);
        assertThrows(RuntimeException.class, () -> suggest("fb2", 100, 3));
        assertUnchanged();
        row.status = "CONNECTED";
        db.channels().save(row);
        suggest("fb2", 100, 3);
        assertEquals("Gợi ý", store.find("late").altText);
    }

    @Test public void wrongImageFactsRollBackTheWholeVersion() {
        described();
        assertThrows(IllegalArgumentException.class,
                () -> store.describe("brief", "fb", "late", "x", OTHER, "fb2", 100, 6));
        assertThrows(IllegalStateException.class, () -> store.describe("brief", "fb", "late", "x",
                media("shared.png", 'c'), "fb2", 100, 6));
        assertThrows(IllegalArgumentException.class,
                () -> store.describe("brief", "ig", "late", "x", SHARED, "fb2", 100, 6));
        assertUnchanged();
    }

    @Test public void oldVersionWithoutFactsStaysReadableAndIsNeverGuessed() {
        db.editor().saveVersion(version("fb1", "fb", null, "Bản cũ", SHARED), null, 100);
        assertNull(store.find("fb1"));
        store.saveVersion(version("fb2", "fb", "fb1", "Sửa chữ", SHARED), null, "fb1", 100);
        assertNull(store.find("fb2"));
        assertThrows(IllegalArgumentException.class,
                () -> store.describe("brief", "fb", "late", "Mô tả", null, "fb2", 100, 6));
        assertNull(db.editor().version("late"));
        store.describe("brief", "fb", "fb3", "Mô tả", SHARED, "fb2", 100, 6);
        assertEquals("Mô tả", store.find("fb3").altText);
    }

    @Test public void upgradeFrom10KeepsVersionsAndAddsNoGuessedRows() throws Exception {
        String old = "media-v10-" + UUID.randomUUID() + ".db";
        try {
            try (SupportSQLiteDatabase sql = helper.createDatabase(old, 10)) {
                sql.execSQL("INSERT INTO briefs VALUES('b',NULL,'t','g','a','tone','vi',1,1)");
                sql.execSQL("INSERT INTO brief_targets(briefId,channelId,platform,currentVersionId,approvedVersionId) "
                        + "VALUES('b','fb','FACEBOOK','v','v')");
                sql.execSQL("INSERT INTO content_versions VALUES('v','b','fb',NULL,'text','old.png',1,1)");
                sql.execSQL("INSERT INTO version_approvals VALUES('v',2)");
                sql.execSQL("INSERT INTO agent_retired VALUES('fb',4,NULL)");
            }
            AppDatabase upgraded = AppDatabase.open(context, old);
            try {
                SupportSQLiteDatabase sql = upgraded.getOpenHelper().getWritableDatabase();
                assertEquals(AppDatabase.VERSION, sql.getVersion());
                assertNull(upgraded.versionMedia().find("v"));
                assertEquals("old.png", upgraded.editor().version("v").imageReference);
                assertEquals("v", upgraded.editor().link("b", "fb").approvedVersionId);
                assertEquals(Long.valueOf(4), upgraded.agentDao().through("fb"));
                try (var broken = sql.query("PRAGMA foreign_key_check")) { assertFalse(broken.moveToFirst()); }
                upgraded.versionMedia().insert(new VersionMediaEntity("v", "old.png", SHARED.sha256(),
                        "image/png", 1, 1, 1, null));
                sql.execSQL("DELETE FROM briefs WHERE briefId='b'");
                assertNull(upgraded.versionMedia().find("v"));
            } finally {
                upgraded.close();
            }
        } finally {
            context.deleteDatabase(old);
        }
    }

    private void first(String channel) {
        store.saveGeneratedVersion(version(channel + "1", channel, null, "Nội dung", SHARED), SHARED, null, 100,
                "fb".equals(channel) ? 3 : 2);
        assertNotNull(store.find(channel + "1"));
    }

    private void described() {
        first("fb");
        store.describe("brief", "fb", "fb2", "Mô tả", SHARED, "fb1", 100, 2);
    }

    private void suggest(String current, long brief, long revision) {
        store.describeGenerated("brief", "fb", "late", "Gợi ý", SHARED, current, brief, revision, 6);
    }

    private void assertUnchanged() {
        assertNull(db.editor().version("late"));
        assertNull(store.find("late"));
        assertEquals("fb2", db.editor().link("brief", "fb").currentVersionId);
        assertTrue(db.editor().history("brief", "fb").size() == 2);
    }

    private static ContentVersion version(String id, String channel, String parent, String text, VersionMedia image) {
        return new ContentVersion(id, "brief", channel, parent, text, image.imageReference(), 1);
    }

    private static VersionMedia media(String ref, char hash) {
        return new VersionMedia(ref, new String(new char[64]).replace('\0', hash), "image/png", 1080, 1350, 2048);
    }

    private void connect(String id, String platform, long revision) {
        ChannelEntity row = new ChannelEntity();
        row.channelId = id;
        row.platform = platform;
        row.accountType = "FACEBOOK".equals(platform) ? "PAGE" : "PROFESSIONAL";
        row.externalAccountId = "fixture-" + id;
        row.displayName = "Fixture " + id;
        row.status = "CONNECTED";
        row.connectionRevision = revision;
        db.channels().save(row);
    }
}
