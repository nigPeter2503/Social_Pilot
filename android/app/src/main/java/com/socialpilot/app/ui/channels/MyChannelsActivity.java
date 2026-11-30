package com.socialpilot.app.ui.channels;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.socialpilot.app.R;
import com.socialpilot.app.data.repository.ChannelDirectory.Channel;
import com.socialpilot.app.databinding.ActivityMyChannelsBinding;
import com.socialpilot.app.databinding.ItemChannelBinding;
import com.socialpilot.app.databinding.ItemChannelCapabilityBinding;
import com.socialpilot.app.domain.contract.social.AccountType;
import com.socialpilot.app.domain.contract.social.CapabilityAvailability;
import com.socialpilot.app.domain.contract.social.ChannelCapability;
import com.socialpilot.app.domain.contract.social.ConnectionStatus;
import com.socialpilot.app.domain.contract.social.Platform;
import com.socialpilot.app.domain.contract.social.SocialOperation;
import com.socialpilot.app.ui.MainActivity;
import com.socialpilot.app.ui.channels.MyChannelsViewModel.State;
import com.socialpilot.app.ui.channels.MyChannelsViewModel.Status;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

public final class MyChannelsActivity extends AppCompatActivity {
    private static final String FILTER = "filter";
    private static final String EXPANDED_CHANNELS = "expanded_channels";
    private final Set<String> expandedChannels = new HashSet<>();
    private ActivityMyChannelsBinding binding;
    private MyChannelsViewModel model;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMyChannelsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        model = new ViewModelProvider(this).get(MyChannelsViewModel.class);
        if (savedInstanceState != null) {
            binding.channelsFilters.check(savedInstanceState.getInt(FILTER, R.id.channels_filter_all));
            ArrayList<String> savedChannels = savedInstanceState.getStringArrayList(EXPANDED_CHANNELS);
            if (savedChannels != null) expandedChannels.addAll(savedChannels);
        }
        binding.channelsFilters.setOnCheckedStateChangeListener((group, checked) -> {
            State state = model.state().getValue();
            if (state != null) renderChannelList(state);
        });
        binding.channelsRetry.setOnClickListener(view -> model.refresh());
        binding.channelsConnectFacebook.setOnClickListener(view -> MainActivity.openConnection(this, Platform.FACEBOOK));
        binding.channelsConnectInstagram.setOnClickListener(view -> MainActivity.openConnection(this, Platform.INSTAGRAM));
        model.state().observe(this, this::render);
    }

    @Override protected void onRestart() {
        super.onRestart();
        model.refresh();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(FILTER, binding.channelsFilters.getCheckedChipId());
        outState.putStringArrayList(EXPANDED_CHANNELS, new ArrayList<>(expandedChannels));
    }

    private void render(State state) {
        boolean hasChannels = !state.channels.isEmpty();
        boolean loading = state.status == Status.LOADING;
        binding.channelsProgress.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.channelsRetry.setVisibility(state.status == Status.ERROR ? View.VISIBLE : View.GONE);
        int emptyActions = state.status == Status.READY && !hasChannels ? View.VISIBLE : View.GONE;
        binding.channelsConnectFacebook.setVisibility(emptyActions);
        binding.channelsConnectInstagram.setVisibility(emptyActions);

        int message = switch (state.status) {
            case LOADING -> R.string.channels_loading;
            case ERROR -> hasChannels ? R.string.channels_error_cached : R.string.channels_error;
            case OFFLINE -> hasChannels ? R.string.channels_offline_cached : R.string.channels_offline_empty;
            case READY -> hasChannels ? 0 : R.string.channels_empty;
        };
        binding.channelsMessage.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) binding.channelsMessage.setText(message);
        binding.channelsSummaryPanel.setVisibility(hasChannels ? View.VISIBLE : View.GONE);
        binding.channelsFilters.setVisibility(hasChannels ? View.VISIBLE : View.GONE);
        if (hasChannels) {
            int total = state.channels.size();
            int connected = 0;
            for (Channel channel : state.channels) {
                if (channel.status == ConnectionStatus.CONNECTED) connected++;
            }
            binding.channelsSummaryTotal.setText(
                    getResources().getQuantityString(R.plurals.channels_summary_total, total, total));
            binding.channelsSummaryStatus.setText(
                    getString(R.string.channels_summary_status, connected, total - connected));
        }
        renderChannelList(state);
    }

    private void renderChannelList(State state) {
        int selected = binding.channelsFilters.getCheckedChipId();
        Platform platform = selected == R.id.channels_filter_facebook ? Platform.FACEBOOK
                : selected == R.id.channels_filter_instagram ? Platform.INSTAGRAM : null;
        binding.channelsList.removeAllViews();
        for (Channel channel : state.channels) {
            if (platform == null || channel.platform == platform) {
                renderChannel(channel, state.status == Status.READY);
            }
        }
        binding.channelsFilterEmpty.setVisibility(
                !state.channels.isEmpty() && binding.channelsList.getChildCount() == 0 ? View.VISIBLE : View.GONE);
    }

    private void renderChannel(Channel channel, boolean online) {
        ItemChannelBinding item = ItemChannelBinding.inflate(getLayoutInflater(), binding.channelsList, false);
        boolean facebookPage = channel.platform == Platform.FACEBOOK && channel.accountType == AccountType.PAGE;
        boolean instagramProfessional = channel.platform == Platform.INSTAGRAM
                && channel.accountType == AccountType.PROFESSIONAL;
        item.channelName.setText(channel.displayName);
        item.channelAccount.setText(facebookPage ? R.string.channels_facebook_page
                : instagramProfessional ? R.string.channels_instagram_professional : R.string.channels_other_account);
        item.channelAccountId.setText(getString(R.string.channels_account_id, channel.externalAccountId));
        item.channelStatus.setText(switch (channel.status) {
            case CONNECTED -> R.string.channels_connected;
            case REAUTH_REQUIRED -> R.string.channels_reauth_required;
            case DISCONNECTED -> R.string.channels_disconnected;
        });
        item.channelStatus.setTextColor(getColor(switch (channel.status) {
            case CONNECTED -> R.color.channel_ui_success;
            case REAUTH_REQUIRED -> R.color.channel_ui_warning;
            case DISCONNECTED -> R.color.channel_ui_text;
        }));
        item.channelStatus.setBackgroundTintList(ColorStateList.valueOf(
                getColor(switch (channel.status) {
                    case CONNECTED -> R.color.channel_ui_success_surface;
                    case REAUTH_REQUIRED -> R.color.channel_ui_warning_surface;
                    case DISCONNECTED -> R.color.channel_ui_raised;
                })));
        boolean connectionNeeded = channel.status != ConnectionStatus.CONNECTED;
        item.channelCachedNotice.setVisibility(!online || connectionNeeded ? View.VISIBLE : View.GONE);
        boolean permissionRequired = false;
        for (SocialOperation operation : SocialOperation.values()) {
            permissionRequired |= channel.capability(operation).availability == CapabilityAvailability.PERMISSION_REQUIRED;
        }
        renderPermissionDetails(item, channel, expandedChannels.contains(channel.channelId));
        item.channelToggleCapabilities.setOnClickListener(view -> {
            boolean expand = expandedChannels.add(channel.channelId);
            if (!expand) expandedChannels.remove(channel.channelId);
            renderPermissionDetails(item, channel, expand);
        });

        if (online && (connectionNeeded || permissionRequired) && (facebookPage || instagramProfessional)) {
            item.channelOpenConnection.setVisibility(View.VISIBLE);
            item.channelOpenConnection.setText(facebookPage
                    ? R.string.channels_open_facebook : R.string.channels_open_instagram);
            item.channelOpenConnection.setOnClickListener(view -> MainActivity.openConnection(this, channel.platform));
        }
        binding.channelsList.addView(item.getRoot());
    }

    private void renderPermissionDetails(ItemChannelBinding item, Channel channel, boolean expanded) {
        item.channelToggleCapabilities.setText(
                expanded ? R.string.channels_hide_permissions : R.string.channels_show_permissions);
        item.channelCapabilities.setVisibility(expanded ? View.VISIBLE : View.GONE);
        if (!expanded || item.channelCapabilities.getChildCount() != 0) return;
        for (SocialOperation operation : SocialOperation.values()) {
            renderCapability(item, operationLabel(operation), channel.capability(operation));
        }
        // The shared contract does not have a mention operation yet.
        renderCapability(item, R.string.channels_op_mention, null);
    }

    private void renderCapability(ItemChannelBinding item, int label, ChannelCapability capability) {
        ItemChannelCapabilityBinding row = ItemChannelCapabilityBinding.inflate(
                getLayoutInflater(), item.channelCapabilities, false);
        row.capabilityOperation.setText(label);
        CapabilityAvailability availability = capability == null
                ? CapabilityAvailability.UNVERIFIED : capability.availability;
        row.capabilityStatus.setText(switch (availability) {
            case AVAILABLE -> R.string.channels_available;
            case PERMISSION_REQUIRED -> R.string.channels_permission_required;
            case UNSUPPORTED -> R.string.channels_unsupported;
            case UNVERIFIED -> R.string.channels_unverified;
        });
        row.capabilityStatus.setTextColor(getColor(switch (availability) {
            case AVAILABLE -> R.color.channel_ui_success;
            case PERMISSION_REQUIRED -> R.color.channel_ui_warning;
            case UNSUPPORTED, UNVERIFIED -> R.color.channel_ui_text;
        }));
        int reason = capability == null ? R.string.channels_mention_pending : reasonLabel(capability);
        if (reason != 0) {
            row.capabilityReason.setVisibility(View.VISIBLE);
            row.capabilityReason.setText(reason);
        }
        if (capability != null && capability.verifiedAt != null) {
            row.capabilityVerified.setVisibility(View.VISIBLE);
            row.capabilityVerified.setText(getString(R.string.channels_verified_at, capability.verifiedAt));
        }
        item.channelCapabilities.addView(row.getRoot());
    }

    private static int reasonLabel(ChannelCapability capability) {
        if ("AUTH_REQUIRED".equals(capability.reasonCode)) return R.string.channels_reason_auth;
        if ("MISSING_FOLLOWER_PERMISSION".equals(capability.reasonCode)) {
            return R.string.channels_reason_follower_permission;
        }
        if ("PROVIDER_OMITTED".equals(capability.reasonCode)) return R.string.channels_reason_provider_omitted;
        return switch (capability.availability) {
            case AVAILABLE, UNVERIFIED -> 0;
            case PERMISSION_REQUIRED -> R.string.channels_reason_permission;
            case UNSUPPORTED -> R.string.channels_reason_unsupported;
        };
    }

    private static int operationLabel(SocialOperation operation) {
        return switch (operation) {
            case PUBLISH_TEXT -> R.string.channels_op_text;
            case PUBLISH_IMAGE -> R.string.channels_op_image;
            case SET_ALT_TEXT -> R.string.channels_op_alt_text;
            case READ_COMMENTS -> R.string.channels_op_read_comments;
            case REPLY_COMMENT -> R.string.channels_op_reply_comment;
            case READ_POST_METRICS -> R.string.channels_op_post_metrics;
            case READ_FOLLOWER_COUNT -> R.string.channels_op_followers;
        };
    }
}
