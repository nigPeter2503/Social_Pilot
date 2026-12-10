package com.socialpilot.app.ui.channels;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.Espresso.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;

import android.app.Instrumentation;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Rect;
import android.net.Uri;
import android.view.View;
import android.widget.ScrollView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import com.socialpilot.app.domain.contract.social.Platform;
import com.socialpilot.app.ui.MainActivity;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class MyChannelsNavigationTest {
    @Test public void selectsChannelsTabAndOpensAccountManagement() {
        try (ActivityScenario<MainActivity> home = ActivityScenario.launch(MainActivity.class)) {
            onView(withId(R.id.my_channels_button)).perform(click());
            onView(withId(R.id.connectHeading)).check(matches(withText(R.string.sp_nav_channels)));
            onView(withId(R.id.my_channels_button)).check(matches(androidx.test.espresso.matcher.ViewMatchers.isSelected()));
            onView(withId(R.id.headerAction)).perform(click());
            onView(withId(R.id.channels_title)).check(matches(withText(R.string.my_channels)));
            pressBack();
            onView(withId(R.id.navHome)).perform(click());
            onView(withId(R.id.navHome)).check(matches(androidx.test.espresso.matcher.ViewMatchers.isSelected()));
        }
    }

    @Test public void opensAiKeysFromTheSameHomeScreen() {
        try (ActivityScenario<MainActivity> home = ActivityScenario.launch(MainActivity.class)) {
            openAiKeys(home);
            // Back hides an open IME before navigating. This case tests the Activity transition.
            closeSoftKeyboard();
            pressBack();
            onView(withId(R.id.openAiKeysButton)).check(matches(isDisplayed()));
        }
    }

    @Test public void backHidesAiKeyboardBeforeReturningToTheSameHomeScreen() throws Exception {
        try (ActivityScenario<MainActivity> home = ActivityScenario.launch(MainActivity.class)) {
            openAiKeys(home);
            onView(withId(R.id.dailyLimitInput)).perform(scrollTo(), click());
            awaitAiKeyboard(true);
            pressBack();
            awaitAiKeyboard(false);
            // Hiding the keyboard must keep the user in AI settings without saving anything.
            onView(withId(R.id.dailyLimitInput)).check(matches(isDisplayed()));
            pressBack();
            onView(withId(R.id.openAiKeysButton)).check(matches(isDisplayed()));
        }
    }

    private static void openAiKeys(ActivityScenario<MainActivity> home) {
        home.onActivity(activity -> {
            activity.findViewById(R.id.headerAction).performClick();
            ScrollView root = activity.findViewById(R.id.root);
            View button = activity.findViewById(R.id.openAiKeysButton);
            Rect bounds = new Rect();
            button.getDrawingRect(bounds);
            root.offsetDescendantRectToMyCoords(button, bounds);
            root.scrollTo(0, Math.max(0, bounds.centerY() - root.getHeight() / 2));
        });
        onView(withId(R.id.openAiKeysButton)).perform(click());
        onView(withText(R.string.ai_keys_title)).check(matches(isDisplayed()));
    }

    private static void awaitAiKeyboard(boolean visible) throws Exception {
        long deadline = android.os.SystemClock.elapsedRealtime() + 5_000;
        java.util.concurrent.atomic.AtomicBoolean matched = new java.util.concurrent.atomic.AtomicBoolean();
        do {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                for (android.app.Activity activity : androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
                        .getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) {
                    if (!(activity instanceof com.socialpilot.app.ui.AiKeysActivity)) continue;
                    View decor = activity.getWindow().getDecorView();
                    boolean shown = androidx.core.view.ViewCompat.getRootWindowInsets(decor)
                            .isVisible(androidx.core.view.WindowInsetsCompat.Type.ime());
                    matched.set(shown == visible);
                }
            });
            if (matched.get()) return;
            Thread.sleep(100);
        } while (android.os.SystemClock.elapsedRealtime() < deadline);
        org.junit.Assert.fail("AI keyboard visibility did not become " + visible);
    }

    @Test public void connectionShortcutsReachTheirProvidersWithoutLaunchingOAuthOnRecreation() {
        Instrumentation device = InstrumentationRegistry.getInstrumentation();
        IntentFilter browser = new IntentFilter(Intent.ACTION_VIEW);
        browser.addDataScheme("https");
        Instrumentation.ActivityMonitor monitor = device.addMonitor(browser, null, true);
        Intent launch = new Intent(device.getTargetContext(), MainActivity.class);
        try (ActivityScenario<MainActivity> home = ActivityScenario.launch(launch)) {
            home.onActivity(activity -> MainActivity.openConnection(activity, Platform.INSTAGRAM));
            onView(withId(R.id.connectInstagramButton)).check(matches(isDisplayed()));
            home.onActivity(activity -> MainActivity.openConnection(activity, Platform.FACEBOOK));
            onView(withId(R.id.connectFacebookButton)).check(matches(isDisplayed()));
            home.recreate();
            onView(withId(R.id.connectFacebookButton)).check(matches(isDisplayed()));
            assertEquals(0, monitor.getHits());
        } finally {
            device.removeMonitor(monitor);
        }
    }

    @Test public void staleCallbackWithoutPendingSessionKeepsHomeAvailable() {
        Instrumentation device = InstrumentationRegistry.getInstrumentation();
        Intent callback = new Intent(Intent.ACTION_VIEW,
                Uri.parse("socialpilot://oauth/callback?sessionId=old-session"),
                device.getTargetContext(), MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        device.getTargetContext().startActivity(callback);
        device.waitForIdleSync();
        onView(withId(R.id.my_channels_button)).check(matches(isDisplayed()));
    }

    @Test public void remainsOpenAfterActivityRecreation() {
        try (ActivityScenario<MyChannelsActivity> screen = ActivityScenario.launch(MyChannelsActivity.class)) {
            screen.recreate();
            onView(withId(R.id.channels_title)).check(matches(isDisplayed()));
        }
    }
}
