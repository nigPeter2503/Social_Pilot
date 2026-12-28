package com.socialpilot.app.data.local.reply;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.google.gson.Gson;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.SecretKey;

/** One instance per database, shared by manual send, auto send and retirement.
 * Provision a dedicated stable key outside this class. Never replace a missing key on lookup. */
public final class ReplyBinding {
    public static final String ZONE = "Asia/Ho_Chi_Minh";
    public static final String MARKERS = "CREATE TABLE retired_reply_markers("
            + "actionKey TEXT NOT NULL PRIMARY KEY,state TEXT NOT NULL "
            + "CHECK(state IN ('REVOKED','UNKNOWN','SUCCESS')),"
            + "disconnectedAtMs INTEGER NOT NULL CHECK(disconnectedAtMs>=0))";

    public final Object scopeLock = new Object();
    private final SupportSQLiteDatabase db;
    private final SecretKey key;

    public ReplyBinding(SupportSQLiteDatabase db, SecretKey key) {
        this.db = Objects.requireNonNull(db);
        this.key = Objects.requireNonNull(key);
    }

    public record Keys(String actionKey, String targetKey) {}

    /** Target remains stable across reconnects and changes to the post/thread mapping. */
    public Keys protect(String canonicalAction, String namespace, String platform,
                        String type, String accountId, String commentId) {
        return keys(key, canonicalAction, namespace, platform, type, accountId, commentId);
    }

    static Keys keys(SecretKey key, String action, String namespace, String platform,
                     String type, String accountId, String commentId) {
        for (String part : Arrays.asList(action, namespace, platform, type, accountId, commentId)) {
            if (part == null || part.trim().isEmpty()) throw new IllegalArgumentException("Missing identity");
        }
        String target = new Gson().toJson(Arrays.asList("reply-target/1", namespace, platform,
                type, accountId, commentId));
        return new Keys(tag(key, action), tag(key, target));
    }

    private static String tag(SecretKey key, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return okio.ByteString.of(mac.doFinal(value.getBytes(StandardCharsets.UTF_8))).hex();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Reply key unavailable", e);
        }
    }

    /** Both participants must use this database. Never run transport inside this transaction. */
    public void atomic(Runnable changes) {
        synchronized (scopeLock) {
            db.beginTransaction();
            try {
                changes.run();
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        }
    }

    /** Capture after invalidation, before purging the corresponding claim. */
    public void remember(String actionKey, long disconnectedAtMs) {
        if (!Thread.holdsLock(scopeLock) || !db.inTransaction() || disconnectedAtMs < 0)
            throw new IllegalStateException("Retirement transaction required");
        db.execSQL("INSERT OR IGNORE INTO retired_reply_markers "
                + "SELECT actionKey,state,? FROM reply_claims WHERE actionKey=? "
                + "AND state IN ('REVOKED','UNKNOWN','SUCCESS')",
                new Object[]{disconnectedAtMs, actionKey});
        try (var row = db.query("SELECT 1 FROM retired_reply_markers m "
                + "JOIN reply_claims c ON m.actionKey=c.actionKey AND m.state=c.state "
                + "WHERE m.actionKey=? AND m.disconnectedAtMs<=?",
                new Object[]{actionKey, disconnectedAtMs})) {
            if (!row.moveToFirst()) throw new IllegalStateException("Missing terminal claim");
        }
    }

    static long cutoff(Instant trustedNow) {
        return Objects.requireNonNull(trustedNow).minusSeconds(30L * 86400).toEpochMilli();
    }

    /** Missing markers never authorize a retry. */
    public void prune(Instant trustedNow) {
        long through = cutoff(trustedNow);
        atomic(() -> db.execSQL("DELETE FROM retired_reply_markers WHERE disconnectedAtMs<=?",
                new Object[]{through}));
    }
}
