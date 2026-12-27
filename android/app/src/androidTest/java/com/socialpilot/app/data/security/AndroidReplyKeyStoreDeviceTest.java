package com.socialpilot.app.data.security;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;
import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import java.security.KeyStore;
import java.util.UUID;
import org.junit.Test;

public class AndroidReplyKeyStoreDeviceTest {
    @Test public void dedicatedKeystoreProvisionRestartAndMissingKey() throws Exception {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeTrue("QA package required", app.getPackageName().startsWith("com.socialpilot.app.qa."));
        String alias = "qa.reply." + UUID.randomUUID();
        var prefs = app.getSharedPreferences(alias, Context.MODE_PRIVATE);
        KeyStore platform = KeyStore.getInstance("AndroidKeyStore");
        platform.load(null);
        try {
            var keys = new ReplyKeyLifecycle(new AndroidReplyKeyStore(alias, prefs));
            assertEquals(ReplyKeyLifecycle.Status.MISSING, keys.lookupExisting(false).status());
            var first = keys.provisionFirstInstall();
            assertEquals(ReplyKeyLifecycle.Status.AVAILABLE, first.status());
            assertNull(first.key().getEncoded());
            var restarted = new ReplyKeyLifecycle(new AndroidReplyKeyStore(alias, prefs));
            var lookup = restarted.lookupExisting(true);
            assertEquals(ReplyKeyLifecycle.Status.AVAILABLE, lookup.status());
            var a = javax.crypto.Mac.getInstance("HmacSHA256");
            var b = javax.crypto.Mac.getInstance("HmacSHA256");
            a.init(first.key());
            b.init(lookup.key());
            assertArrayEquals(a.doFinal(new byte[]{1, 2, 3}), b.doFinal(new byte[]{1, 2, 3}));
            platform.deleteEntry(alias); // Only this test's random alias in the isolated QA package.
            assertEquals(ReplyKeyLifecycle.Status.CONTINUITY_LOST, restarted.lookupExisting(true).status());
            assertEquals(ReplyKeyLifecycle.Status.CONTINUITY_LOST, restarted.provisionFirstInstall().status());
            assertFalse(platform.containsAlias(alias));
        } finally {
            platform.deleteEntry(alias);
            assertTrue(prefs.edit().clear().commit());
        }
    }
}
