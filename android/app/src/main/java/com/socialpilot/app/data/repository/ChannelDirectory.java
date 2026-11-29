package com.socialpilot.app.data.repository;

import com.socialpilot.app.domain.contract.social.AccountType;
import com.socialpilot.app.domain.contract.social.CapabilityAvailability;
import com.socialpilot.app.domain.contract.social.ChannelCapability;
import com.socialpilot.app.domain.contract.social.ChannelInfo;
import com.socialpilot.app.domain.contract.social.ConnectionStatus;
import com.socialpilot.app.domain.contract.social.Platform;
import com.socialpilot.app.domain.contract.social.SocialOperation;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Read-only metadata for the channel screen. No credentials or secret references cross this boundary. */
public final class ChannelDirectory {
    public static final class Channel {
        public final String channelId;
        public final Platform platform;
        public final AccountType accountType;
        public final String externalAccountId;
        public final long connectionRevision;
        public final String displayName;
        public final ConnectionStatus status;
        private final Map<SocialOperation, ChannelCapability> capabilities = new EnumMap<>(SocialOperation.class);

        Channel(ChannelInfo info, List<ChannelCapability> scopedCapabilities) {
            channelId = info.channelId;
            platform = info.platform;
            accountType = info.accountType;
            externalAccountId = info.externalAccountId;
            connectionRevision = info.connectionRevision;
            displayName = info.displayName;
            status = info.connectionStatus;
            for (ChannelCapability capability : scopedCapabilities) {
                capabilities.put(capability.operation, capability);
            }
        }

        public ChannelCapability capability(SocialOperation operation) {
            ChannelCapability capability = capabilities.get(operation);
            return capability != null ? capability : new ChannelCapability(
                    operation, CapabilityAvailability.UNVERIFIED, "NOT_CHECKED", null);
        }
    }

    private ChannelDirectory() {}
}
