package com.socialpilot.app.ui.channels;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.Gson;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Assume;
import org.junit.Test;
import static org.junit.Assert.*;

/** Opt-in UI read only on the retained manualqa clone. Never clicks OAuth, retry or metric collection. */
public class MetricOfflineUiInstrumentedTest {
    @Test public void retainedCloneShowsCachedChannelsAndRecreatesWithoutPromotingPostPermission() throws Exception {
        Assume.assumeTrue("Explicit offline clone UI opt-in required", "true".equals(
                InstrumentationRegistry.getArguments().getString("sp045OfflineUi")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("com.socialpilot.app.manualqa", context.getPackageName());
        assertEquals(1, Settings.Global.getInt(context.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0));
        ConnectivityManager connectivity = context.getSystemService(ConnectivityManager.class);
        NetworkCapabilities network = connectivity.getNetworkCapabilities(connectivity.getActiveNetwork());
        assertTrue("UI must stay offline", network == null
                || !network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET));
        assertTrue(context.getApplicationContext() instanceof SocialPilotApplication);
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("pid", android.os.Process.myPid());
        report.put("package", context.getPackageName());
        report.put("offline", true);
        try (ActivityScenario<MyChannelsActivity> screen = ActivityScenario.launch(MyChannelsActivity.class)) {
            awaitOffline(screen);
            screen.onActivity(activity -> assertEquals(2,
                    ((android.view.ViewGroup) activity.findViewById(R.id.channels_list)).getChildCount()));
            screen.recreate();
            awaitOffline(screen);
            screen.onActivity(activity -> {
                android.view.ViewGroup list = activity.findViewById(R.id.channels_list);
                assertEquals(2, list.getChildCount());
                for (int index = 0; index < list.getChildCount(); index++) {
                    View row = list.getChildAt(index);
                    assertEquals(View.VISIBLE, row.findViewById(R.id.channel_cached_notice).getVisibility());
                    assertEquals(View.GONE, row.findViewById(R.id.channel_open_connection).getVisibility());
                    row.findViewById(R.id.channel_toggle_capabilities).performClick();
                    android.view.ViewGroup capabilities = row.findViewById(R.id.channel_capabilities);
                    boolean found = false;
                    for (int item = 0; item < capabilities.getChildCount(); item++) {
                        View capability = capabilities.getChildAt(item);
                        if (((TextView) capability.findViewById(R.id.capability_operation)).getText()
                                .toString().equals(activity.getString(R.string.channels_op_post_metrics))) {
                            assertEquals(activity.getString(R.string.channels_unverified),
                                    ((TextView) capability.findViewById(R.id.capability_status)).getText().toString());
                            found = true;
                        }
                    }
                    assertTrue("Generic POST capability must remain unverified", found);
                }
            });
        }
        report.put("cachedChannels", 2);
        report.put("activityRecreation", "PASS");
        report.put("genericPostCapability", "UNVERIFIED_BOTH_CHANNELS");
        report.put("metricUi", "ABSENT_NOT_IN_SP045_SCOPE");
        report.put("status", "PASS_OFFLINE_CHANNEL_UI");
        // No display names, credentials or raw UI hierarchy are exported.
        try (FileOutputStream out = new FileOutputStream(new File(context.getFilesDir(), "sp045-offline-ui.json"))) {
            out.write(new Gson().toJson(report).getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void awaitOffline(ActivityScenario<MyChannelsActivity> screen) throws Exception {
        long deadline = android.os.SystemClock.elapsedRealtime() + 15_000;
        java.util.concurrent.atomic.AtomicBoolean ready = new java.util.concurrent.atomic.AtomicBoolean();
        do {
            screen.onActivity(activity -> {
                TextView message = activity.findViewById(R.id.channels_message);
                ready.set(message.getText().toString().equals(activity.getString(R.string.channels_offline_cached)));
            });
            if (ready.get()) return;
            Thread.sleep(100);
        } while (android.os.SystemClock.elapsedRealtime() < deadline);
        fail("Offline cached Channel UI did not settle");
    }
}
