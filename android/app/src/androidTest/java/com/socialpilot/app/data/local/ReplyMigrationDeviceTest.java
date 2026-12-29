package com.socialpilot.app.data.local;

import static org.junit.Assert.*;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import androidx.room.migration.Migration;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.UUID;
import org.junit.Rule;
import org.junit.Test;

/** Export validation plus real production builder, never candidate schema helpers. */
public final class ReplyMigrationDeviceTest {
    @Rule public final MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), AppDatabase.class);
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static final Migration[] CHAIN = {AppDatabase.MIGRATION_1_2,AppDatabase.MIGRATION_2_3,
            AppDatabase.MIGRATION_3_4,AppDatabase.MIGRATION_4_5,AppDatabase.MIGRATION_5_6,
            AppDatabase.MIGRATION_6_7,AppDatabase.MIGRATION_7_8,AppDatabase.MIGRATION_8_9,
            AppDatabase.MIGRATION_9_10,AppDatabase.MIGRATION_10_11,AppDatabase.MIGRATION_11_12};

    @Test public void allSupportedVersionsValidateAndReopenThroughProductionChain() throws Exception {
        for (int from=1;from<=11;from++) {
            for (boolean validateExport : new boolean[]{true,false}) {
                String name="reply-upgrade-"+from+"-"+UUID.randomUUID()+".db";
                try {
                    var old=helper.createDatabase(name,from);
                    old.execSQL("INSERT INTO drafts(id,topic,createdAt) VALUES(97,'legacy',1234)");
                    old.close();
                    if (validateExport) helper.runMigrationsAndValidate(name,12,true,CHAIN).close();
                    var room=AppDatabase.open(context,name);
                    try {
                        var db=room.getOpenHelper().getWritableDatabase();
                        assertEquals(AppDatabase.VERSION,db.getVersion());
                        assertEquals(1,scalar(db,"SELECT COUNT(*) FROM drafts WHERE id=97 AND topic='legacy' AND createdAt=1234"));
                        exerciseReplyConstraints(db);
                        integrity(db);
                    } finally { room.close(); }
                    var reopened=AppDatabase.open(context,name);
                    try {
                        var db=reopened.getOpenHelper().getWritableDatabase();
                        assertEquals(1,scalar(db,"SELECT COUNT(*) FROM reply_drafts"));
                        assertEquals(1,scalar(db,"SELECT COUNT(*) FROM reply_cleanup_pending WHERE firstDisconnectUtcMs IS NULL"));
                        assertThrows(RuntimeException.class,()->db.execSQL("UPDATE reply_claims SET state='WRONG'"));
                        integrity(db);
                    } finally { reopened.close(); }
                } finally { context.deleteDatabase(name); }
            }
        }
    }

    @Test public void freshProductionHasSameConstraintsAndDurableReplyRows() {
        String name="reply-fresh-"+UUID.randomUUID()+".db";
        try {
            var room=AppDatabase.open(context,name);
            try {
                var db=room.getOpenHelper().getWritableDatabase();
                exerciseReplyConstraints(db);
                integrity(db);
            } finally { room.close(); }
            var reopened=AppDatabase.open(context,name);
            try {
                var db=reopened.getOpenHelper().getWritableDatabase();
                assertEquals(1,scalar(db,"SELECT COUNT(*) FROM reply_claims"));
                assertThrows(RuntimeException.class,()->db.execSQL("UPDATE quota_buckets SET reserved=-1"));
            } finally { reopened.close(); }
        } finally { context.deleteDatabase(name); }
    }

    @Test public void migrationFailureRollsBackNewTablesAndPreservesV11Data() throws Exception {
        String name="reply-rollback-"+UUID.randomUUID()+".db";
        try {
            var old=helper.createDatabase(name,11);
            old.execSQL("INSERT INTO drafts(id,topic,createdAt) VALUES(97,'legacy',1234)");
            old.execSQL("CREATE TABLE quota_buckets(collision TEXT)");
            old.close();
            var room=AppDatabase.open(context,name);
            try {
                assertThrows(RuntimeException.class,()->room.getOpenHelper().getWritableDatabase());
            } finally { room.close(); }
            try (var raw=SQLiteDatabase.openDatabase(context.getDatabasePath(name).getPath(),null,SQLiteDatabase.OPEN_READWRITE)) {
                assertEquals(11,raw.getVersion());
                try (var rows=raw.rawQuery("SELECT topic FROM drafts WHERE id=97",null)) {
                    assertTrue(rows.moveToFirst()); assertEquals("legacy",rows.getString(0));
                }
                try (var rows=raw.rawQuery("SELECT name FROM sqlite_master WHERE name='reply_drafts'",null)) {
                    assertFalse(rows.moveToFirst());
                }
            }
        } finally { context.deleteDatabase(name); }
    }

    private static void exerciseReplyConstraints(SupportSQLiteDatabase db) {
        assertEquals(0,scalar(db,"SELECT COUNT(*) FROM trusted_utc"));
        db.execSQL("INSERT INTO trusted_utc VALUES(1,1000,2000,12,NULL)");
        assertThrows(RuntimeException.class,()->db.execSQL("INSERT INTO trusted_utc VALUES(2,1,1,1,NULL)"));
        assertThrows(RuntimeException.class,()->db.execSQL("INSERT INTO trusted_utc VALUES(1,1,1,1,NULL)"));
        for(String column:new String[]{"utcMs","elapsedRealtimeMs","rttMs","bootCount"})
            assertThrows(RuntimeException.class,()->db.execSQL("UPDATE trusted_utc SET "+column+"=-1 WHERE id=1"));
        db.execSQL("INSERT INTO reply_drafts VALUES('d','a',1,'{}',1,1,'private')");
        db.execSQL("INSERT INTO reply_approvals VALUES('d',1,1,'private','h','{}')");
        db.execSQL("INSERT INTO reply_attempts VALUES('a','key','target','d',1,1,1,'h','RESERVED')");
        db.execSQL("INSERT INTO reply_attempt_payload VALUES('a','d',1)");
        db.execSQL("INSERT INTO reply_claims VALUES('key','target','a',1,'RESERVED')");
        db.execSQL("INSERT INTO quota_buckets VALUES('qa','FACEBOOK','PAGE','owner','2026-12-27','Asia/Ho_Chi_Minh',0,1)");
        db.execSQL("INSERT INTO quota_reservations VALUES('a','qa','FACEBOOK','PAGE','owner','2026-12-27','Asia/Ho_Chi_Minh','RESERVED')");
        db.execSQL("INSERT INTO reply_cleanup_pending VALUES('a',1,NULL,'INVALIDATED')");
        db.execSQL("INSERT INTO reply_cleanup_attempts VALUES('a',1,'a','key')");
        assertThrows(RuntimeException.class,()->db.execSQL("INSERT INTO reply_attempt_payload VALUES('absent','d',1)"));
        assertThrows(RuntimeException.class,()->db.execSQL("INSERT INTO reply_attempts VALUES('duplicate','other','other','d',1,1,1,'h','RESERVED')"));
        assertThrows(RuntimeException.class,()->db.execSQL("UPDATE reply_attempts SET state='WRONG'"));
        assertThrows(RuntimeException.class,()->db.execSQL("UPDATE reply_claims SET casVersion=0"));
        assertThrows(RuntimeException.class,()->db.execSQL("UPDATE quota_reservations SET state='WRONG'"));
        assertThrows(RuntimeException.class,()->db.execSQL("UPDATE quota_buckets SET reserved=-1"));
        assertThrows(RuntimeException.class,()->db.execSQL("INSERT INTO retired_reply_markers VALUES('key','RESERVED',0)"));
        assertThrows(RuntimeException.class,()->db.execSQL("UPDATE reply_cleanup_pending SET firstDisconnectUtcMs=-1"));
        assertThrows(RuntimeException.class,()->db.execSQL("INSERT INTO reply_cleanup_attempts VALUES('absent',1,'a','key')"));
        db.execSQL("DELETE FROM reply_drafts");
        assertEquals(0,scalar(db,"SELECT COUNT(*) FROM reply_attempt_payload"));
        assertEquals(1,scalar(db,"SELECT COUNT(*) FROM reply_cleanup_attempts"));
        // Restore a draft to prove reopen persistence independently of the retained claim.
        db.execSQL("INSERT INTO reply_drafts VALUES('next','b',2,'{}',1,1,'keep B')");
    }

    private static long scalar(SupportSQLiteDatabase db,String sql) {
        try (var row=db.query(sql)) { assertTrue(row.moveToFirst()); return row.getLong(0); }
    }
    private static void integrity(SupportSQLiteDatabase db) {
        try (var rows=db.query("PRAGMA foreign_key_check")) { assertFalse(rows.moveToFirst()); }
        try (var rows=db.query("PRAGMA integrity_check")) { assertTrue(rows.moveToFirst()); assertEquals("ok",rows.getString(0)); }
    }
}
