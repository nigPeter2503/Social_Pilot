package com.socialpilot.app.ui;

import static org.junit.Assert.*;
import android.content.Context;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import org.junit.Test;

/** Explicit seed/verify around host force-stop; uses the actual app-language radio control. */
public final class AppLanguageRestartDeviceTest {
    private Context context(String phase) {
        org.junit.Assume.assumeTrue("Explicit locale phase only", phase.equals(
                InstrumentationRegistry.getArguments().getString("sp051Phase")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        org.junit.Assume.assumeTrue("Private QA only", context.getPackageName().equals("com.socialpilot.app.sp040qa"));
        return context;
    }
    @Test public void seedLanguageUsingSettingsControl() throws Exception {
        Context context = context("seed");
        try (ActivityScenario<MainActivity> activity = ActivityScenario.launch(MainActivity.workspaceIntent(context, MainActivity.Panel.SETTINGS))) {
            String[] expected = {null};
            activity.onActivity(screen -> {
                expected[0] = "en".equals(screen.getResources().getConfiguration().locale.getLanguage()) ? "vi" : "en";
                assertTrue(context.getSharedPreferences("sp051-restart-qa", 0).edit()
                        .putString("previous", AppCompatDelegate.getApplicationLocales().toLanguageTags())
                        .putString("expected", expected[0]).commit());
                screen.findViewById("vi".equals(expected[0]) ? R.id.appLanguageVi : R.id.appLanguageEn).performClick();
            });
            awaitLanguage(activity, expected[0]);
            assertEquals(expected[0], AppCompatDelegate.getApplicationLocales().toLanguageTags());
        }
    }
    @Test public void verifyLanguageAfterProcessRestart() throws Exception {
        Context context = context("verify");
        var preferences = context.getSharedPreferences("sp051-restart-qa", 0);
        String expected = preferences.getString("expected", null), previous = preferences.getString("previous", "");
        assertNotNull(expected);
        try (ActivityScenario<MainActivity> activity = ActivityScenario.launch(MainActivity.workspaceIntent(context, MainActivity.Panel.SETTINGS))) {
            try {
                awaitLanguage(activity, expected);
                assertEquals(expected, AppCompatDelegate.getApplicationLocales().toLanguageTags());
                activity.onActivity(screen -> assertTrue(((android.widget.RadioButton) screen.findViewById(
                        "vi".equals(expected) ? R.id.appLanguageVi : R.id.appLanguageEn)).isChecked()));
            } finally {
                activity.onActivity(screen -> AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(previous)));
                preferences.edit().clear().commit();
            }
        }
    }
    private static void awaitLanguage(ActivityScenario<MainActivity> activity, String expected) throws Exception {
        boolean[] ready = {false};
        for (int i = 0; i < 200 && !ready[0]; i++) {
            activity.onActivity(screen -> ready[0] = expected.equals(screen.getResources().getConfiguration().locale.getLanguage()));
            if (!ready[0]) Thread.sleep(25);
        }
        assertTrue("UI locale must be restored", ready[0]);
    }
}
