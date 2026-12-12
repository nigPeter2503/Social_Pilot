package com.socialpilot.app.core;

import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.junit.*;
import static org.junit.Assert.*;

/** Separate from the live class: JUnit reflects all method signatures, including synthetic lambdas.
 * Old installed APKs need not contain any SP-045 provider/Snapshot classes for inventory. */
public final class MetricInventoryInstrumentedTest {
    @Test public void existingInstallInventory() throws Exception {
        var args = InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Explicit SP-045 opt-in required", "true".equals(args.getString("sp045Live")));
        assertEquals("inventory", args.getString("metricPhase", "inventory"));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals(MetricLiveRunner.IsolatedApplication.class, context.getApplicationContext().getClass());
        var report = MetricInventory.read(context);
        report.addProperty("pid", android.os.Process.myPid()); report.addProperty("at", System.currentTimeMillis());
        report.addProperty("packageName", context.getPackageName()); report.addProperty("phase", "inventory");
        report.addProperty("sentRequests", 0); report.addProperty("status", "INVENTORY_ONLY");
        report.addProperty("startup", "ISOLATED_APPLICATION_IN_MEMORY_WORKMANAGER");
        try (Writer out = new OutputStreamWriter(new FileOutputStream(new File(context.getFilesDir(), "sp045-live-report.json")), StandardCharsets.UTF_8)) {
            out.write(new Gson().toJson(report));
        }
    }
}
