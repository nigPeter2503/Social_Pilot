package com.socialpilot.app.ui.channels;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import com.socialpilot.app.R;
import com.socialpilot.app.data.repository.ChannelDirectory;
import com.socialpilot.app.data.repository.ChannelScreenFixtures;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import static org.junit.Assert.*;

/** Renderer state fixtures plus real offline empty/recreation, not real-provider permission evidence. */
public class ChannelOfflineStatesDeviceTest {
    @Test public void vietnameseChannelStatesAndPermissionProjection() throws Exception { check("vi"); }
    @Test public void englishChannelStatesAndPermissionProjection() throws Exception { check("en"); }

    private static void check(String language) throws Exception {
        try (ActivityScenario<MyChannelsActivity> screen = ActivityScenario.launch(MyChannelsActivity.class)) {
            LocaleListCompat previous = AppCompatDelegate.getApplicationLocales();
            String[] previousLanguage = new String[1];
            screen.onActivity(activity -> {
                previousLanguage[0] = activity.getResources().getConfiguration().locale.getLanguage();
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language));
            });
            try {
                awaitLoaded(screen, language);
                screen.onActivity(activity -> {
                    try {
                        Method render = MyChannelsActivity.class.getDeclaredMethod("render", MyChannelsViewModel.State.class);
                        render.setAccessible(true);
                        render.invoke(activity, new MyChannelsViewModel.State(MyChannelsViewModel.Status.LOADING, Collections.emptyList()));
                        visible(activity, R.id.channels_progress, true);
                        message(activity, R.string.channels_loading);
                        render.invoke(activity, new MyChannelsViewModel.State(MyChannelsViewModel.Status.READY, Collections.emptyList()));
                        message(activity, R.string.channels_empty);
                        visible(activity, R.id.channels_connect_facebook, true);
                        visible(activity, R.id.channels_connect_instagram, true);
                        render.invoke(activity, new MyChannelsViewModel.State(MyChannelsViewModel.Status.OFFLINE, Collections.emptyList()));
                        message(activity, R.string.channels_offline_empty);
                        visible(activity, R.id.channels_connect_facebook, false);
                        render.invoke(activity, new MyChannelsViewModel.State(MyChannelsViewModel.Status.ERROR, Collections.emptyList()));
                        message(activity, R.string.channels_error);
                        visible(activity, R.id.channels_retry, true);
                        List<ChannelDirectory.Channel> rows = ChannelScreenFixtures.mixedPermissions();
                        render.invoke(activity, new MyChannelsViewModel.State(MyChannelsViewModel.Status.OFFLINE, rows));
                        message(activity, R.string.channels_offline_cached);
                        ViewGroup list = activity.findViewById(R.id.channels_list);
                        assertEquals(2, list.getChildCount());
                        for (int i = 0; i < list.getChildCount(); i++) {
                            View row = list.getChildAt(i);
                            assertEquals(View.VISIBLE, row.findViewById(R.id.channel_cached_notice).getVisibility());
                            assertEquals(View.GONE, row.findViewById(R.id.channel_open_connection).getVisibility());
                            row.findViewById(R.id.channel_toggle_capabilities).performClick();
                        }
                        assertCapability(activity, list.getChildAt(0), R.string.channels_op_post_metrics, R.string.channels_permission_required);
                        assertCapability(activity, list.getChildAt(0), R.string.channels_op_read_comments, R.string.channels_unsupported);
                        assertCapability(activity, list.getChildAt(1), R.string.channels_op_post_metrics, R.string.channels_unverified);
                        assertCapability(activity, list.getChildAt(1), R.string.channels_op_followers, R.string.channels_available);
                        activity.findViewById(R.id.channels_filter_instagram).performClick();
                        // Filters read the ViewModel's real state; fixture render deliberately doesn't overwrite it.
                        render.invoke(activity, new MyChannelsViewModel.State(MyChannelsViewModel.Status.ERROR, rows));
                        message(activity, R.string.channels_error_cached);
                        assertEquals(1, ((ViewGroup) activity.findViewById(R.id.channels_list)).getChildCount());
                        activity.findViewById(R.id.channels_filter_all).performClick();
                    } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
                });
                screen.recreate();
                awaitLoaded(screen, language);
                screen.onActivity(activity -> {
                    // Real repository state remains empty: renderer fixtures were never persisted/promoted.
                    assertEquals(0, ((ViewGroup) activity.findViewById(R.id.channels_list)).getChildCount());
                    message(activity, R.string.channels_offline_empty);
                });
            } finally {
                screen.onActivity(activity -> AppCompatDelegate.setApplicationLocales(previous));
                awaitLoaded(screen, previousLanguage[0]);
            }
        }
    }

    private static void awaitLoaded(ActivityScenario<MyChannelsActivity> screen, String language) throws Exception {
        long deadline = android.os.SystemClock.elapsedRealtime() + 10_000;
        AtomicBoolean ready = new AtomicBoolean();
        String[] observed = new String[1];
        do {
            screen.onActivity(activity -> {
                MyChannelsViewModel.State value = new ViewModelProvider(activity).get(MyChannelsViewModel.class).state().getValue();
                observed[0] = activity.getResources().getConfiguration().locale.getLanguage()
                        + "/" + (value == null ? "null" : value.status.name());
                ready.set(language.equals(activity.getResources().getConfiguration().locale.getLanguage())
                        && value != null && value.status == MyChannelsViewModel.Status.OFFLINE);
            });
            if (ready.get()) return;
            Thread.sleep(50);
        } while (android.os.SystemClock.elapsedRealtime() < deadline);
        fail("Localized offline repository state not ready: " + observed[0]);
    }

    private static void visible(MyChannelsActivity activity, int id, boolean expected) {
        assertEquals(expected ? View.VISIBLE : View.GONE, activity.findViewById(id).getVisibility());
    }
    private static void message(MyChannelsActivity activity, int resource) {
        assertEquals(activity.getString(resource), ((TextView) activity.findViewById(R.id.channels_message)).getText().toString());
    }
    private static void assertCapability(MyChannelsActivity activity, View channel, int label, int status) {
        ViewGroup capabilities = channel.findViewById(R.id.channel_capabilities);
        for (int i = 0; i < capabilities.getChildCount(); i++) {
            View row = capabilities.getChildAt(i);
            if (activity.getString(label).equals(((TextView) row.findViewById(R.id.capability_operation)).getText().toString())) {
                assertEquals(activity.getString(status), ((TextView) row.findViewById(R.id.capability_status)).getText().toString());
                return;
            }
        }
        fail("Missing localized capability row");
    }
}
