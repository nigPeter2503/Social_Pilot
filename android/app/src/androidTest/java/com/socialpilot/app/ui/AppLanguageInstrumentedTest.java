package com.socialpilot.app.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.widget.RadioButton;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.R;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public final class AppLanguageInstrumentedTest {
    @Test public void frameworkLanguageChangeSurvivesOldRadioStateRestoration() throws Exception {
        try (ActivityScenario<MainActivity> activity = ActivityScenario.launch(MainActivity.class)) {
            LocaleListCompat previous = AppCompatDelegate.getApplicationLocales();
            String[] original = new String[1];
            String[] target = new String[1];
            activity.onActivity(screen -> {
                original[0] = screen.getResources().getConfiguration().locale.getLanguage();
                target[0] = "en".equals(original[0]) ? "vi" : "en";
                // Models an OS/app API locale change, rather than clicking the old radio first.
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(target[0]));
            });
            try {
                awaitLanguage(activity, target[0]);
                activity.recreate();
                awaitLanguage(activity, target[0]);
                activity.onActivity(screen -> assertTrue(((RadioButton) screen.findViewById(
                        "en".equals(target[0]) ? R.id.appLanguageEn : R.id.appLanguageVi)).isChecked()));
            } finally {
                activity.onActivity(screen -> AppCompatDelegate.setApplicationLocales(previous));
            }
        }
    }

    @Test public void changingAppLanguageKeepsContentLanguageSelection() throws Exception {
        try (ActivityScenario<MainActivity> activity = ActivityScenario.launch(MainActivity.class)) {
            LocaleListCompat previousLocales = AppCompatDelegate.getApplicationLocales();
            String[] previousLanguage = new String[1];
            activity.onActivity(screen -> previousLanguage[0] = screen.getResources().getConfiguration().locale.getLanguage());
            try {
                String[] expected = new String[1];
                activity.onActivity(screen -> {
                    screen.findViewById(R.id.homeCreateBrief).performClick();
                    ((RadioButton) screen.findViewById(R.id.contentLanguageEn)).setChecked(true);
                    screen.getOnBackPressedDispatcher().onBackPressed();
                    screen.findViewById(R.id.headerAction).performClick();
                    boolean currentlyVi = ((RadioButton)
                            screen.findViewById(R.id.appLanguageVi)).isChecked();
                    expected[0] = currentlyVi ? "en" : "vi";
                    ((RadioButton) screen.findViewById(currentlyVi
                            ? R.id.appLanguageEn : R.id.appLanguageVi)).performClick();
                });
                awaitLanguage(activity, expected[0]);
                assertEquals(expected[0], AppCompatDelegate.getApplicationLocales().toLanguageTags());
                activity.onActivity(screen -> {
                    assertTrue(((RadioButton) screen.findViewById("vi".equals(expected[0])
                            ? R.id.appLanguageVi : R.id.appLanguageEn)).isChecked());
                    assertTrue(((RadioButton)
                            screen.findViewById(R.id.contentLanguageEn)).isChecked());
                    assertTrue(screen.findViewById(R.id.settingsPanel).isShown());
                    assertEquals("vi".equals(expected[0]) ? "Cài đặt" : "Settings",
                            screen.getString(R.string.sp_settings));
                });
                activity.recreate();
                activity.onActivity(screen -> {
                    assertTrue(((RadioButton) screen.findViewById("vi".equals(expected[0])
                            ? R.id.appLanguageVi : R.id.appLanguageEn)).isChecked());
                    assertTrue(((RadioButton)
                            screen.findViewById(R.id.contentLanguageEn)).isChecked());
                });
            } finally {
                // Restore while a delegate exists (required on API33+) and await the new Activity resources.
                activity.onActivity(screen -> AppCompatDelegate.setApplicationLocales(previousLocales));
                awaitLanguage(activity, previousLanguage[0]);
            }
        }
    }

    private static void awaitLanguage(ActivityScenario<MainActivity> activity, String expected) throws Exception {
        long deadline = android.os.SystemClock.elapsedRealtime() + 10_000;
        java.util.concurrent.atomic.AtomicBoolean ready = new java.util.concurrent.atomic.AtomicBoolean();
        String[] observed = new String[1];
        do {
            activity.onActivity(screen -> {
                observed[0] = screen.getResources().getConfiguration().locale.getLanguage();
                ready.set(expected.equals(observed[0]));
            });
            if (ready.get()) return;
            Thread.sleep(50);
        } while (android.os.SystemClock.elapsedRealtime() < deadline);
        org.junit.Assert.fail("Activity resources did not switch to " + expected + "; observed=" + observed[0]
                + "; appLocales=" + AppCompatDelegate.getApplicationLocales().toLanguageTags());
    }
}
