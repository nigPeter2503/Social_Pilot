package com.socialpilot.app.ui;

import android.content.Context;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.socialpilot.app.domain.editor.SharedUrlParser;
import com.socialpilot.app.data.repository.PublicArticleRepository;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.SparseArray;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.CheckBox;
import android.widget.ScrollView;
import com.google.android.material.button.MaterialButton;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import com.google.android.material.textfield.TextInputLayout;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.socialpilot.app.R;
import com.socialpilot.app.core.FacebookOAuthCoordinator;
import com.socialpilot.app.data.local.BriefDao.BriefListItem;
import com.socialpilot.app.data.local.BriefSourceEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.databinding.ActivityMainBinding;
import com.socialpilot.app.data.repository.InstagramPublishRepository;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.editor.Brief;
import com.socialpilot.app.domain.editor.BriefForm;
import com.socialpilot.app.domain.editor.BriefFormValidator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.net.URI;
import java.net.URISyntaxException;
import com.socialpilot.app.data.repository.ChannelRepository.PageCheck;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.repository.ChannelRepository.Snapshot;
import com.socialpilot.app.domain.DraftValidator;
import com.socialpilot.app.data.security.EncryptedOAuthStore.InstagramMetadata;
import com.socialpilot.app.domain.contract.social.Platform;
import com.socialpilot.app.domain.contract.social.ConnectionLifecycle.Scope;
import com.socialpilot.app.domain.contract.secret.SecretRead;
import com.socialpilot.app.ui.channels.MyChannelsActivity;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

public final class MainActivity extends AppCompatActivity {
    private static final String OPEN_CONNECTION_PLATFORM = "open_connection_platform";
    private static final String OPEN_PANEL = "workspace_panel";
    private static final String START_AFTER_SAVE = "start_after_save";
    private static final String BRIEF_CONNECTION = "brief_connection";
    private static final String RETURN_TO_WELCOME = "return_to_welcome";
    private static final String INSTAGRAM_PUBLISH_CHANNEL = "instagram_publish_channel";
    private static final String INSTAGRAM_PUBLISH_REVISION = "instagram_publish_revision";
    private static final String INSTAGRAM_PUBLISH_BRIEF = "instagram_publish_brief";
    private static final String INSTAGRAM_PUBLISH_VERSION = "instagram_publish_version";
    private static final String INSTAGRAM_PUBLISH_CAPTION = "instagram_publish_caption";

    enum Panel {
        HOME(R.string.sp_home), CONNECT(R.string.sp_connect_heading), BRIEF(R.string.sp_brief_title),
        DRAFTS(R.string.sp_nav_drafts), CHANNELS(R.string.sp_nav_channels),
        PUBLISH(R.string.instagram_publish_title), SETTINGS(R.string.sp_settings);

        final int title;
        Panel(int title) { this.title = title; }
    }

    private ActivityMainBinding binding;
    private MainViewModel model;
    private Panel panel;
    private boolean startAfterSave;
    private boolean returnToWelcome;
    private boolean returnToBrief;
    private String instagramPublishChannel;
    private long instagramPublishRevision;
    private String instagramPublishBrief;
    private String instagramPublishVersion;
    private OnBackPressedCallback workspaceBack;
    private final Map<String, LinearLayout> draftCards = new HashMap<>();
    private static final int BRIEF_PAGE_SIZE = 20;
    private int briefPage;
    private List<BriefListItem> displayedBriefs = Collections.emptyList();
    private boolean observingNetwork;
    private final ConnectivityManager.NetworkCallback networkCallback =
            new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(android.net.Network network) {
                    postNetworkRefresh();
                }
                @Override public void onLost(android.net.Network network) {
                    postNetworkRefresh();
                }
                @Override public void onCapabilitiesChanged(android.net.Network network,
                        NetworkCapabilities capabilities) {
                    postNetworkRefresh();
                }
            };
    private final Map<Platform, ChannelRepository.Snapshot> selectedTargets =
            new EnumMap<>(Platform.class);
    private final Map<Platform, Scope> pendingTargets = new EnumMap<>(Platform.class);
    private List<ChannelRepository.Snapshot> availableTargets = Collections.emptyList();
    private boolean targetsLoaded;
    private boolean savingBrief;
    private String choosingBriefId;
    private long choosingBriefRevision;
    private boolean loadingBrief;
    private String suspendedChoosingBriefId;
    private long suspendedChoosingBriefRevision;
    private SparseArray<Parcelable> suspendedChoosingInputs;
    private final Map<Platform, Scope> suspendedChoosingTargets = new EnumMap<>(Platform.class);
    private SparseArray<Parcelable> newBriefInputs;
    private final Map<Platform, Scope> newBriefTargets = new EnumMap<>(Platform.class);
    private final Map<Platform, String> connectionErrors = new EnumMap<>(Platform.class);

    static Intent workspaceIntent(Context context, Panel panel) {
        return new Intent(context, MainActivity.class).putExtra(OPEN_PANEL, panel.name());
    }

    static Intent instagramPublishIntent(Context context, String channelId, long revision,
            String briefId, String versionId, String caption) {
        return workspaceIntent(context, Panel.PUBLISH)
                .putExtra(INSTAGRAM_PUBLISH_CHANNEL, channelId)
                .putExtra(INSTAGRAM_PUBLISH_REVISION, revision)
                .putExtra(INSTAGRAM_PUBLISH_BRIEF, briefId)
                .putExtra(INSTAGRAM_PUBLISH_VERSION, versionId)
                .putExtra(INSTAGRAM_PUBLISH_CAPTION, caption);
    }

    /** Bottom navigation from another top level screen returns to the running workspace. */
    public static void openTab(Context context, int button) {
        Panel panel = button == R.id.navDrafts ? Panel.DRAFTS
                : button == R.id.my_channels_button ? Panel.CHANNELS : Panel.HOME;
        context.startActivity(workspaceIntent(context, panel)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    public static void openConnection(Context context, Platform platform) {
        Intent intent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(OPEN_CONNECTION_PLATFORM, platform.name());
        context.startActivity(intent);
    }

    private final ActivityResultLauncher<Intent> suggestions = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                Intent data = result.getData();
                if (result.getResultCode() == RESULT_OK && data != null && !savingBrief) {
                    applySuggestion(data.getStringExtra(TopicSuggestionsActivity.TOPIC),
                            data.getStringExtra(TopicSuggestionsActivity.SOURCE_URL));
                }
            });

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        briefPage = savedInstanceState == null ? 0 : Math.max(0, savedInstanceState.getInt("briefPage", 0));
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyInsets(getWindow(), binding.getRoot(), this::updateBriefPrimaryAction);
        model = new ViewModelProvider(this).get(MainViewModel.class);
        instagramPublishChannel = savedInstanceState == null
                ? getIntent().getStringExtra(INSTAGRAM_PUBLISH_CHANNEL)
                : savedInstanceState.getString(INSTAGRAM_PUBLISH_CHANNEL);
        instagramPublishRevision = savedInstanceState == null
                ? getIntent().getLongExtra(INSTAGRAM_PUBLISH_REVISION, 0)
                : savedInstanceState.getLong(INSTAGRAM_PUBLISH_REVISION);
        instagramPublishBrief = savedInstanceState == null
                ? getIntent().getStringExtra(INSTAGRAM_PUBLISH_BRIEF)
                : savedInstanceState.getString(INSTAGRAM_PUBLISH_BRIEF);
        instagramPublishVersion = savedInstanceState == null
                ? getIntent().getStringExtra(INSTAGRAM_PUBLISH_VERSION)
                : savedInstanceState.getString(INSTAGRAM_PUBLISH_VERSION);
        setupWorkspace(savedInstanceState);
        setupRows();
        setBriefLanguageExpanded(savedInstanceState != null && savedInstanceState.getBoolean("languageExpanded"));
        binding.briefConnect.setOnClickListener(view -> {
            returnToBrief = true;
            showPanel(Panel.CONNECT, true);
        });
        binding.getRoot().addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> updateBriefPrimaryAction());
        clearErrorWhenValid(binding.topicLayout);
        clearErrorWhenValid(binding.goalLayout);
        clearErrorWhenValid(binding.audienceLayout);
        clearErrorWhenValid(binding.toneLayout);
        clearErrorWhenValid(binding.sourceLayout);
        binding.sourceUrlSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!checked) {
                binding.sourceLayout.setError(null);
                model.clearImportState();
            }
        });
        LocaleListCompat appLocales = AppCompatDelegate.getApplicationLocales();
        String uiLanguage = appLocales.isEmpty()
                ? getResources().getConfiguration().locale.getLanguage()
                : appLocales.get(0).getLanguage();
        binding.appLanguageGroup.check("en".equals(uiLanguage)
                ? R.id.appLanguageEn : R.id.appLanguageVi);
        binding.appLanguageGroup.setOnCheckedChangeListener((group, checkedId) -> {
            String tag = checkedId == R.id.appLanguageEn ? "en" : "vi";
            if (!tag.equals(AppCompatDelegate.getApplicationLocales().toLanguageTags())) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag));
            }
        });
        if (savedInstanceState != null) {
            for (Platform platform : Platform.values()) {
                String error = savedInstanceState.getString("connectionError." + platform.name());
                if (error != null) connectionErrors.put(platform, error);
            }
        }
        if (savedInstanceState != null) {
            for (Platform platform : Platform.values()) {
                Scope scope = readTarget(savedInstanceState, "", platform);
                if (scope != null) pendingTargets.put(platform, scope);
            }
        }
        binding.connectFacebookButton.setOnClickListener(view -> startConnection(Platform.FACEBOOK));
        binding.facebookConnectionDetails.setOnClickListener(view -> showConnectionDetails(Platform.FACEBOOK));
        binding.instagramConnectionDetails.setOnClickListener(view -> showConnectionDetails(Platform.INSTAGRAM));
        model.facebookPageCheck().observe(this, result -> {
            renderFacebookConnection();
            renderInstagramControls();
        });
        binding.connectInstagramButton.setOnClickListener(view -> startConnection(Platform.INSTAGRAM));
        model.disconnectState().observe(this, state -> {
            renderFacebookConnection();
            renderInstagramControls();
            int message;
            switch (state) {
                case DONE: message = R.string.channel_disconnected; break;
                case CLEANUP_PENDING: message = R.string.channel_cleanup_pending; break;
                case FAILED: message = R.string.channel_disconnect_failed; break;
                default: return;
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            model.acknowledgeDisconnect();
        });
        model.restoreFailures().observe(this, failures -> {
            renderFacebookConnection();
            renderInstagramControls();
            model.refreshChannelOptions();
        });
        model.channelOptions().observe(this, channels -> {
            targetsLoaded = channels != null;
            availableTargets = channels == null ? Collections.emptyList() : channels;
            renderTargetOptions();
            renderWorkspaceConnections();
            renderFacebookConnection();
            renderInstagramControls();
        });
        model.oauthState().observe(this, state -> {
            if (state.status == MainViewModel.OAuthStatus.AUTHORIZATION_READY) {
                String url = state.value;
                model.consumeAuthorizationUrl();
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
                catch (RuntimeException exception) { showOAuthError(state.provider, "PROVIDER_ERROR"); }
            } else if (state.status == MainViewModel.OAuthStatus.CONNECTED) {
                connectionErrors.remove(provider(state.provider));
                if (!"INSTAGRAM".equals(state.provider)) {
                    Toast.makeText(this, R.string.facebook_connected_short, Toast.LENGTH_SHORT).show();
                }
                model.acknowledgeOAuth();
            } else if (state.status == MainViewModel.OAuthStatus.FAILED) {
                showOAuthError(state.provider, state.value == null ? "PROVIDER_ERROR" : state.value);
                model.acknowledgeOAuth();
            }
            renderFacebookConnection();
            renderInstagramControls();
        });
        setupInstagram();
        if (savedInstanceState == null && instagramPublishChannel != null) {
            binding.instagramCaption.setText(getIntent().getStringExtra(INSTAGRAM_PUBLISH_CAPTION));
        }
        model.drafts().observe(this, drafts -> {
            StringBuilder text = new StringBuilder();
            for (com.socialpilot.app.data.local.DraftEntity draft : drafts) {
                text.append("• ").append(draft.topic == null
                        ? getString(R.string.legacy_empty_topic) : draft.topic).append("\n\n");
            }
            binding.legacyDrafts.setVisibility(text.length() == 0 ? View.GONE : View.VISIBLE);
            binding.legacyDraftList.setText(text.toString().trim());
        });
        model.briefs().observe(this, this::renderBriefs);
        model.saveState().observe(this, state -> {
            savingBrief = state == MainViewModel.SaveState.SAVING;
            setBriefInputsEnabled(!savingBrief);
            renderTargetOptions();
            if (state == MainViewModel.SaveState.SAVED) {
                String id = model.savedBriefId();
                boolean openAi = startAfterSave;
                startAfterSave = false;
                if (suspendedChoosingBriefId != null) {
                    model.acknowledge();
                    restoreSuspendedAssignment();
                    showPanel(Panel.BRIEF, true);
                    if (openAi && id != null) openAgent(id, true);
                    else Toast.makeText(this, R.string.sp_brief_saved, Toast.LENGTH_SHORT).show();
                    return;
                }
                boolean assigned = choosingBriefId != null;
                choosingBriefId = null;
                if (assigned) restoreNewBrief();
                else { clearBriefInputs(); model.clearImportState(); }
                model.acknowledge();
                if (assigned || openAi) {
                    setBriefInputsEnabled(true);
                    if (!assigned) { briefPage = 0; renderBriefs(displayedBriefs); }
                    showPanel(Panel.DRAFTS, true);
                    LinearLayout card = draftCards.get(id);
                    if (card != null) reveal(card.getChildAt(0));
                }
                if (openAi && id != null) openAgent(id, true);
                else Toast.makeText(this, R.string.sp_brief_saved, Toast.LENGTH_SHORT).show();
            } else if (state == MainViewModel.SaveState.FAILED) {
                startAfterSave = false;
                Toast.makeText(this, R.string.save_error, Toast.LENGTH_SHORT).show(); model.acknowledge();
            }
        });
        model.importState().observe(this, state -> {
            if (panel != Panel.BRIEF || !binding.sourceUrlSwitch.isChecked()) {
                binding.inspectSourceButton.setEnabled(true);
                binding.sourceImportStatus.setText("");
                return;
            }
            binding.inspectSourceButton.setEnabled(state.status != MainViewModel.ImportStatus.LOADING);
            if (state.status == MainViewModel.ImportStatus.LOADING) {
                binding.sourceImportStatus.setText(R.string.source_loading);
            } else if (state.status == MainViewModel.ImportStatus.DONE) {
                PublicArticleRepository.Result result = state.result;
                String currentSource = String.valueOf(binding.sourceInput.getText()).trim();
                if (!currentSource.equals(result.requestedUrl)
                        && !currentSource.equals(result.url)) {
                    binding.sourceImportStatus.setText("");
                    return;
                }
                if (result.isSuccess()) {
                    binding.sourceImportStatus.setText(getString(R.string.source_inspected, result.url));
                    if (String.valueOf(binding.sourceInput.getText()).trim()
                            .equals(result.requestedUrl)) {
                        // Keep the exact citation selected by the user, including query/fragment.
                        // Redirect destinations are metadata provenance, not replacement sources.
                        if (String.valueOf(binding.topicInput.getText()).trim().isEmpty()) {
                            String suggestion = result.title.isEmpty() ? result.description
                                    : result.title + (result.description.isEmpty() ? ""
                                    : "\n" + result.description);
                            binding.topicInput.setText(suggestion);
                        }
                    }
                } else {
                    binding.sourceImportStatus.setText(getString(R.string.source_unavailable,
                            importFailureMessage(result.failure)));
                }
            } else {
                binding.sourceImportStatus.setText("");
            }
        });
        binding.inspectSourceButton.setOnClickListener(view -> {
            String url = String.valueOf(binding.sourceInput.getText()).trim();
            if (!binding.sourceUrlSwitch.isChecked() || url.contains("\n")
                    || !validHttpUrl(url)) {
                binding.sourceImportStatus.setText(R.string.source_manual);
                return;
            }
            if (!isOnline()) {
                binding.sourceImportStatus.setText(getString(R.string.source_unavailable,
                        getString(R.string.source_reason_network)));
                return;
            }
            model.inspectSource(url);
        });
        binding.saveButton.setOnClickListener(view -> saveBrief(false));
        binding.createAiDraft.setOnClickListener(view -> saveBrief(true));
        View.OnClickListener openSuggestions = view ->
                suggestions.launch(new Intent(this, TopicSuggestionsActivity.class));
        binding.openSuggestionsButton.setOnClickListener(openSuggestions);
        binding.homeSuggestions.setOnClickListener(openSuggestions);
        binding.draftsCreateBrief.setOnClickListener(view -> showPanel(Panel.BRIEF, true));
        handleOAuthIntent(getIntent());
        if (savedInstanceState == null) handleShareIntent(getIntent());
        showConnection(getIntent());
    }

    private void setupWorkspace(Bundle restored) {
        String route = restored == null ? getIntent().getStringExtra(OPEN_PANEL) : restored.getString(OPEN_PANEL);
        Panel first = Panel.HOME;
        for (Panel candidate : Panel.values()) {
            if (candidate.name().equals(route)) first = candidate;
        }
        returnToWelcome = restored == null ? first == Panel.CONNECT : restored.getBoolean(RETURN_TO_WELCOME);
        returnToBrief = restored != null && restored.getBoolean(BRIEF_CONNECTION);
        startAfterSave = restored != null && restored.getBoolean(START_AFTER_SAVE);
        choosingBriefId = restored == null ? null : restored.getString("choosingBriefId");
        choosingBriefRevision = restored == null ? 0 : restored.getLong("choosingBriefRevision");
        if (restored != null) {
            suspendedChoosingBriefId = restored.getString("suspendedChoosingBriefId");
            suspendedChoosingBriefRevision = restored.getLong("suspendedChoosingBriefRevision");
            suspendedChoosingInputs = restored.getSparseParcelableArray("suspendedChoosingInputs");
            for (Platform platform : Platform.values()) {
                Scope scope = readTarget(restored, "suspendedChoosing.", platform);
                if (scope != null) suspendedChoosingTargets.put(platform, scope);
            }
        }
        if (restored != null) {
            newBriefInputs = restored.getSparseParcelableArray("newBriefInputs");
            for (Platform platform : Platform.values()) {
                Scope scope = readTarget(restored, "newBrief.", platform);
                if (scope != null) newBriefTargets.put(platform, scope);
            }
        }
        workspaceBack = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() {
                if (savingBrief) return;
                if (suspendedChoosingBriefId != null && panel == Panel.BRIEF) {
                    restoreSuspendedAssignment();
                    showPanel(Panel.BRIEF, true);
                    return;
                }
                if (panel == Panel.CONNECT && returnToBrief) {
                    returnToBrief = false;
                    showPanel(Panel.BRIEF, true);
                    return;
                }
                if (choosingBriefId != null && (panel == Panel.CONNECT || panel == Panel.BRIEF)) {
                    choosingBriefId = null;
                    restoreNewBrief();
                    setBriefInputsEnabled(true);
                    showPanel(Panel.DRAFTS, true);
                } else if ((panel == Panel.CONNECT && returnToWelcome)
                        || (panel == Panel.PUBLISH && instagramPublishChannel != null)) finish();
                else showPanel(Panel.HOME, true);
            }
        };
        getOnBackPressedDispatcher().addCallback(this, workspaceBack);
        binding.workspaceHeader.headerBack.setOnClickListener(view -> workspaceBack.handleOnBackPressed());
        binding.workspaceNav.navHome.setOnClickListener(view -> showPanel(Panel.HOME, true));
        binding.workspaceNav.openInbox.setOnClickListener(view -> startActivity(
                new Intent(this, com.socialpilot.app.ui.inbox.InboxActivity.class)));
        binding.workspaceNav.navDrafts.setOnClickListener(view -> showPanel(Panel.DRAFTS, true));
        binding.homeCreateBrief.setOnClickListener(view -> showPanel(Panel.BRIEF, true));
        binding.homeViewDrafts.setOnClickListener(view -> showPanel(Panel.DRAFTS, true));
        binding.homeManageChannels.setOnClickListener(view -> showPanel(Panel.CHANNELS, true));
        binding.workspaceNav.myChannelsButton.setOnClickListener(view -> showPanel(Panel.CHANNELS, true));
        binding.connectOffline.setOnClickListener(view -> {
            if (choosingBriefId != null || returnToBrief) {
                workspaceBack.handleOnBackPressed();
                return;
            }
            WelcomeActivity.markWorkspaceOpened(this);
            returnToWelcome = false;
            showPanel(Panel.BRIEF, true);
        });
        binding.continueConnection.setOnClickListener(view -> {
            if (connectedPlatforms().isEmpty() || loadingBrief) return;
            if (returnToBrief) {
                returnToBrief = false;
                showPanel(Panel.BRIEF, true);
                return;
            }
            if (choosingBriefId != null) {
                openSavedBrief(choosingBriefId);
                return;
            }
            WelcomeActivity.markWorkspaceOpened(this);
            returnToWelcome = false;
            showPanel(Panel.HOME, true);
        });
        showPanel(first, false);
    }

    private void showPanel(Panel next, boolean resetScroll) {
        if (panel == Panel.BRIEF && next != Panel.BRIEF) model.clearImportState();
        if (suspendedChoosingBriefId != null && next != Panel.BRIEF && next != Panel.CONNECT) {
            restoreSuspendedAssignment();
        }
        if (resetScroll) {
            View focused = getCurrentFocus();
            if (focused != null) {
                InputMethodManager ime = getSystemService(InputMethodManager.class);
                if (ime != null) ime.hideSoftInputFromWindow(focused.getWindowToken(), 0);
                focused.clearFocus();
            }
            binding.root.scrollTo(0, 0);
        }
        panel = next;
        binding.homePanel.setVisibility(next == Panel.HOME ? View.VISIBLE : View.GONE);
        boolean topLevel = next == Panel.HOME || next == Panel.DRAFTS || next == Panel.CHANNELS;
        boolean channelsTab = next == Panel.CHANNELS;
        binding.connectPanel.setVisibility(next == Panel.CONNECT || channelsTab ? View.VISIBLE : View.GONE);
        binding.briefLead.setText(choosingBriefId == null ? R.string.sp_brief_hint : R.string.sp_brief_choose_hint);
        binding.briefPanel.setVisibility(next == Panel.BRIEF ? View.VISIBLE : View.GONE);
        binding.draftsPanel.setVisibility(next == Panel.DRAFTS ? View.VISIBLE : View.GONE);
        boolean publishing = next == Panel.PUBLISH;
        binding.publishPanel.setVisibility(publishing ? View.VISIBLE : View.GONE);
        binding.publishFooter.setVisibility(publishing ? View.VISIBLE : View.GONE);
        binding.publishFooterDivider.setVisibility(publishing ? View.VISIBLE : View.GONE);
        binding.settingsPanel.setVisibility(next == Panel.SETTINGS ? View.VISIBLE : View.GONE);
        binding.workspaceNav.getRoot().setVisibility(topLevel ? View.VISIBLE : View.GONE);
        binding.workspaceDivider.setVisibility(topLevel || next == Panel.CONNECT ? View.VISIBLE : View.GONE);
        updateBriefPrimaryAction();
        binding.connectFooter.setVisibility(next == Panel.CONNECT ? View.VISIBLE : View.GONE);
        binding.workspaceNav.navHome.setSelected(next == Panel.HOME);
        binding.workspaceNav.navDrafts.setSelected(next == Panel.DRAFTS);
        binding.workspaceNav.myChannelsButton.setSelected(channelsTab);
        binding.workspaceHeader.headerTitle.setText(next == Panel.HOME ? R.string.app_name
                : next == Panel.BRIEF && choosingBriefId != null ? R.string.brief_choose_channels_title : next.title);
        binding.workspaceHeader.headerLogo.setVisibility(next == Panel.HOME ? View.VISIBLE : View.GONE);
        PrototypeChrome.showBack(binding.workspaceHeader, !topLevel);
        binding.workspaceHeader.headerAction.setVisibility(next == Panel.HOME || channelsTab
                ? View.VISIBLE : View.GONE);
        binding.workspaceHeader.headerAction.setText(channelsTab ? R.string.sp_connect_manage : R.string.sp_settings);
        binding.workspaceHeader.headerAction.setOnClickListener(view -> {
            if (panel == Panel.CHANNELS) openChannels();
            else showPanel(Panel.SETTINGS, true);
        });
        ViewCompat.setAccessibilityPaneTitle(binding.root, getString(next.title));
        workspaceBack.setEnabled(next != Panel.HOME);
        renderWorkspaceConnections();
    }

    private EnumMap<Platform, Snapshot> connectedPlatforms() {
        EnumMap<Platform, Snapshot> connected = new EnumMap<>(Platform.class);
        for (Snapshot channel : availableTargets) {
            Platform platform = channel.info.platform;
            if ((platform == Platform.FACEBOOK || platform == Platform.INSTAGRAM)
                    && selectable(channel) && !connected.containsKey(platform)) {
                connected.put(platform, channel);
            }
        }
        return connected;
    }

    private void renderWorkspaceConnections() {
        EnumMap<Platform, Snapshot> connected = connectedPlatforms();
        int count = connected.size();
        binding.continueConnection.setEnabled(count != 0);
        binding.continueConnection.setText(choosingBriefId != null || returnToBrief
                ? R.string.brief_return_to_channels : R.string.sp_connect_continue);
        String lead = panel == Panel.CHANNELS ? getString(R.string.sp_connect_summary, count)
                : getString(R.string.sp_connect_min);
        if (!lead.contentEquals(binding.connectLead.getText())) binding.connectLead.setText(lead);
        binding.connectFooterNote.setText(count == 0 ? R.string.sp_connect_need_one
                : count > 1 ? R.string.sp_home_with_channels
                : connected.containsKey(Platform.FACEBOOK) ? R.string.sp_home_with_facebook : R.string.sp_home_with_instagram);
        binding.connectOffline.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        binding.connectOffline.setText(choosingBriefId != null || returnToBrief ? R.string.sp_back : R.string.sp_intro_offline);
        binding.briefConnect.setVisibility(count < 2 ? View.VISIBLE : View.GONE);
        binding.homeIntroHint.setText(count == 0 ? R.string.sp_home_offline_hint : R.string.sp_home_hint);
        binding.homeConnections.removeAllViews();
        binding.homeManageChannels.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        if (count == 0) {
            LinearLayout empty = UiKit.column(binding.homeConnections, 12);
            empty.setPadding(0, 0, 0, UiKit.dp(this, 16));
            UiKit.text(empty, R.style.TextAppearance_SocialPilot_Lead, getString(R.string.sp_home_no_channels));
            UiKit.outline(empty, getString(R.string.sp_intro_start), R.drawable.sp_nav_channels,
                    view -> showPanel(Panel.CONNECT, true));
        }
        for (Snapshot channel : connected.values()) {
            UiKit.setChannelIcon(UiKit.linkRow(binding.homeConnections, 0, channel.info.displayName,
                    channelName(channel.info.platform.name()), view -> showPanel(Panel.CHANNELS, true)),
                    channel.info.platform == Platform.INSTAGRAM);
        }
        binding.openChannelAccounts.rowSubtitle.setText(getString(R.string.sp_connect_summary, count));
        binding.openChannelAccounts.rowSubtitle.setVisibility(View.VISIBLE);
    }

    private void setupRows() {
        UiKit.bindRow(binding.homeMetrics, R.drawable.sp_chart, getString(R.string.analytics_title), null,
                view -> startActivity(new Intent(this, AnalyticsDashboardActivity.class)));
        UiKit.bindRow(binding.briefLanguageToggle, R.drawable.sp_globe, getString(R.string.sp_brief_language_source),
                null, view -> setBriefLanguageExpanded(binding.briefLanguageFields.getVisibility() != View.VISIBLE));
        UiKit.bindRow(binding.openAiKeysButton, R.drawable.sp_spark, getString(R.string.ai_keys_title),
                getString(R.string.sp_settings_ai_hint), view -> startActivity(new Intent(this, AiKeysActivity.class)));
        UiKit.bindRow(binding.openDashboardButton, R.drawable.sp_chart, getString(R.string.analytics_title), null,
                view -> startActivity(new Intent(this, AnalyticsDashboardActivity.class)));
        UiKit.bindRow(binding.openWeeklyReport, R.drawable.sp_nav_drafts, getString(R.string.report_title), null,
                view -> startActivity(new Intent(this, com.socialpilot.app.ui.report.WeeklyReportActivity.class)));
        UiKit.bindRow(binding.openChannelAccounts, R.drawable.sp_nav_channels, getString(R.string.my_channels), null,
                view -> openChannels());
    }

    private void renderBriefs(List<BriefListItem> briefs) {
        displayedBriefs = List.copyOf(briefs);
        briefPage = Math.min(briefPage, Math.max(0, (briefs.size() - 1) / BRIEF_PAGE_SIZE));
        int start = briefPage * BRIEF_PAGE_SIZE;
        binding.homeBriefs.removeAllViews();
        binding.briefEditorList.removeAllViews();
        draftCards.clear();
        binding.draftList.setVisibility(briefs.isEmpty() ? View.VISIBLE : View.GONE);
        binding.homeViewDrafts.setVisibility(briefs.isEmpty() ? View.GONE : View.VISIBLE);
        if (briefs.isEmpty()) {
            UiKit.text(binding.homeBriefs, R.style.TextAppearance_SocialPilot_Lead, getString(R.string.home_briefs_empty));
        }
        for (int i = 0; i < briefs.size(); i++) {
            BriefListItem item = briefs.get(i);
            if (i < 3) {
                UiKit.linkRow(binding.homeBriefs, R.drawable.sp_nav_drafts, item.brief.topic, briefSummary(item), view -> {
                    showPanel(Panel.DRAFTS, true);
                    briefPage = 0;
                    renderBriefs(displayedBriefs);
                    LinearLayout card = draftCards.get(item.brief.briefId);
                    if (card != null) reveal(card.getChildAt(0));
                });
            }
            if (i < start || i >= start + BRIEF_PAGE_SIZE) continue;
            LinearLayout card = UiKit.card(binding.briefEditorList);
            card.setTag("briefCard:" + item.brief.briefId);
            draftCards.put(item.brief.briefId, card);
            UiKit.text(card, R.style.TextAppearance_SocialPilot_Section, item.brief.topic);
            renderDraftChannels(card, item);
            TextView details = UiKit.text(card, R.style.TextAppearance_SocialPilot_Support, briefDetails(item));
            details.setLineSpacing(UiKit.dp(this, 3), 1);
            details.setVisibility(View.GONE);
            LinearLayout actions = UiKit.row(card, 8);
            PrototypeChrome.stackAtLargeText(actions);
            addDraftActions(actions, item);
            LinearLayout quiet = UiKit.cardActions(card);
            if (hasEveryDraft(item)) {
                // Nothing left to write, but the run and its session log stay one tap away.
                UiKit.textButton(quiet, getString(R.string.sp_agent_title), 0, view -> openAgent(item.brief.briefId, false));
            }
            MaterialButton toggle = UiKit.textButton(quiet, getString(R.string.sp_brief_show_details), 0, null);
            toggle.setOnClickListener(view -> {
                boolean show = details.getVisibility() != View.VISIBLE;
                details.setVisibility(show ? View.VISIBLE : View.GONE);
                toggle.setText(show ? R.string.sp_brief_hide_details : R.string.sp_brief_show_details);
            });
        }
        if (briefs.size() > BRIEF_PAGE_SIZE) {
            LinearLayout paging = new LinearLayout(this);
            paging.setOrientation(LinearLayout.VERTICAL);
            binding.briefEditorList.addView(paging);
            addLabel(paging, getString(R.string.brief_page_status, briefPage + 1,
                    (briefs.size() + BRIEF_PAGE_SIZE - 1) / BRIEF_PAGE_SIZE), false);
            MaterialButton previous = addTextAction(paging, getString(R.string.brief_previous_page));
            previous.setTag("briefPreviousPage"); previous.setEnabled(briefPage > 0);
            previous.setOnClickListener(view -> { briefPage--; renderBriefs(displayedBriefs); reveal(binding.briefEditorList.getChildAt(0)); });
            MaterialButton next = addTextAction(paging, getString(R.string.brief_next_page));
            next.setTag("briefNextPage"); next.setEnabled(start + BRIEF_PAGE_SIZE < briefs.size());
            next.setOnClickListener(view -> { briefPage++; renderBriefs(displayedBriefs); reveal(binding.briefEditorList.getChildAt(0)); });
        }
    }

    private void renderDraftChannels(LinearLayout card, BriefListItem item) {
        if (item.targets.isEmpty()) {
            UiKit.text(card, R.style.TextAppearance_SocialPilot_Support, getString(R.string.sp_draft_without_targets));
            return;
        }
        LinearLayout channels = UiKit.column(card, 8);
        for (BriefTargetEntity target : item.targets) {
            LinearLayout row = UiKit.row(channels, 8);
            row.addView(PrototypeChrome.channelTile(this, "INSTAGRAM".equals(target.platform), 24));
            UiKit.grow(UiKit.text(row, R.style.TextAppearance_SocialPilot_Body, channelName(target.platform)));
            boolean approved = target.currentVersionId != null && target.currentVersionId.equals(target.approvedVersionId);
            boolean empty = target.currentVersionId == null;
            UiKit.setBadge(UiKit.badge(row), approved ? UiKit.Tone.OK : empty ? UiKit.Tone.PLAIN : UiKit.Tone.INFO,
                    approved ? R.drawable.sp_check : empty ? 0 : R.drawable.sp_clock, getString(briefStatus(target)));
            ViewCompat.setScreenReaderFocusable(row, true);
        }
    }

    private static boolean hasEveryDraft(BriefListItem item) {
        for (BriefTargetEntity target : item.targets) if (target.currentVersionId == null) return false;
        return !item.targets.isEmpty();
    }

    /** The editor switches channels itself, so one button opens it on the first saved version. */
    private void addDraftActions(LinearLayout actions, BriefListItem item) {
        if (item.targets.isEmpty()) {
            UiKit.primary(actions, getString(R.string.brief_choose_channels), 0,
                    view -> chooseBriefChannels(item.brief.briefId));
            return;
        }
        BriefTargetEntity saved = null;
        for (BriefTargetEntity target : item.targets) {
            if (target.currentVersionId != null && saved == null) saved = target;
        }
        if (saved != null) {
            String channelId = saved.channelId;
            UiKit.primary(actions, getString(R.string.sp_draft_open), 0, view -> startActivity(
                    new Intent(this, EditorPreviewActivity.class)
                            .putExtra(EditorPreviewActivity.BRIEF_ID, item.brief.briefId)
                            .putExtra(EditorPreviewActivity.CHANNEL_ID, channelId)
                            .putExtra(EditorPreviewActivity.SHOW_PREVIEW, true)));
        }
        if (!hasEveryDraft(item)) {
            UiKit.outline(actions, getString(R.string.sp_agent_title), R.drawable.sp_spark,
                    view -> openAgent(item.brief.briefId, false));
        }
    }

    private String briefSummary(BriefListItem item) {
        if (item.targets.isEmpty()) return getString(R.string.sp_draft_without_targets);
        List<String> channels = new ArrayList<>();
        for (BriefTargetEntity target : item.targets) {
            channels.add(getString(R.string.sp_draft_channel_status, channelName(target.platform),
                    getString(briefStatus(target))));
        }
        return TextUtils.join("\n", channels);
    }

    private void chooseBriefChannels(String briefId) {
        if (loadingBrief) return;
        choosingBriefId = briefId;
        if (connectedPlatforms().isEmpty()) showPanel(Panel.CONNECT, true);
        else openSavedBrief(briefId);
    }

    private void openSavedBrief(String briefId) {
        loadingBrief = true;
        model.loadBrief(briefId, snapshot -> {
            loadingBrief = false;
            if (isFinishing() || isDestroyed() || !briefId.equals(choosingBriefId)) return;
            if (snapshot == null || !snapshot.targets.isEmpty()) {
                choosingBriefId = null;
                showPanel(Panel.DRAFTS, true);
                Toast.makeText(this, R.string.brief_channels_changed, Toast.LENGTH_LONG).show();
                return;
            }
            rememberNewBrief();
            clearBriefInputs();
            choosingBriefRevision = snapshot.brief.updatedAt;
            binding.topicInput.setText(snapshot.brief.topic);
            binding.goalInput.setText(snapshot.brief.goal);
            binding.audienceInput.setText(snapshot.brief.audience);
            binding.toneInput.setText(snapshot.brief.tone);
            binding.contentLanguageGroup.check("en".equals(snapshot.brief.contentLanguage)
                    ? R.id.contentLanguageEn : R.id.contentLanguageVi);
            List<String> sources = new ArrayList<>();
            boolean urlsOnly = !snapshot.sources.isEmpty();
            for (BriefSourceEntity source : snapshot.sources) {
                sources.add(source.value);
                urlsOnly &= "URL".equals(source.kind);
            }
            binding.sourceInput.setText(TextUtils.join("\n", sources));
            binding.sourceUrlSwitch.setChecked(urlsOnly);
            showPanel(Panel.BRIEF, true);
            setBriefInputsEnabled(true);
            renderTargetOptions();
        });
    }

    private void rememberNewBrief() {
        newBriefInputs = new SparseArray<>();
        binding.briefPanel.saveHierarchyState(newBriefInputs);
        newBriefTargets.putAll(pendingTargets);
        for (Map.Entry<Platform, Snapshot> entry : selectedTargets.entrySet()) {
            newBriefTargets.put(entry.getKey(), entry.getValue().scope);
        }
    }

    private void restoreNewBrief() {
        if (newBriefInputs == null) return;
        clearBriefInputs();
        binding.briefPanel.restoreHierarchyState(newBriefInputs);
        newBriefInputs = null;
        pendingTargets.putAll(newBriefTargets);
        newBriefTargets.clear();
        renderTargetOptions();
    }

    private static Scope readTarget(Bundle bundle, String prefix, Platform platform) {
        String id = bundle.getString(prefix + "target." + platform.name());
        long revision = bundle.getLong(prefix + "targetRevision." + platform.name(), 0);
        return id == null || revision <= 0 ? null : new Scope(platform.name(), id, revision);
    }

    private static void writeTarget(Bundle bundle, String prefix, Platform platform, Scope scope) {
        bundle.putString(prefix + "target." + platform.name(), scope.channelId);
        bundle.putLong(prefix + "targetRevision." + platform.name(), scope.connectionRevision);
    }

    private void clearBriefInputs() {
        binding.topicInput.setText("");
        binding.goalInput.setText("");
        binding.audienceInput.setText("");
        binding.toneInput.setText("");
        binding.sourceInput.setText("");
        binding.sourceUrlSwitch.setChecked(false);
        pendingTargets.clear();
        selectedTargets.clear();
        renderTargetOptions();
    }

    private String briefDetails(BriefListItem item) {
        List<String> lines = new ArrayList<>();
        lines.add(getString(R.string.goal_hint) + " · " + item.brief.goal);
        lines.add(getString(R.string.audience_hint) + " · " + item.brief.audience);
        lines.add(getString(R.string.tone_hint) + " · " + item.brief.tone);
        lines.add(getString(R.string.content_language) + " · " + item.brief.contentLanguage);
        List<BriefSourceEntity> sources = new ArrayList<>(item.sources);
        Collections.sort(sources, (a, b) -> Integer.compare(a.position, b.position));
        for (BriefSourceEntity source : sources) {
            lines.add(getString(R.string.sources_title) + " · " + source.value);
        }
        return TextUtils.join("\n", lines);
    }

    private static int briefStatus(BriefTargetEntity target) {
        if (target.currentVersionId == null) return R.string.sp_draft_no_version;
        return target.currentVersionId.equals(target.approvedVersionId)
                ? R.string.sp_editor_approved : R.string.sp_editor_draft;
    }

    private String channelName(String platform) {
        if (Platform.FACEBOOK.name().equals(platform)) return getString(R.string.agent_facebook);
        if (Platform.INSTAGRAM.name().equals(platform)) return getString(R.string.agent_instagram);
        return platform;
    }

    private TextView addLabel(LinearLayout parent, String label, boolean heading) {
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextAppearance(heading ? R.style.TextAppearance_SocialPilot_Section : R.style.TextAppearance_SocialPilot_Support);
        ViewCompat.setAccessibilityHeading(text, heading);
        parent.addView(text);
        return text;
    }

    private MaterialButton addTextAction(LinearLayout parent, String label) {
        MaterialButton button = (MaterialButton) getLayoutInflater()
                .inflate(R.layout.item_workspace_text_action, parent, false);
        button.setText(label);
        parent.addView(button, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return button;
    }

    private void openAgent(String briefId, boolean startNow) {
        startActivity(new Intent(this, AgentRunActivity.class)
                .putExtra(AgentRunActivity.BRIEF_ID, briefId).putExtra(AgentRunActivity.START_NOW, startNow));
    }

    private void openChannels() {
        startActivity(new Intent(this, MyChannelsActivity.class));
    }

    private void reveal(View child) {
        child.post(() -> {
            if (!child.isShown()) return;
            ScrollView scroll = binding.root;
            Rect bounds = new Rect();
            child.getDrawingRect(bounds);
            scroll.offsetDescendantRectToMyCoords(child, bounds);
            scroll.scrollTo(0, Math.max(0, bounds.centerY() - scroll.getHeight() / 2));
        });
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("briefPage", briefPage);
        outState.putString(OPEN_PANEL, panel.name());
        outState.putBoolean(START_AFTER_SAVE, startAfterSave);
        outState.putBoolean(RETURN_TO_WELCOME, returnToWelcome);
        outState.putString(INSTAGRAM_PUBLISH_CHANNEL, instagramPublishChannel);
        outState.putLong(INSTAGRAM_PUBLISH_REVISION, instagramPublishRevision);
        outState.putString(INSTAGRAM_PUBLISH_BRIEF, instagramPublishBrief);
        outState.putString(INSTAGRAM_PUBLISH_VERSION, instagramPublishVersion);
        outState.putBoolean(BRIEF_CONNECTION, returnToBrief);
        outState.putBoolean("languageExpanded", binding.briefLanguageFields.getVisibility() == View.VISIBLE);
        outState.putString("choosingBriefId", choosingBriefId);
        outState.putLong("choosingBriefRevision", choosingBriefRevision);
        outState.putString("suspendedChoosingBriefId", suspendedChoosingBriefId);
        outState.putLong("suspendedChoosingBriefRevision", suspendedChoosingBriefRevision);
        if (suspendedChoosingInputs != null) {
            outState.putSparseParcelableArray("suspendedChoosingInputs", suspendedChoosingInputs);
        }
        for (Map.Entry<Platform, Scope> target : suspendedChoosingTargets.entrySet()) {
            writeTarget(outState, "suspendedChoosing.", target.getKey(), target.getValue());
        }
        for (Map.Entry<Platform, String> error : connectionErrors.entrySet()) {
            outState.putString("connectionError." + error.getKey().name(), error.getValue());
        }
        if (newBriefInputs != null) outState.putSparseParcelableArray("newBriefInputs", newBriefInputs);
        for (Map.Entry<Platform, Scope> target : newBriefTargets.entrySet()) {
            writeTarget(outState, "newBrief.", target.getKey(), target.getValue());
        }
        for (Map.Entry<Platform, Scope> target : pendingTargets.entrySet()) {
            writeTarget(outState, "", target.getKey(), target.getValue());
        }
        for (Map.Entry<Platform, Snapshot> target : selectedTargets.entrySet()) {
            writeTarget(outState, "", target.getKey(), target.getValue().scope);
        }
        super.onSaveInstanceState(outState);
    }

    private void setBriefInputsEnabled(boolean enabled) {
        boolean editable = enabled && choosingBriefId == null;
        binding.topicInput.setEnabled(editable);
        binding.goalInput.setEnabled(editable);
        binding.audienceInput.setEnabled(editable);
        binding.toneInput.setEnabled(editable);
        binding.sourceInput.setEnabled(editable);
        binding.openSuggestionsButton.setEnabled(editable);
        binding.sourceUrlSwitch.setEnabled(editable);
        binding.contentLanguageVi.setEnabled(editable);
        binding.contentLanguageEn.setEnabled(editable);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && Intent.ACTION_SEND.equals(intent.getAction())) {
            handleShareIntent(intent); return;
        }
        setIntent(intent); handleOAuthIntent(intent);
        showRequestedTab(intent);
        showConnection(intent);
    }

    /** Only tabs: every other panel belongs to a flow that starts its own screen. */
    private void showRequestedTab(Intent intent) {
        String route = intent.getStringExtra(OPEN_PANEL);
        for (Panel tab : new Panel[] {Panel.HOME, Panel.DRAFTS, Panel.CHANNELS}) {
            if (tab.name().equals(route) && !savingBrief) showPanel(tab, true);
        }
    }

    private void showConnection(Intent intent) {
        String platform = intent.getStringExtra(OPEN_CONNECTION_PLATFORM);
        intent.removeExtra(OPEN_CONNECTION_PLATFORM);
        View button;
        if (Platform.FACEBOOK.name().equals(platform)) {
            button = binding.facebookPageStatus;
        } else if (Platform.INSTAGRAM.name().equals(platform)) {
            button = binding.instagramAccountStatus;
        } else {
            return;
        }
        showPanel(Panel.CONNECT, false);
        reveal(button);
    }

    private void handleShareIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        String mime = intent.getType();
        String text = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (!"text/plain".equals(mime)) {
            Toast.makeText(this, R.string.share_invalid_type, Toast.LENGTH_LONG).show();
            return;
        }
        String url = SharedUrlParser.firstPublicWebUrl(text);
        if (url == null) {
            Toast.makeText(this, R.string.share_invalid_url, Toast.LENGTH_LONG).show();
            return;
        }
        String existing = String.valueOf(binding.sourceInput.getText()).trim();
        if (choosingBriefId == null && !existing.isEmpty() && (!binding.sourceUrlSwitch.isChecked()
                || !existing.equals(url))) {
            new MaterialAlertDialogBuilder(this).setMessage(R.string.share_replace_source)
                    .setPositiveButton(R.string.share_replace, (dialog, which) -> applySharedUrl(url))
                    .setNegativeButton(android.R.string.cancel, null).show();
        } else {
            applySharedUrl(url);
        }
    }

    private void suspendAssignmentForIncomingBrief() {
        if (choosingBriefId != null) {
            suspendedChoosingBriefId = choosingBriefId;
            suspendedChoosingBriefRevision = choosingBriefRevision;
            suspendedChoosingInputs = new SparseArray<>();
            binding.briefPanel.saveHierarchyState(suspendedChoosingInputs);
            suspendedChoosingTargets.clear();
            suspendedChoosingTargets.putAll(pendingTargets);
            for (Map.Entry<Platform, Snapshot> target : selectedTargets.entrySet()) {
                suspendedChoosingTargets.put(target.getKey(), target.getValue().scope);
            }
            choosingBriefId = null;
            clearBriefInputs();
            setBriefInputsEnabled(true);
        }
    }

    private void applySharedUrl(String url) {
        suspendAssignmentForIncomingBrief();
        showPanel(Panel.BRIEF, true);
        setBriefLanguageExpanded(true);
        model.clearImportState();
        binding.sourceUrlSwitch.setChecked(true);
        binding.sourceInput.setText(url);
        binding.sourceLayout.setError(null);
        reveal(binding.sourceInput);
        Toast.makeText(this, R.string.share_ready, Toast.LENGTH_SHORT).show();
    }

    private void applySuggestion(String topic, String url) {
        if (topic == null || topic.trim().isEmpty() || !validHttpUrl(url)) return;
        Runnable apply = () -> {
            suspendAssignmentForIncomingBrief();
            showPanel(Panel.BRIEF, true);
            setBriefLanguageExpanded(true);
            binding.topicInput.setText(topic);
            binding.sourceUrlSwitch.setChecked(true);
            binding.sourceInput.setText(url);
            binding.topicLayout.setError(null);
            binding.sourceLayout.setError(null);
            reveal(binding.sourceInput);
        };
        if (binding.topicInput.length() > 0 || binding.sourceInput.length() > 0) {
            new MaterialAlertDialogBuilder(this).setMessage(R.string.suggestions_replace)
                    .setPositiveButton(R.string.suggestions_replace_yes, (dialog, which) -> apply.run())
                    .setNegativeButton(android.R.string.cancel, null).show();
        } else {
            apply.run();
        }
    }

    private void restoreSuspendedAssignment() {
        model.clearImportState();
        clearBriefInputs();
        choosingBriefId = suspendedChoosingBriefId;
        choosingBriefRevision = suspendedChoosingBriefRevision;
        if (suspendedChoosingInputs != null) binding.briefPanel.restoreHierarchyState(suspendedChoosingInputs);
        pendingTargets.putAll(suspendedChoosingTargets);
        suspendedChoosingBriefId = null;
        suspendedChoosingInputs = null;
        suspendedChoosingTargets.clear();
        setBriefInputsEnabled(true);
        renderTargetOptions();
    }

    private String importFailureMessage(PublicArticleRepository.Failure failure) {
        switch (failure) {
            case INVALID_URL: return getString(R.string.source_reason_invalid);
            case PRIVATE_HOST: return getString(R.string.source_reason_private);
            case LOGIN_REQUIRED: return getString(R.string.source_reason_login);
            case PAYWALL: return getString(R.string.source_reason_paywall);
            case RATE_LIMIT: return getString(R.string.source_reason_rate);
            case NON_HTML: return getString(R.string.source_reason_non_html);
            case TOO_LARGE: return getString(R.string.source_reason_too_large);
            case EMPTY_METADATA: return getString(R.string.source_reason_empty);
            case REDIRECT_LIMIT: return getString(R.string.source_reason_redirect);
            case HTTP_ERROR: return getString(R.string.source_reason_http);
            default: return getString(R.string.source_reason_network);
        }
    }



    private void handleOAuthIntent(Intent intent) {
        if (intent == null || intent.getData() == null) return;
        Uri data = intent.getData();
        if (!"socialpilot".equals(data.getScheme())) return;
        intent.setData(null);
        model.handleFacebookCallback(data);
    }

    private static Platform provider(String name) {
        if (Platform.FACEBOOK.name().equals(name)) return Platform.FACEBOOK;
        if (Platform.INSTAGRAM.name().equals(name)) return Platform.INSTAGRAM;
        return null;
    }

    private void startConnection(Platform platform) {
        connectionErrors.remove(platform);
        if (platform == Platform.INSTAGRAM) model.connectInstagram();
        else model.connectFacebook();
    }

    private void showOAuthError(String name, String code) {
        Platform platform = provider(name);
        if (platform == null) {
            Toast.makeText(this, getString(R.string.oauth_error, code), Toast.LENGTH_LONG).show();
            return;
        }
        connectionErrors.put(platform, code);
        renderConnectionError(platform);
        if (panel == Panel.CONNECT || panel == Panel.CHANNELS) {
            reveal(platform == Platform.INSTAGRAM ? binding.instagramConnectMessage : binding.facebookConnectMessage);
        } else {
            Toast.makeText(this, connectionError(platform, code), Toast.LENGTH_LONG).show();
        }
    }

    private String connectionError(Platform platform, String code) {
        if (FacebookOAuthCoordinator.GRANT_EXPIRED.equals(code)) return getString(R.string.oauth_grant_expired);
        int message = "ACCESS_DENIED".equals(code) || "PERMISSION_REQUIRED".equals(code)
                ? R.string.connect_permission_denied : "NETWORK_ERROR".equals(code)
                ? R.string.connect_network_error : R.string.connect_provider_error;
        return getString(message, channelName(platform.name()));
    }

    private void renderConnectionError(Platform platform) {
        TextView message = platform == Platform.INSTAGRAM
                ? binding.instagramConnectMessage : binding.facebookConnectMessage;
        String code = connectionErrors.get(platform);
        message.setVisibility(code == null ? View.GONE : View.VISIBLE);
        if (code != null) {
            String text = connectionError(platform, code);
            if (!text.contentEquals(message.getText())) message.setText(text);
        }
    }

    private void showConnectionDetails(Platform platform) {
        Snapshot account = model.selectedChannel(platform);
        if (account == null) return;
        String unknown = getString(R.string.instagram_expiry_unknown);
        String content = getString(R.string.channel_connection_detail_values,
                account.info.externalAccountId,
                account.grantedScopes.isEmpty() ? unknown : TextUtils.join(", ", account.grantedScopes),
                account.expiresAt == null ? unknown : account.expiresAt,
                account.graphApiVersion == null ? unknown : account.graphApiVersion);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        int padding = PrototypeChrome.dp(this, 20);
        actions.setPadding(padding, padding, padding, padding);
        addLabel(actions, account.info.displayName, true);
        addLabel(actions, content, false);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(actions);
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.channel_connection_details).setView(scroll)
                .setNegativeButton(R.string.sp_close, null).create();
        if (platform == Platform.FACEBOOK && binding.connectFacebookButton.isEnabled()
                && model.connectedPageSummary() != null) {
            addTextAction(actions, getString(R.string.sp_connect_check)).setOnClickListener(view -> {
                dialog.dismiss();
                model.checkFacebookPage();
            });
        }
        View source = platform == Platform.FACEBOOK ? binding.connectFacebookButton : binding.connectInstagramButton;
        MaterialButton reconnect = addTextAction(actions, getString(platform == Platform.FACEBOOK
                ? R.string.sp_reconnect_facebook : R.string.sp_reconnect_instagram));
        reconnect.setEnabled(source.isEnabled());
        reconnect.setOnClickListener(view -> {
            dialog.dismiss();
            startConnection(platform);
        });
        MaterialButton disconnect = addTextAction(actions, getString(R.string.channel_disconnect));
        disconnect.setEnabled(model.disconnectState().getValue() != MainViewModel.DisconnectState.WORKING
                && !oauthInProgress());
        disconnect.setOnClickListener(view -> {
            dialog.dismiss();
            confirmDisconnect(platform);
        });
        dialog.show();
    }

    private boolean oauthInProgress() {
        MainViewModel.OAuthUiState oauth = model.oauthState().getValue();
        return oauth != null && (oauth.status == MainViewModel.OAuthStatus.STARTING
                || oauth.status == MainViewModel.OAuthStatus.AUTHORIZATION_READY
                || oauth.status == MainViewModel.OAuthStatus.EXCHANGING);
    }

    private boolean isConnecting(Platform platform) {
        MainViewModel.OAuthUiState oauth = model.oauthState().getValue();
        return oauthInProgress() && oauth != null && platform == provider(oauth.provider);
    }

    private void renderConnectionCard(Platform platform, Snapshot account, boolean usable) {
        boolean instagram = platform == Platform.INSTAGRAM;
        TextView name = instagram ? binding.instagramConnectAccount : binding.facebookConnectAccount;
        TextView status = instagram ? binding.instagramAccountStatus : binding.facebookPageStatus;
        MaterialButton connect = instagram ? binding.connectInstagramButton : binding.connectFacebookButton;
        MaterialButton details = instagram ? binding.instagramConnectionDetails : binding.facebookConnectionDetails;
        name.setText(account == null ? getString(instagram ? R.string.sp_connect_instagram
                : R.string.sp_connect_facebook) : account.info.displayName);
        String error = connectionErrors.get(platform);
        boolean connecting = isConnecting(platform);
        boolean issue = error != null || account != null && !usable;
        if (error != null) {
            status.setText("ACCESS_DENIED".equals(error) || "PERMISSION_REQUIRED".equals(error)
                    ? R.string.sp_connect_denied : R.string.sp_connect_failed);
        } else if (connecting) {
            status.setText(R.string.sp_connect_pending);
        } else if (usable && (platform == Platform.INSTAGRAM
                || model.currentFacebookPageCheck() == PageCheck.VERIFIED
                || model.currentFacebookPageCheck() == PageCheck.IDLE)) {
            status.setText(R.string.sp_connected);
        }
        UiKit.setBadge(status, issue ? UiKit.Tone.WARN : usable ? UiKit.Tone.OK : UiKit.Tone.PLAIN,
                issue ? R.drawable.sp_warn : usable && !connecting ? R.drawable.sp_check : 0, status.getText());
        connect.setVisibility(!usable || issue || connecting ? View.VISIBLE : View.GONE);
        details.setVisibility(account == null ? View.GONE : View.VISIBLE);
    }


    private void confirmDisconnect(Platform platform) {
        Snapshot channel = model.selectedChannel(platform);
        if (channel == null) return;
        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.channel_disconnect_title, channel.info.displayName))
                .setMessage(platform == Platform.INSTAGRAM
                        ? R.string.instagram_disconnect_summary : R.string.channel_disconnect_summary)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.channel_disconnect, (window, action) -> model.disconnect(channel.scope, false));
        if (platform == Platform.INSTAGRAM) {
            dialog.setNeutralButton(R.string.channel_disconnect_erase,
                    (window, action) -> model.disconnect(channel.scope, true));
        }
        dialog.show();
    }

    private void renderFacebookConnection() {
        Snapshot account = model.selectedChannel(Platform.FACEBOOK);
        String page = account == null || model.connectedPageSummary() == null ? null : account.info.displayName;
        renderConnectionError(Platform.FACEBOOK);
        PageCheck check = model.currentFacebookPageCheck();
        String reconnectingPage = model.facebookPageRequiringReconnect();
        if (account != null && !selectable(account)) {
            binding.facebookPageStatus.setText(getString(R.string.facebook_page_reconnect, account.info.displayName));
        } else if (reconnectingPage != null) {
            binding.facebookPageStatus.setText(getString(R.string.facebook_page_reconnect, reconnectingPage));
        } else if (page == null && check == PageCheck.RECONNECT) {
            binding.facebookPageStatus.setText(R.string.facebook_reconnect);
        } else if (check == PageCheck.CHECKING) {
            binding.facebookPageStatus.setText(R.string.facebook_checking);
        } else if (page == null) {
            binding.facebookPageStatus.setText(model.restoreFailures().getValue() == null
                    ? R.string.social_connections_loading
                    : model.restoreFailed(Platform.FACEBOOK)
                            ? R.string.facebook_restore_failed : R.string.facebook_not_connected);
        } else if (check == PageCheck.VERIFIED) {
            binding.facebookPageStatus.setText(getString(R.string.facebook_verified, page));
        } else if (check == PageCheck.FAILED) {
            binding.facebookPageStatus.setText(getString(R.string.facebook_check_failed, page));
        } else if (check == PageCheck.PERMISSION_REQUIRED) {
            binding.facebookPageStatus.setText(getString(R.string.facebook_check_permission, page));
        } else {
            binding.facebookPageStatus.setText(getString(R.string.facebook_connected, page));
        }
        renderConnectionCard(Platform.FACEBOOK, account, page != null && selectable(account));
    }

    @Override protected void onStart() {
        super.onStart();
        ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (manager != null) {
            try {
                manager.registerNetworkCallback(new NetworkRequest.Builder()
                        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                        networkCallback);
                observingNetwork = true;
            } catch (RuntimeException ignored) {
                observingNetwork = false;
            }
        }
        refreshNetworkStatus();
    }

    @Override protected void onStop() {
        if (observingNetwork) {
            ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (manager != null) manager.unregisterNetworkCallback(networkCallback);
            observingNetwork = false;
        }
        super.onStop();
    }

    private void postNetworkRefresh() {
        new Handler(Looper.getMainLooper()).post(this::refreshNetworkStatus);
    }

    private boolean isOnline() {
        ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkCapabilities caps = manager == null ? null : manager.getNetworkCapabilities(manager.getActiveNetwork());
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private void refreshNetworkStatus() {
        ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        NetworkCapabilities capabilities = manager == null ? null
                : manager.getNetworkCapabilities(manager.getActiveNetwork());
        boolean online = capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        binding.networkStatus.setVisibility(online ? View.GONE : View.VISIBLE);
        binding.networkStatus.setText(R.string.offline_draft_ready);
    }

    @Override protected void onResume() {
        super.onResume();
        if (model != null) model.refreshChannelOptions();
    }

    private void updateBriefPrimaryAction() {
        View dock = panel == Panel.BRIEF && PrototypeChrome.canPinAction(binding.getRoot())
                ? binding.briefActionGroup : null;
        PrototypeChrome.placePrimaryAction(binding.briefActions, binding.briefFooter, dock);
        binding.briefFooterDivider.setVisibility(dock == null ? View.GONE : View.VISIBLE);
    }

    private void clearErrorWhenValid(TextInputLayout field) {
        field.getEditText().addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable text) {
                if (field.getError() == null) return;
                if (field == binding.sourceLayout
                        ? !binding.sourceUrlSwitch.isChecked() || validSourceUrls(text.toString())
                        : !text.toString().trim().isEmpty()) field.setError(null);
            }
        });
    }

    private static boolean validSourceUrls(String value) {
        for (String line : value.split("\\R")) {
            String url = line.trim();
            if (!url.isEmpty() && !validHttpUrl(url)) return false;
        }
        return true;
    }

    private void saveBrief(boolean runAi) {
        if (savingBrief || !pendingTargets.isEmpty() || runAi && selectedTargets.isEmpty()) return;
        List<Snapshot> selected = new ArrayList<>(selectedTargets.values());
        if (choosingBriefId != null) {
            if (selected.isEmpty()) return;
            startAfterSave = runAi;
            model.assignBriefChannels(choosingBriefId, choosingBriefRevision, selected);
            return;
        }

        String sourceValue = String.valueOf(binding.sourceInput.getText()).trim();
        boolean urls = binding.sourceUrlSwitch.isChecked();
        boolean invalidSource = urls && !validSourceUrls(sourceValue);
        List<Brief.Source> sources = new ArrayList<>();
        if (!sourceValue.isEmpty() && !invalidSource) {
            if (urls) {
                for (String line : sourceValue.split("\\R")) {
                    String url = line.trim();
                    if (!url.isEmpty()) sources.add(new Brief.Source("URL", url));
                }
            } else {
                sources.add(new Brief.Source("TEXT", sourceValue));
            }
        }
        BriefForm form = new BriefForm(String.valueOf(binding.topicInput.getText()),
                String.valueOf(binding.goalInput.getText()),
                String.valueOf(binding.audienceInput.getText()),
                String.valueOf(binding.toneInput.getText()),
                binding.contentLanguageGroup.getCheckedRadioButtonId()
                        == R.id.contentLanguageEn ? "en" : "vi",
                selectedBriefTargets(), sources);
        BriefFormValidator.Errors errors = model.validateDraft(form);
        binding.topicLayout.setError(errors.topic ? getString(R.string.brief_topic_required) : null);
        binding.goalLayout.setError(errors.goal ? getString(R.string.brief_goal_required) : null);
        binding.audienceLayout.setError(errors.audience ? getString(R.string.brief_audience_required) : null);
        binding.toneLayout.setError(errors.tone ? getString(R.string.brief_tone_required) : null);
        binding.sourceLayout.setError(invalidSource ? getString(R.string.source_url_invalid) : null);
        TextInputLayout firstError = errors.topic ? binding.topicLayout : errors.goal ? binding.goalLayout
                : errors.audience ? binding.audienceLayout : errors.tone ? binding.toneLayout
                : invalidSource ? binding.sourceLayout : null;
        if (firstError != null) {
            if (invalidSource) setBriefLanguageExpanded(true);
            firstError.getEditText().requestFocus();
            reveal(firstError);
            return;
        }
        startAfterSave = runAi;
        model.saveBriefDraft(form, selected);
    }

    private List<Brief.Target> selectedBriefTargets() {
        List<Brief.Target> targets = new ArrayList<>();
        for (ChannelRepository.Snapshot channel : selectedTargets.values()) {
            targets.add(new Brief.Target(channel.info.channelId, channel.info.platform.name()));
        }
        return targets;
    }

    private void renderTargetOptions() {
        if (targetsLoaded && !pendingTargets.isEmpty()) {
            for (ChannelRepository.Snapshot option : availableTargets) {
                Scope pending = pendingTargets.get(option.info.platform);
                if (pending != null && pending.matches(option.scope) && selectable(option)) {
                    selectedTargets.put(option.info.platform, option);
                }
            }
            pendingTargets.clear();
        }
        for (Platform platform : new ArrayList<>(selectedTargets.keySet())) {
            ChannelRepository.Snapshot selected = selectedTargets.get(platform);
            boolean current = false;
            for (ChannelRepository.Snapshot option : availableTargets) {
                if (selected.scope.matches(option.scope) && selectable(option)) {
                    current = true;
                    break;
                }
            }
            if (!current) selectedTargets.remove(platform);
        }
        binding.targetList.removeAllViews();
        binding.targetStatus.setVisibility(availableTargets.isEmpty() ? View.VISIBLE : View.GONE);
        binding.targetStatus.setText(!targetsLoaded && !pendingTargets.isEmpty()
                ? R.string.social_connections_loading : R.string.no_target_available);
        renderTargetSelection();
        for (ChannelRepository.Snapshot channel : availableTargets) {
            CheckBox option = new CheckBox(this);
            option.setTag(channel.scope);
            String accountLine = selectable(channel) ? channel.info.displayName
                    : getString(R.string.sp_target_unavailable, channel.info.displayName);
            option.setText(getString(R.string.sp_target_choice, channelName(channel.info.platform.name()), accountLine));
            option.setTextAppearance(R.style.TextAppearance_SocialPilot_Label);
            int inset = PrototypeChrome.dp(this, 8);
            option.setPaddingRelative(inset, inset, inset, inset);
            option.setLineSpacing(PrototypeChrome.dp(this, 2), 1);
            option.setMinHeight(PrototypeChrome.dp(this, 60));
            option.setCompoundDrawablePadding(inset);
            setTargetMark(option, channel.info.platform == Platform.INSTAGRAM);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = inset;
            option.setLayoutParams(params);
            option.setEnabled(selectable(channel) && !savingBrief);
            ChannelRepository.Snapshot selected = selectedTargets.get(channel.info.platform);
            option.setChecked(selected != null && selected.scope.matches(channel.scope));
            styleTarget(option);
            option.setOnCheckedChangeListener((button, checked) -> {
                styleTarget(option);
                if (checked) {
                    Snapshot previous = selectedTargets.put(channel.info.platform, channel);
                    if (previous != null && !previous.scope.matches(channel.scope)) {
                        for (int i = 0; i < binding.targetList.getChildCount(); i++) {
                            CheckBox other = (CheckBox) binding.targetList.getChildAt(i);
                            if (previous.scope.matches((Scope) other.getTag())) other.setChecked(false);
                        }
                    }
                } else if (selectedTargets.get(channel.info.platform) != null
                            && selectedTargets.get(channel.info.platform).scope.matches(channel.scope)) {
                    selectedTargets.remove(channel.info.platform);
                }
                renderTargetSelection();
            });
            binding.targetList.addView(option);
        }
    }

    private void setTargetMark(CheckBox option, boolean instagram) {
        android.graphics.drawable.Drawable mark = ContextCompat.getDrawable(this,
                instagram ? R.drawable.sp_instagram : R.drawable.sp_facebook);
        if (mark == null) return;
        mark = mark.mutate();
        mark.setTint(ContextCompat.getColor(this, instagram ? R.color.sp_instagram_mark : R.color.sp_facebook_mark));
        android.graphics.drawable.LayerDrawable tile = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[] {PrototypeChrome.rounded(this,
                        instagram ? R.color.sp_instagram_tile : R.color.sp_facebook_tile, 0, 10), mark});
        int size = PrototypeChrome.dp(this, 36);
        int inset = PrototypeChrome.dp(this, 8);
        tile.setLayerInset(1, inset, inset, inset, inset);
        tile.setBounds(0, 0, size, size);
        option.setCompoundDrawablesRelative(tile, null, null, null);
    }

    private void styleTarget(CheckBox option) {
        option.setBackground(PrototypeChrome.rounded(this,
                option.isChecked() ? R.color.sp_inset_surface : R.color.sp_surface,
                !option.isEnabled() ? R.color.sp_border : option.isChecked() ? R.color.sp_accent : R.color.sp_control, 16));
    }

    private void setBriefLanguageExpanded(boolean expanded) {
        binding.briefLanguageFields.setVisibility(expanded ? View.VISIBLE : View.GONE);
        ViewCompat.setStateDescription(binding.briefLanguageToggle.getRoot(), getString(expanded
                ? R.string.sp_section_expanded : R.string.sp_section_collapsed));
        binding.briefLanguageToggle.rowNext.setImageResource(expanded ? R.drawable.sp_chevron_down : R.drawable.sp_next);
    }

    private void renderTargetSelection() {
        binding.saveButton.setEnabled(!savingBrief && (targetsLoaded || pendingTargets.isEmpty())
                && (choosingBriefId == null || !selectedTargets.isEmpty()));
        binding.createAiDraft.setEnabled(!savingBrief && pendingTargets.isEmpty() && !selectedTargets.isEmpty());
        binding.briefSelection.setVisibility(choosingBriefId == null ? View.GONE : View.VISIBLE);
        binding.briefSelection.setText(getString(R.string.sp_brief_selection, selectedTargets.size()));
        boolean hasSelection = !selectedTargets.isEmpty();
        binding.createAiDraft.setVisibility(hasSelection || choosingBriefId != null ? View.VISIBLE : View.GONE);
        binding.saveButton.setVisibility(choosingBriefId == null ? View.VISIBLE : View.GONE);
        binding.saveButton.setBackgroundTintList(ContextCompat.getColorStateList(this, hasSelection
                ? android.R.color.transparent : R.color.sp_button_fill));
        binding.saveButton.setTextColor(ContextCompat.getColorStateList(this, hasSelection
                ? R.color.sp_control_text : R.color.sp_button_text));
        binding.saveButton.setIconTint(binding.saveButton.getTextColors());
        updateBriefPrimaryAction();
    }

    private static boolean selectable(ChannelRepository.Snapshot channel) {
        return channel.connected() && channel.credentialStatus == SecretRead.Status.SUCCESS;
    }

    private static boolean validHttpUrl(String value) {
        try {
            URI uri = new URI(value);
            return ("http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (URISyntaxException error) {
            return false;
        }
    }

    private void setupInstagram() {
        TextWatcher invalidateApproval = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable value) { model.clearInstagramApproval(); }
        };
        binding.instagramImageUrl.addTextChangedListener(invalidateApproval);
        binding.instagramCaption.addTextChangedListener(invalidateApproval);
        binding.instagramApprove.setOnClickListener(view -> {
            try {
                model.approveInstagram(String.valueOf(binding.instagramCaption.getText()),
                        String.valueOf(binding.instagramImageUrl.getText()), instagramPublishChannel,
                        instagramPublishRevision, instagramPublishBrief, instagramPublishVersion);
            } catch (IllegalArgumentException | IllegalStateException failure) {
                binding.instagramPublishStatus.setText(R.string.instagram_invalid_preview);
            }
        });
        binding.instagramPublish.setOnClickListener(view -> model.publishInstagram());
        binding.instagramReconcile.setOnClickListener(view -> model.reconcileInstagram());
        binding.instagramConfirmPrior.setOnClickListener(view -> {
            InstagramPublishRepository.Result shown = model.instagramResultFor(model.instagramConnection());
            if (shown == null || shown.status != InstagramPublishRepository.Status.CONFIRM_PRIOR_POST) return;
            new MaterialAlertDialogBuilder(this)
                    .setMessage(R.string.instagram_confirm_prior_prompt)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.instagram_confirm_prior,
                            (dialog, action) -> model.confirmPriorInstagramPostChecked(shown))
                    .show();
        });
        binding.instagramOpen.setOnClickListener(view -> {
            String permalink = model.instagramPermalink();
            if (permalink != null) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(permalink))); }
                catch (RuntimeException failure) { binding.instagramPublishStatus.setText(R.string.instagram_open_error); }
            }
        });
        model.instagramApproved().observe(this, approved -> renderInstagramControls());
        model.instagramApprovalError().observe(this, error -> renderInstagramControls());
        model.instagramBusy().observe(this, busy -> renderInstagramControls());
        model.instagramResult().observe(this, result -> renderInstagramControls());
        renderInstagramControls();
    }

    private void renderInstagramControls() {
        boolean oauthBusy = oauthInProgress();
        boolean busy = Boolean.TRUE.equals(model.instagramBusy().getValue());
        InstagramMetadata selected = model.selectedInstagramConnection();
        InstagramMetadata connection = selected != null && selected.connected ? selected : null;
        boolean matchesTarget = MainViewModel.matchesInstagramTarget(instagramPublishChannel,
                instagramPublishRevision, selected == null ? null : selected.scope);
        boolean connected = connection != null;
        boolean canUsePublishForm = connected && matchesTarget;
        boolean approved = model.isInstagramApprovedFor(connection);
        boolean checkingPage = model.currentFacebookPageCheck() == PageCheck.CHECKING;
        boolean disconnecting = model.disconnectState().getValue() == MainViewModel.DisconnectState.WORKING;
        boolean hasFacebook = model.selectedChannel(Platform.FACEBOOK) != null;
        binding.connectFacebookButton.setText(hasFacebook || connectionErrors.containsKey(Platform.FACEBOOK)
                ? R.string.sp_reconnect_facebook : R.string.sp_connect_facebook_action);
        binding.connectInstagramButton.setText(selected != null || connectionErrors.containsKey(Platform.INSTAGRAM)
                ? R.string.sp_reconnect_instagram : R.string.connect_instagram);
        binding.connectFacebookButton.setEnabled(!disconnecting && !oauthBusy && !busy && !checkingPage);
        binding.connectInstagramButton.setEnabled(!disconnecting && !oauthBusy && !busy && !checkingPage);
        binding.instagramImageUrl.setEnabled(canUsePublishForm && !busy && !oauthBusy);
        binding.instagramCaption.setEnabled(instagramPublishChannel == null
                && canUsePublishForm && !busy && !oauthBusy);
        binding.instagramApprove.setEnabled(canUsePublishForm && !busy && !oauthBusy);
        binding.instagramPublish.setEnabled(canUsePublishForm && approved && !busy && !oauthBusy && !disconnecting);
        binding.instagramReconcile.setEnabled(canUsePublishForm && !busy && !oauthBusy && !disconnecting);
        boolean showPublishTarget = instagramPublishChannel != null && canUsePublishForm;
        binding.instagramPublishTarget.setVisibility(showPublishTarget ? View.VISIBLE : View.GONE);
        if (showPublishTarget) {
            binding.instagramPublishTarget.setText(getString(R.string.instagram_publish_target,
                    connection.displayName));
        }
        InstagramPublishRepository.Result result = matchesTarget ? model.instagramResultFor(connection) : null;
        boolean needsPriorCheck = result != null && result.status == InstagramPublishRepository.Status.CONFIRM_PRIOR_POST;
        binding.instagramConfirmPrior.setVisibility(needsPriorCheck ? android.view.View.VISIBLE : android.view.View.GONE);
        binding.instagramConfirmPrior.setEnabled(needsPriorCheck && !busy && !disconnecting);
        binding.instagramOpen.setEnabled(result != null && result.permalink != null && !busy);
        binding.instagramOpen.setVisibility(result != null && result.permalink != null ? View.VISIBLE : View.GONE);
        // One action at a time: approving swaps the footer to publishing the approved content.
        binding.instagramPublish.setVisibility(approved ? View.VISIBLE : View.GONE);
        binding.instagramApprove.setVisibility(approved ? View.GONE : View.VISIBLE);
        renderConnectionError(Platform.INSTAGRAM);
        if (connected) {
            binding.instagramAccountStatus.setText(getString(R.string.channel_account_connected, connection.displayName));
        } else if (selected != null) {
            binding.instagramAccountStatus.setText(getString(R.string.instagram_account_reconnect, selected.displayName));
        } else {
            binding.instagramAccountStatus.setText(model.restoreFailures().getValue() == null
                    ? R.string.social_connections_loading
                    : model.restoreFailed(Platform.INSTAGRAM)
                            ? R.string.instagram_restore_failed : R.string.instagram_not_connected);
        }
        Snapshot instagramAccount = model.selectedChannel(Platform.INSTAGRAM);
        renderConnectionCard(Platform.INSTAGRAM, instagramAccount, connected
                && instagramAccount != null && selectable(instagramAccount));
        if (!matchesTarget) binding.instagramPublishStatus.setText(R.string.instagram_publish_target_required);
        else if (busy) binding.instagramPublishStatus.setText(R.string.instagram_working);
        else if (model.instagramApprovalError().getValue() != null) {
            binding.instagramPublishStatus.setText(model.instagramApprovalError().getValue());
        } else if (selected != null && !connected) binding.instagramPublishStatus.setText(R.string.instagram_reconnect);
        else if (result != null && (result.status == InstagramPublishRepository.Status.PERMISSION_REQUIRED
                || result.status == InstagramPublishRepository.Status.PERMISSION_CHECK_REQUIRED)) {
            binding.instagramPublishStatus.setText(instagramStatusText(result.status));
        } else if (approved) binding.instagramPublishStatus.setText(R.string.instagram_approved);
        else if (result != null && result.status == InstagramPublishRepository.Status.PUBLISHED) {
            binding.instagramPublishStatus.setText(getString(R.string.instagram_published, result.mediaId));
        } else if (result != null) {
            binding.instagramPublishStatus.setText(instagramStatusText(result.status));
        } else binding.instagramPublishStatus.setText(R.string.instagram_publish_hint);
    }

    private int instagramStatusText(InstagramPublishRepository.Status status) {
        switch (status) {
            case STALE_EDITOR_VERSION: return R.string.instagram_editor_version_stale;
            case READY: return R.string.instagram_connection_verified;
            case CHECK_REQUIRED: return R.string.instagram_check_required;
            case PUBLISHED_ID_UNKNOWN: return R.string.instagram_published_id_unknown;
            case PROVEN_UNPUBLISHED: return R.string.instagram_unpublished;
            case RECONNECT: return R.string.instagram_reconnect;
            case PERMISSION_REQUIRED: return R.string.instagram_permission_required;
            case PERMISSION_CHECK_REQUIRED: return R.string.instagram_permission_check_required;
            case CANCELLED: return R.string.instagram_cancelled;
            case CONFIRM_PRIOR_POST: return R.string.instagram_confirm_prior_prompt;
            case PRIOR_VERSION_BLOCKED: return R.string.instagram_prior_version_blocked;
            default: return R.string.instagram_publish_error;
        }
    }
}
