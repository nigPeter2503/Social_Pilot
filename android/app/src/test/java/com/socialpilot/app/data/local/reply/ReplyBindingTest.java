package com.socialpilot.app.data.local.reply;

import static org.junit.Assert.*;
import androidx.sqlite.db.SupportSQLiteDatabase;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;

public class ReplyBindingTest {
    private final SecretKeySpec key = new SecretKeySpec(new byte[32], "HmacSHA256");
    private final List<String> calls = new ArrayList<>();
    private final ReplyBinding binding = new ReplyBinding((SupportSQLiteDatabase)
            Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{SupportSQLiteDatabase.class},
                    (proxy, method, args) -> { calls.add(method.getName()); return null; }), key);

    private ReplyBinding.Keys protect(String action, String account) {
        return binding.protect(action, "qa", "FACEBOOK", "PAGE", account, "comment");
    }

    @Test public void changedPostCannotEscapeTarget() {
        var a = protect("post1", "a");
        assertEquals(a, protect("post1", "a"));
        assertEquals(a.targetKey(), protect("post2", "a").targetKey());
        assertNotEquals(a.actionKey(), protect("post2", "a").actionKey());
        assertNotEquals(a.targetKey(), protect("post1", "b").targetKey());
        assertNotEquals(a.actionKey(), a.targetKey());
        assertThrows(IllegalArgumentException.class, () -> protect("post1", " "));
    }

    @Test public void failedParticipantAbortsAndReleasesTransaction() {
        assertThrows(IllegalStateException.class, () -> binding.atomic(() -> {
            assertTrue(Thread.holdsLock(binding.scopeLock));
            throw new IllegalStateException();
        }));
        assertEquals(List.of("beginTransaction", "endTransaction"), calls);
    }

    @Test public void pruneCommitsUnderLockAndRequiresTime() {
        assertThrows(NullPointerException.class, () -> binding.prune(null));
        assertTrue(calls.isEmpty());
        Instant t = Instant.ofEpochMilli(2592000100L);
        assertEquals(100, ReplyBinding.cutoff(t));
        binding.prune(t);
        assertEquals(List.of("beginTransaction", "execSQL", "setTransactionSuccessful", "endTransaction"), calls);
    }
}
