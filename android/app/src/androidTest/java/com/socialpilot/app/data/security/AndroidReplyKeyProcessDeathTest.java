package com.socialpilot.app.data.security;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Process;
import androidx.test.platform.app.InstrumentationRegistry;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import org.junit.Test;

/** Explicit two-phase QA only. Runner selects seed, force-stops, then selects recover. */
public class AndroidReplyKeyProcessDeathTest {
    private Context app() {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeTrue(app.getPackageName().startsWith("com.socialpilot.app.qa."));
        return app;
    }

    @Test public void seed() throws Exception {
        assumeTrue("seed".equals(InstrumentationRegistry.getArguments().getString("replyKeyPhase")));
        Context app = app();
        SharedPreferences state = app.getSharedPreferences("qa_reply_restart", Context.MODE_PRIVATE);
        String alias = "qa.reply.restart." + UUID.randomUUID();
        assertTrue(state.edit().clear().putString("alias", alias).commit());
        var key = new ReplyKeyLifecycle(new AndroidReplyKeyStore(alias, state)).provisionFirstInstall();
        assertEquals(ReplyKeyLifecycle.Status.AVAILABLE, key.status());
        assertTrue(state.edit().putString("expected", tag(key.key())).putInt("seedPid", Process.myPid()).commit());
        System.out.println("QA_REPLY_KEY_SEED_PID=" + Process.myPid());
    }

    @Test public void recover() throws Exception {
        assumeTrue("recover".equals(InstrumentationRegistry.getArguments().getString("replyKeyPhase")));
        Context app = app();
        SharedPreferences state = app.getSharedPreferences("qa_reply_restart", Context.MODE_PRIVATE);
        String alias = state.getString("alias", null);
        assertNotNull(alias);
        try {
            assertNotEquals(state.getInt("seedPid", -1), Process.myPid());
            var key = new ReplyKeyLifecycle(new AndroidReplyKeyStore(alias, state)).lookupExisting(true);
            assertEquals(ReplyKeyLifecycle.Status.AVAILABLE, key.status());
            assertEquals(state.getString("expected", null), tag(key.key()));
            assertNull(key.key().getEncoded());
            System.out.println("QA_REPLY_KEY_RECOVER_PID=" + Process.myPid());
        } finally {
            KeyStore store = KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            store.deleteEntry(alias); // Only the random alias created by this isolated QA test.
            assertTrue(state.edit().clear().commit());
        }
    }

    private String tag(SecretKey key) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(key);
        return android.util.Base64.encodeToString(mac.doFinal(
                "QA_REPLY_KEY_CONTINUITY_ONLY".getBytes(StandardCharsets.UTF_8)), android.util.Base64.NO_WRAP);
    }
}
