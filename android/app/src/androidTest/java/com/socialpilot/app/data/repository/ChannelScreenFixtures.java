package com.socialpilot.app.data.repository;

import com.socialpilot.app.domain.contract.social.*;
import java.util.Arrays;
import java.util.List;

/** Synthetic, credential-free projection fixtures. Never inserted into the installed user database. */
public final class ChannelScreenFixtures {
    private ChannelScreenFixtures() {}

    public static List<ChannelDirectory.Channel> mixedPermissions() {
        return Arrays.asList(
                new ChannelDirectory.Channel(new ChannelInfo("FAKE-page", Platform.FACEBOOK, "FAKE-page-account",
                        AccountType.PAGE, "MO_PHONG Page", ConnectionStatus.CONNECTED, 1, "FAKE-reference"),
                        Arrays.asList(capability(SocialOperation.READ_POST_METRICS, CapabilityAvailability.PERMISSION_REQUIRED),
                                capability(SocialOperation.READ_COMMENTS, CapabilityAvailability.UNSUPPORTED))),
                new ChannelDirectory.Channel(new ChannelInfo("FAKE-instagram", Platform.INSTAGRAM, "FAKE-ig-account",
                        AccountType.PROFESSIONAL, "MO_PHONG Instagram", ConnectionStatus.REAUTH_REQUIRED, 2, "FAKE-reference"),
                        Arrays.asList(capability(SocialOperation.READ_FOLLOWER_COUNT, CapabilityAvailability.AVAILABLE))));
    }

    private static ChannelCapability capability(SocialOperation operation, CapabilityAvailability availability) {
        return new ChannelCapability(operation, availability, "MO_PHONG", "2026-12-11T00:00:00Z");
    }
}
