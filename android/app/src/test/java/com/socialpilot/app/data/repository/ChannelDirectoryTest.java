package com.socialpilot.app.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.socialpilot.app.data.repository.ChannelDirectory.Channel;
import com.socialpilot.app.domain.contract.social.AccountType;
import com.socialpilot.app.domain.contract.social.CapabilityAvailability;
import com.socialpilot.app.domain.contract.social.ChannelCapability;
import com.socialpilot.app.domain.contract.social.ChannelInfo;
import com.socialpilot.app.domain.contract.social.ConnectionStatus;
import com.socialpilot.app.domain.contract.social.Platform;
import com.socialpilot.app.domain.contract.social.SocialOperation;
import java.util.List;
import org.junit.Test;

public class ChannelDirectoryTest {
    private static final String VERIFIED = "2026-11-21T02:00:00Z";

    @Test public void preservesFourStatesAndDoesNotInferOtherOperations() {
        Channel channel = new Channel(instagram(ConnectionStatus.CONNECTED), List.of(
                new ChannelCapability(SocialOperation.PUBLISH_IMAGE, CapabilityAvailability.AVAILABLE, null, VERIFIED),
                new ChannelCapability(SocialOperation.READ_FOLLOWER_COUNT, CapabilityAvailability.PERMISSION_REQUIRED,
                        "MISSING_FOLLOWER_PERMISSION", VERIFIED),
                new ChannelCapability(SocialOperation.SET_ALT_TEXT, CapabilityAvailability.UNSUPPORTED,
                        "UNSUPPORTED", VERIFIED),
                new ChannelCapability(SocialOperation.READ_POST_METRICS, CapabilityAvailability.UNVERIFIED,
                        "PROVIDER_OMITTED", VERIFIED)));
        assertEquals(CapabilityAvailability.AVAILABLE, channel.capability(SocialOperation.PUBLISH_IMAGE).availability);
        assertEquals(VERIFIED, channel.capability(SocialOperation.PUBLISH_IMAGE).verifiedAt);
        assertEquals(CapabilityAvailability.PERMISSION_REQUIRED,
                channel.capability(SocialOperation.READ_FOLLOWER_COUNT).availability);
        assertEquals("MISSING_FOLLOWER_PERMISSION", channel.capability(SocialOperation.READ_FOLLOWER_COUNT).reasonCode);
        assertEquals(CapabilityAvailability.UNSUPPORTED, channel.capability(SocialOperation.SET_ALT_TEXT).availability);
        assertEquals(CapabilityAvailability.UNVERIFIED,
                channel.capability(SocialOperation.READ_POST_METRICS).availability);
        assertEquals(VERIFIED, channel.capability(SocialOperation.READ_POST_METRICS).verifiedAt);
        assertUnverified(channel.capability(SocialOperation.READ_COMMENTS));
        assertUnverified(channel.capability(SocialOperation.REPLY_COMMENT));
    }

    @Test public void keepsIdentityAndDatedEvidenceWhenReauthenticationIsRequired() {
        Channel channel = new Channel(instagram(ConnectionStatus.REAUTH_REQUIRED),
                List.of(new ChannelCapability(SocialOperation.READ_COMMENTS,
                        CapabilityAvailability.AVAILABLE, null, VERIFIED)));

        assertEquals("ig-demo", channel.channelId);
        assertEquals("ig-user-demo", channel.externalAccountId);
        assertEquals("Instagram fixture", channel.displayName);
        assertEquals(Platform.INSTAGRAM, channel.platform);
        assertEquals(AccountType.PROFESSIONAL, channel.accountType);
        assertEquals(7L, channel.connectionRevision);
        assertEquals(ConnectionStatus.REAUTH_REQUIRED, channel.status);
        assertEquals(VERIFIED, channel.capability(SocialOperation.READ_COMMENTS).verifiedAt);
    }

    private static void assertUnverified(ChannelCapability capability) {
        assertEquals(CapabilityAvailability.UNVERIFIED, capability.availability);
        assertNull(capability.verifiedAt);
    }

    private static ChannelInfo instagram(ConnectionStatus status) {
        return new ChannelInfo("ig-demo", Platform.INSTAGRAM, "ig-user-demo", AccountType.PROFESSIONAL,
                "Instagram fixture", status, 7L, "ref-fixture");
    }
}
