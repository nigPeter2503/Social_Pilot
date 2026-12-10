package com.socialpilot.app.ui.channels;

import com.socialpilot.app.ui.AppLanguageInstrumentedTest;
import org.junit.Test;

/** Exercises the formerly intermittent locale recreation/connection-intent boundary in both orders. */
public class ChannelLocaleOrderingDeviceTest {
    @Test public void languageChangeThenConnectionShortcut() throws Exception {
        new AppLanguageInstrumentedTest().changingAppLanguageKeepsContentLanguageSelection();
        new MyChannelsNavigationTest().connectionShortcutsReachTheirProvidersWithoutLaunchingOAuthOnRecreation();
    }

    @Test public void connectionThenLanguageChangeThenConnectionShortcut() throws Exception {
        new MyChannelsNavigationTest().connectionShortcutsReachTheirProvidersWithoutLaunchingOAuthOnRecreation();
        new AppLanguageInstrumentedTest().changingAppLanguageKeepsContentLanguageSelection();
        new MyChannelsNavigationTest().connectionShortcutsReachTheirProvidersWithoutLaunchingOAuthOnRecreation();
    }
}
