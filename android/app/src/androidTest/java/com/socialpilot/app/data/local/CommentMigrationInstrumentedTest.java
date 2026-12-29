package com.socialpilot.app.data.local;

import static org.junit.Assert.*;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteConstraintException;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.Rule;
import org.junit.Test;

/** Production AppDatabase only: exported schemas, full old rows, and the real builder chain. */
public final class CommentMigrationInstrumentedTest {
    @Rule public final MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), AppDatabase.class);
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test public void upgrade1To7() throws Exception { upgrade(1); }
    @Test public void upgrade2To7() throws Exception { upgrade(2); }
    @Test public void upgrade3To7() throws Exception { upgrade(3); }
    @Test public void upgrade4To7() throws Exception { upgrade(4); }
    @Test public void upgrade5To7() throws Exception { upgrade(5); }

    private void upgrade(int from) throws Exception {
        // Validate exports first, then independently exercise migration registration without helper migration.
        for (boolean validateWithHelper : new boolean[]{true, false}) {
            String name = "sp041-upgrade-" + from + "-" + UUID.randomUUID() + ".db";
            try {
                SupportSQLiteDatabase old = helper.createDatabase(name, from);
                seed(old, from);
                if (from == 5) {
                    old.execSQL("INSERT INTO published_posts VALUES ('post-a','a','external','{}')");
                    old.execSQL("INSERT INTO comments VALUES ('FACEBOOK','a','c','post-a',7,0,NULL,'{}')");
                }
                Map<String, List<List<String>>> before = snapshot(old, from);
                old.close();
                if (validateWithHelper) {
                    SupportSQLiteDatabase migrated = helper.runMigrationsAndValidate(name, 7, true,
                            AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3,
                            AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6, AppDatabase.MIGRATION_6_7);
                    assertEquals(before, snapshot(migrated, from));
                    integrity(migrated);
                    migrated.close();
                }
                AppDatabase reopened = AppDatabase.open(context, name);
                try {
                    SupportSQLiteDatabase sql = reopened.getOpenHelper().getWritableDatabase();
                    assertEquals(AppDatabase.VERSION, sql.getVersion());
                    assertEquals(before, snapshot(sql, from));
                    integrity(sql);
                    assertEquals(from == 5 ? 1 : 0, count(sql, "published_posts"));
                    assertEquals(from == 5 ? 1 : 0, count(sql, "comments"));
                    assertEquals(0, count(sql, "comment_queries"));
                    assertEquals(0, count(sql, "comment_membership"));
                    assertEquals(0, count(sql, "publish_jobs"));
                    assertEquals(0, count(sql, "publish_request_keys"));
                    try (Cursor rows = sql.query("SELECT id, topic, createdAt FROM drafts ORDER BY createdAt DESC,id DESC")) {
                        assertEquals(3, rows.getCount());
                        assertTrue(rows.moveToNext()); assertEquals(42, rows.getLong(0));
                        assertTrue(rows.isNull(1)); assertEquals(200, rows.getLong(2));
                        assertTrue(rows.moveToNext()); assertEquals(11, rows.getLong(0));
                        assertEquals("same", rows.getString(1)); assertEquals(100, rows.getLong(2));
                        assertTrue(rows.moveToNext()); assertEquals(7, rows.getLong(0));
                        assertEquals("same", rows.getString(1)); assertEquals(100, rows.getLong(2));
                    }
                    assertEquals(51, reopened.drafts().insert(new DraftEntity("after upgrade", 400)));
                    assertNotNull(reopened.commentSync());
                    if (from >= 4) assertEquals("v-a", reopened.editor().requireEnqueueable("brief", "a", "v-a").versionId);
                } finally { reopened.close(); }
            } finally { context.deleteDatabase(name); }
        }
    }

    @Test public void freshProductionEnforcesForeignKeysUniqueIndexesAndMembershipCascade() {
        String name = "sp041-fresh-" + UUID.randomUUID() + ".db";
        AppDatabase db = AppDatabase.open(context, name);
        try {
            SupportSQLiteDatabase sql = db.getOpenHelper().getWritableDatabase();
            assertEquals(AppDatabase.VERSION, sql.getVersion());
            seed(sql, 4);
            integrity(sql);
            assertThrows(SQLiteConstraintException.class, () -> sql.execSQL(
                    "INSERT INTO published_posts VALUES ('missing','absent','external','{}')"));
            sql.execSQL("INSERT INTO published_posts VALUES ('post-a','a','external','{}')");
            sql.execSQL("INSERT INTO published_posts VALUES ('post-b','b','external','{}')");
            assertThrows(SQLiteConstraintException.class, () -> sql.execSQL(
                    "INSERT INTO published_posts VALUES ('duplicate','a','external','{}')"));
            assertThrows(SQLiteConstraintException.class, () -> sql.execSQL(
                    "INSERT INTO comments VALUES ('FACEBOOK','a','c','absent',7,0,NULL,'{}')"));
            sql.execSQL("INSERT INTO comments VALUES ('FACEBOOK','a','c','post-a',7,0,NULL,'{}')");
            assertThrows(SQLiteConstraintException.class, () -> sql.execSQL(
                    "INSERT INTO comments VALUES ('FACEBOOK','a','c','post-b',7,0,NULL,'{}')"));
            assertThrows(SQLiteConstraintException.class, () -> sql.execSQL(
                    "INSERT INTO comment_queries VALUES ('bad','absent','a',7,'{}',NULL,NULL,NULL)"));
            sql.execSQL("INSERT INTO comment_queries VALUES ('q','post-a','a',7,'{}',NULL,NULL,NULL)");
            assertThrows(SQLiteConstraintException.class, () -> sql.execSQL(
                    "INSERT INTO comment_membership VALUES ('absent','c')"));
            sql.execSQL("INSERT INTO comment_membership VALUES ('q','c')");
            assertThrows(SQLiteConstraintException.class, () -> sql.execSQL(
                    "INSERT INTO comment_membership VALUES ('q','c')"));
            sql.execSQL("DELETE FROM comment_queries WHERE fingerprint='q'");
            assertEquals(0, count(sql, "comment_membership"));
            assertEquals(1, count(sql, "comments"));
            assertEquals(2, count(sql, "published_posts"));
            integrity(sql);
        } finally { db.close(); context.deleteDatabase(name); }
    }

    private static int count(SupportSQLiteDatabase db, String table) {
        try (Cursor rows = db.query("SELECT COUNT(*) FROM " + table)) {
            assertTrue(rows.moveToFirst()); return rows.getInt(0);
        }
    }

    private static void integrity(SupportSQLiteDatabase db) {
        try (Cursor rows = db.query("PRAGMA foreign_key_check")) { assertEquals(0, rows.getCount()); }
        try (Cursor rows = db.query("PRAGMA integrity_check")) {
            assertTrue(rows.moveToFirst()); assertEquals("ok", rows.getString(0));
        }
    }

    private static Map<String, List<List<String>>> snapshot(SupportSQLiteDatabase db, int version) {
        Map<String, List<List<String>>> result = new LinkedHashMap<>();
        List<String> tables = new ArrayList<>();
        tables.add("drafts"); tables.add("sqlite_sequence");
        if (version >= 2) { tables.add("channels"); tables.add("channel_secret_cleanup"); }
        if (version >= 3) { tables.add("briefs"); tables.add("brief_sources"); tables.add("brief_targets"); }
        if (version >= 4) { tables.add("content_versions"); tables.add("version_approvals"); }
        if (version >= 5) {
            tables.add("published_posts"); tables.add("comments");
            tables.add("comment_queries"); tables.add("comment_membership");
        }
        for (String table : tables) {
            List<List<String>> values = new ArrayList<>();
            // v3 target gains nullable pointers in v4; compare exactly the source-version columns.
            String columns = table.equals("brief_targets") && version == 3 ? "briefId,channelId,platform" : "*";
            try (Cursor rows = db.query("SELECT " + columns + " FROM " + table + " ORDER BY 1")) {
                while (rows.moveToNext()) {
                    List<String> row = new ArrayList<>();
                    for (int i = 0; i < rows.getColumnCount(); i++) row.add(rows.isNull(i) ? null : rows.getString(i));
                    values.add(row);
                }
            }
            result.put(table, values);
        }
        return result;
    }

    private static void seed(SupportSQLiteDatabase db, int version) {
        db.execSQL("INSERT INTO drafts VALUES (7,'same',100),(11,'same',100),(42,NULL,200),(50,'deleted',300)");
        db.execSQL("DELETE FROM drafts WHERE id=50");
        if (version >= 2) {
            for (String id : new String[]{"a", "b"}) db.execSQL("INSERT INTO channels "
                    + "(channelId,platform,accountType,externalAccountId,displayName,status,sessionId,tokenType,"
                    + "scopesJson,capabilitiesJson,connectionRevision,selected,credentialRef,credentialRevision,"
                    + "linkedPageId,graphApiVersion,tokenExpiresAtMillis,dataAccessExpiresAtMillis,effectiveExpiresAtMillis) "
                    + "VALUES (?, 'FACEBOOK','PAGE',?,'Page','CONNECTED','session','bearer','[]','[]',7,1,"
                    + "'opaque-ref','opaque-revision',NULL,'v27.0',111,222,111)", new Object[]{id, "external-" + id});
            db.execSQL("INSERT INTO channel_secret_cleanup VALUES ('pending-ref')");
        }
        if (version >= 3) {
            db.execSQL("INSERT INTO briefs VALUES ('brief',7,'topic','goal','audience','tone','vi',10,20)");
            db.execSQL("INSERT INTO brief_sources VALUES ('source','brief','TEXT','shared',0)");
            db.execSQL("INSERT INTO brief_targets(briefId,channelId,platform) VALUES ('brief','a','FACEBOOK'),('brief','b','INSTAGRAM')");
        }
        if (version >= 4) {
            db.execSQL("INSERT INTO content_versions VALUES ('v-a','brief','a',NULL,'text','shared-image',20,30),"
                    + "('v-b','brief','b',NULL,'other text','shared-image',20,30)");
            db.execSQL("INSERT INTO version_approvals VALUES ('v-a',40),('v-b',40)");
            db.execSQL("UPDATE brief_targets SET currentVersionId='v-a',approvedVersionId='v-a' WHERE channelId='a'");
            db.execSQL("UPDATE brief_targets SET currentVersionId='v-b',approvedVersionId='v-b' WHERE channelId='b'");
        }
    }
}
