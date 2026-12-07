package com.socialpilot.app.ui;

import android.content.Context;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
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
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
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
import androidx.core.view.ViewCompat;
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
    private static final String RETURN_TO_WELCOME = "return_to_welcome";

    enum Panel {
        HOME(R.string.sp_home), CONNECT(R.string.sp_connect_title), BRIEF(R.string.sp_brief_create),
        DRAFTS(R.string.sp_nav_drafts), SETTINGS(R.string.sp_settings);

        final int title;
        Panel(int title) { this.title = title; }
    }

    private ActivityMainBinding binding;
    private MainViewModel model;
    private Panel panel;
    private boolean startAfterSave;
    private boolean returnToWelcome;
    private OnBackPressedCallback workspaceBack;
    private final Map<String, View> draftCards = new HashMap<>();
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

    static Intent workspaceIntent(Context context, Panel panel) {
        return new Intent(context, MainActivity.class).putExtra(OPEN_PANEL, panel.name());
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
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyInsets(getWindow(), binding.getRoot());
        model = new ViewModelProvider(this).get(MainViewModel.class);
        setupWorkspace(savedInstanceState);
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
        String page = model.connectedPageSummary();
        if (page != null) binding.facebookPageStatus.setText(getString(R.string.facebook_connected, page));
        if (savedInstanceState != null) {
            for (Platform platform : Platform.values()) {
                String id = savedInstanceState.getString("target." + platform.name());
                long revision = savedInstanceState.getLong("targetRevision." + platform.name(), 0);
                if (id != null && revision > 0) {
                    pendingTargets.put(platform, new Scope(platform.name(), id, revision));
                }
            }
        }
        binding.connectFacebookButton.setOnClickListener(view -> model.connectFacebook());
        binding.checkFacebookButton.setOnClickListener(view -> model.checkFacebookPage());
        model.facebookPageCheck().observe(this, result -> {
            renderFacebookConnection();
            renderInstagramControls();
        });
        binding.openAiKeysButton.setOnClickListener(view -> startActivity(new Intent(this, AiKeysActivity.class)));
        binding.connectInstagramButton.setOnClickListener(view -> model.connectInstagram());
        binding.disconnectFacebookButton.setOnClickListener(view -> confirmDisconnect(Platform.FACEBOOK));
        binding.disconnectInstagramButton.setOnClickListener(view -> confirmDisconnect(Platform.INSTAGRAM));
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
        });
        model.oauthState().observe(this, state -> {
            if (state.status == MainViewModel.OAuthStatus.AUTHORIZATION_READY) {
                String url = state.value;
                model.consumeAuthorizationUrl();
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
                catch (RuntimeException exception) { showOAuthError("PROVIDER_ERROR"); }
            } else if (state.status == MainViewModel.OAuthStatus.CONNECTED) {
                binding.connectMessage.setVisibility(View.GONE);
                if (!"INSTAGRAM".equals(state.provider)) {
                    binding.facebookPageStatus.setText(getString(R.string.facebook_connected, state.value));
                    Toast.makeText(this, R.string.facebook_connected_short, Toast.LENGTH_SHORT).show();
                }
                model.acknowledgeOAuth();
            } else if (state.status == MainViewModel.OAuthStatus.FAILED) {
                showOAuthError(state.value == null ? "PROVIDER_ERROR" : state.value);
                model.acknowledgeOAuth();
            }
            renderFacebookConnection();
            renderInstagramControls();
        });
        setupInstagram();
        model.drafts().observe(this, drafts -> {
            StringBuilder text = new StringBuilder();
            for (com.socialpilot.app.data.local.DraftEntity draft : drafts) {
                text.append("• ").append(draft.topic == null
                        ? getString(R.string.legacy_empty_topic) : draft.topic).append("\n\n");
            }
            binding.legacyDraftList.setText(text.length() == 0 ? getString(R.string.empty) : text.toString());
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
                binding.topicInput.setText("");
                binding.goalInput.setText("");
                binding.audienceInput.setText("");
                binding.toneInput.setText("");
                binding.sourceInput.setText("");
                model.clearImportState();
                model.acknowledge();
                if (openAi && id != null) openAgent(id, true);
                else Toast.makeText(this, R.string.sp_brief_saved, Toast.LENGTH_SHORT).show();
            } else if (state == MainViewModel.SaveState.FAILED) {
                startAfterSave = false;
                Toast.makeText(this, R.string.save_error, Toast.LENGTH_SHORT).show(); model.acknowledge();
            }
        });
        model.importState().observe(this, state -> {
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
                        binding.sourceInput.setText(result.url);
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
        binding.openSuggestionsButton.setOnClickListener(view -> suggestions.launch(new Intent(this, TopicSuggestionsActivity.class)));
        binding.openPrototype.setOnClickListener(view ->
                startActivity(new Intent(this, PrototypeActivity.class)));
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
        startAfterSave = restored != null && restored.getBoolean(START_AFTER_SAVE);
        workspaceBack = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() {
                if (panel == Panel.CONNECT && returnToWelcome) finish();
                else showPanel(Panel.HOME, true);
            }
        };
        getOnBackPressedDispatcher().addCallback(this, workspaceBack);
        binding.workspaceHeader.headerBack.setOnClickListener(view -> workspaceBack.handleOnBackPressed());
        binding.navHome.setOnClickListener(view -> showPanel(Panel.HOME, true));
        binding.navDrafts.setOnClickListener(view -> showPanel(Panel.DRAFTS, true));
        binding.homeCreateBrief.setOnClickListener(view -> showPanel(Panel.BRIEF, true));
        binding.homeViewDrafts.setOnClickListener(view -> showPanel(Panel.DRAFTS, true));
        binding.homeManageChannels.setOnClickListener(view -> openChannels());
        binding.myChannelsButton.setOnClickListener(view -> openChannels());
        binding.continueConnection.setOnClickListener(view -> {
            if (connectedPlatforms().isEmpty()) return;
            WelcomeActivity.markWorkspaceOpened(this);
            returnToWelcome = false;
            showPanel(Panel.HOME, true);
        });
        showPanel(first, false);
    }

    private void showPanel(Panel next, boolean resetScroll) {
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
        binding.connectPanel.setVisibility(next == Panel.CONNECT ? View.VISIBLE : View.GONE);
        binding.briefPanel.setVisibility(next == Panel.BRIEF ? View.VISIBLE : View.GONE);
        binding.draftsPanel.setVisibility(next == Panel.DRAFTS ? View.VISIBLE : View.GONE);
        binding.settingsPanel.setVisibility(next == Panel.SETTINGS ? View.VISIBLE : View.GONE);
        binding.workspaceNav.setVisibility(next == Panel.HOME || next == Panel.DRAFTS ? View.VISIBLE : View.GONE);
        binding.briefFooter.setVisibility(next == Panel.BRIEF ? View.VISIBLE : View.GONE);
        binding.connectFooter.setVisibility(next == Panel.CONNECT ? View.VISIBLE : View.GONE);
        binding.navHome.setSelected(next == Panel.HOME);
        binding.navDrafts.setSelected(next == Panel.DRAFTS);
        binding.workspaceHeader.headerTitle.setText(next == Panel.HOME ? R.string.app_name : next.title);
        binding.workspaceHeader.headerLogo.setVisibility(next == Panel.HOME ? View.VISIBLE : View.GONE);
        binding.workspaceHeader.headerBack.setVisibility(next == Panel.HOME ? View.GONE : View.VISIBLE);
        binding.workspaceHeader.headerAction.setVisibility(next == Panel.HOME || next == Panel.DRAFTS
                ? View.VISIBLE : View.GONE);
        binding.workspaceHeader.headerAction.setText(next == Panel.DRAFTS ? R.string.sp_brief_create : R.string.sp_settings);
        binding.workspaceHeader.headerAction.setOnClickListener(view ->
                showPanel(panel == Panel.DRAFTS ? Panel.BRIEF : Panel.SETTINGS, true));
        ViewCompat.setAccessibilityPaneTitle(binding.root, getString(next.title));
        workspaceBack.setEnabled(next != Panel.HOME);
        renderWorkspaceConnections();
    }

    private EnumMap<Platform, Snapshot> connectedPlatforms() {
        EnumMap<Platform, Snapshot> connected = new EnumMap<>(Platform.class);
        for (Snapshot channel : availableTargets) {
            if (selectable(channel) && !connected.containsKey(channel.info.platform)) {
                connected.put(channel.info.platform, channel);
            }
        }
        return connected;
    }

    private void renderWorkspaceConnections() {
        EnumMap<Platform, Snapshot> connected = connectedPlatforms();
        int count = connected.size();
        binding.continueConnection.setEnabled(count != 0);
        binding.continueConnection.setText(count == 0 ? R.string.sp_connect_required
                : count > 1 ? R.string.sp_home_with_channels
                : connected.containsKey(Platform.FACEBOOK) ? R.string.sp_home_with_facebook : R.string.sp_home_with_instagram);
        binding.workspaceHeader.headerSubtitle.setText(getString(R.string.sp_connected_count, count));
        binding.workspaceHeader.headerSubtitle.setVisibility(panel == Panel.CONNECT || panel == Panel.HOME
                ? View.VISIBLE : View.GONE);
        binding.homeConnections.removeAllViews();
        if (connected.isEmpty()) addLabel(binding.homeConnections, getString(R.string.no_target_available), false);
        for (Snapshot channel : connected.values()) {
            LinearLayout card = addCard(binding.homeConnections);
            addLabel(card, channel.info.displayName, true);
            addLabel(card, channelName(channel.info.platform.name()), false);
        }
    }

    private void renderBriefs(List<BriefListItem> briefs) {
        binding.homeBriefs.removeAllViews();
        binding.briefEditorList.removeAllViews();
        draftCards.clear();
        binding.draftList.setVisibility(briefs.isEmpty() ? View.VISIBLE : View.GONE);
        if (briefs.isEmpty()) addLabel(binding.homeBriefs, getString(R.string.empty), false);
        for (int i = 0; i < briefs.size(); i++) {
            BriefListItem item = briefs.get(i);
            if (i < 3) {
                LinearLayout recent = addCard(binding.homeBriefs);
                MaterialButton title = addTextAction(recent, item.brief.topic);
                title.setOnClickListener(view -> {
                    showPanel(Panel.DRAFTS, true);
                    View card = draftCards.get(item.brief.briefId);
                    if (card != null) reveal(card);
                });
                addLabel(recent, briefChannels(item), false);
            }
            LinearLayout card = addCard(binding.briefEditorList);
            draftCards.put(item.brief.briefId, card);
            addLabel(card, item.brief.topic, true);
            addLabel(card, briefChannels(item), false);
            if (!item.targets.isEmpty()) {
                addTextAction(card, getString(R.string.agent_open_for, item.brief.topic))
                        .setOnClickListener(view -> openAgent(item.brief.briefId, false));
            }
            for (BriefTargetEntity target : item.targets) {
                addTextAction(card, getString(R.string.sp_draft_open_editor, channelName(target.platform)))
                        .setOnClickListener(view -> startActivity(new Intent(this, EditorPreviewActivity.class)
                                .putExtra(EditorPreviewActivity.BRIEF_ID, item.brief.briefId)
                                .putExtra(EditorPreviewActivity.CHANNEL_ID, target.channelId)));
            }
            MaterialButton toggle = addTextAction(card, getString(R.string.sp_brief_show_details));
            TextView details = addLabel(card, briefDetails(item), false);
            details.setVisibility(View.GONE);
            toggle.setOnClickListener(view -> {
                boolean show = details.getVisibility() != View.VISIBLE;
                details.setVisibility(show ? View.VISIBLE : View.GONE);
                toggle.setText(show ? R.string.sp_brief_hide_details : R.string.sp_brief_show_details);
            });
        }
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

    private String briefChannels(BriefListItem item) {
        List<String> channels = new ArrayList<>();
        for (BriefTargetEntity target : item.targets) {
            int status = target.currentVersionId == null ? R.string.sp_draft_no_version
                    : target.currentVersionId.equals(target.approvedVersionId)
                    ? R.string.sp_editor_approved : R.string.sp_editor_draft;
            channels.add(getString(R.string.sp_draft_channel_status, channelName(target.platform), getString(status)));
        }
        return channels.isEmpty() ? getString(R.string.sp_draft_without_targets) : TextUtils.join("\n", channels);
    }

    private String channelName(String platform) {
        if (Platform.FACEBOOK.name().equals(platform)) return getString(R.string.agent_facebook);
        if (Platform.INSTAGRAM.name().equals(platform)) return getString(R.string.agent_instagram);
        return platform;
    }

    private LinearLayout addCard(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.sp_card);
        int inset = PrototypeChrome.dp(this, 12);
        card.setPadding(inset, inset, inset, inset);
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        layout.bottomMargin = PrototypeChrome.dp(this, 8);
        parent.addView(card, layout);
        return card;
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
        outState.putString(OPEN_PANEL, panel.name());
        outState.putBoolean(START_AFTER_SAVE, startAfterSave);
        outState.putBoolean(RETURN_TO_WELCOME, returnToWelcome);
        for (Map.Entry<Platform, Scope> target : pendingTargets.entrySet()) {
            outState.putString("target." + target.getKey().name(), target.getValue().channelId);
            outState.putLong("targetRevision." + target.getKey().name(),
                    target.getValue().connectionRevision);
        }
        for (Map.Entry<Platform, ChannelRepository.Snapshot> target : selectedTargets.entrySet()) {
            outState.putString("target." + target.getKey().name(), target.getValue().scope.channelId);
            outState.putLong("targetRevision." + target.getKey().name(),
                    target.getValue().scope.connectionRevision);
        }
        super.onSaveInstanceState(outState);
    }

    private void setBriefInputsEnabled(boolean enabled) {
        binding.topicInput.setEnabled(enabled);
        binding.goalInput.setEnabled(enabled);
        binding.audienceInput.setEnabled(enabled);
        binding.toneInput.setEnabled(enabled);
        binding.sourceInput.setEnabled(enabled);
        binding.openSuggestionsButton.setEnabled(enabled);
        binding.sourceUrlSwitch.setEnabled(enabled);
        binding.contentLanguageVi.setEnabled(enabled);
        binding.contentLanguageEn.setEnabled(enabled);
        binding.saveButton.setEnabled(enabled && (targetsLoaded || pendingTargets.isEmpty()));
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent != null && Intent.ACTION_SEND.equals(intent.getAction())) {
            handleShareIntent(intent); return;
        }
        setIntent(intent); handleOAuthIntent(intent);
        showConnection(intent);
    }

    private void showConnection(Intent intent) {
        String platform = intent.getStringExtra(OPEN_CONNECTION_PLATFORM);
        intent.removeExtra(OPEN_CONNECTION_PLATFORM);
        View button;
        if (Platform.FACEBOOK.name().equals(platform)) {
            button = binding.connectFacebookButton;
        } else if (Platform.INSTAGRAM.name().equals(platform)) {
            button = binding.connectInstagramButton;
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
        if (!existing.isEmpty() && (!binding.sourceUrlSwitch.isChecked()
                || !existing.equals(url))) {
            new AlertDialog.Builder(this).setMessage(R.string.share_replace_source)
                    .setPositiveButton(R.string.share_replace, (dialog, which) -> applySharedUrl(url))
                    .setNegativeButton(android.R.string.cancel, null).show();
        } else {
            applySharedUrl(url);
        }
    }

    private void applySharedUrl(String url) {
        showPanel(Panel.BRIEF, true);
        model.clearImportState();
        binding.sourceUrlSwitch.setChecked(true);
        binding.sourceInput.setText(url);
        binding.sourceLayout.setError(null);
        Toast.makeText(this, R.string.share_ready, Toast.LENGTH_SHORT).show();
    }

    private void applySuggestion(String topic, String url) {
        if (topic == null || topic.trim().isEmpty() || !validHttpUrl(url)) return;
        Runnable apply = () -> {
            binding.topicInput.setText(topic);
            binding.sourceUrlSwitch.setChecked(true);
            binding.sourceInput.setText(url);
            binding.topicLayout.setError(null);
            binding.sourceLayout.setError(null);
        };
        if (binding.topicInput.length() > 0 || binding.sourceInput.length() > 0) {
            new AlertDialog.Builder(this).setMessage(R.string.suggestions_replace)
                    .setPositiveButton(R.string.suggestions_replace_yes, (dialog, which) -> apply.run())
                    .setNegativeButton(android.R.string.cancel, null).show();
        } else {
            apply.run();
        }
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

    private void showOAuthError(String code) {
        String message = FacebookOAuthCoordinator.GRANT_EXPIRED.equals(code)
                ? getString(R.string.oauth_grant_expired) : getString(R.string.oauth_error, code);
        if (panel == Panel.CONNECT) {
            binding.connectMessage.setText(FacebookOAuthCoordinator.GRANT_EXPIRED.equals(code)
                    ? R.string.oauth_grant_expired : R.string.sp_connect_error);
            binding.connectMessage.setVisibility(View.VISIBLE);
        } else {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        }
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
        String page = model.connectedPageSummary();
        PageCheck check = model.currentFacebookPageCheck();
        String reconnectingPage = model.facebookPageRequiringReconnect();
        if (reconnectingPage != null) {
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
        binding.networkStatus.setText(online ? R.string.online_draft_ready
                : R.string.offline_draft_ready);
    }

    @Override protected void onResume() {
        super.onResume();
        if (model != null) model.refreshChannelOptions();
    }

    private void saveBrief(boolean runAi) {
        if (savingBrief || !pendingTargets.isEmpty() || runAi && selectedTargets.isEmpty()) return;
        String sourceValue = String.valueOf(binding.sourceInput.getText()).trim();
        binding.sourceLayout.setError(null);
        List<Brief.Source> sources = new ArrayList<>();
        if (!sourceValue.isEmpty()) {
            if (binding.sourceUrlSwitch.isChecked()) {
                for (String line : sourceValue.split("\\R")) {
                    String url = line.trim();
                    if (url.isEmpty()) continue;
                    if (!validHttpUrl(url)) {
                        binding.sourceLayout.setError(getString(R.string.source_url_invalid));
                        reveal(binding.sourceLayout);
                        return;
                    }
                    sources.add(new Brief.Source("URL", url));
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
        binding.topicLayout.setError(errors.topic ? getString(R.string.field_required) : null);
        binding.goalLayout.setError(errors.goal ? getString(R.string.field_required) : null);
        binding.audienceLayout.setError(errors.audience ? getString(R.string.field_required) : null);
        binding.toneLayout.setError(errors.tone ? getString(R.string.field_required) : null);
        if (errors.hasErrors()) {
            if (errors.topic) reveal(binding.topicLayout);
            else if (errors.goal) reveal(binding.goalLayout);
            else if (errors.audience) reveal(binding.audienceLayout);
            else if (errors.tone) reveal(binding.toneLayout);
            return;
        }
        startAfterSave = runAi;
        model.saveBriefDraft(form, new ArrayList<>(selectedTargets.values()));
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
            option.setText(channel.info.displayName + " · " + channelName(channel.info.platform.name())
                    + (selectable(channel) ? "" : " · " + getString(R.string.target_reconnect)));
            option.setMinHeight(PrototypeChrome.dp(this, 48));
            option.setEnabled(selectable(channel) && !savingBrief);
            ChannelRepository.Snapshot selected = selectedTargets.get(channel.info.platform);
            option.setChecked(selected != null && selected.scope.matches(channel.scope));
            option.setOnCheckedChangeListener((button, checked) -> {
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

    private void renderTargetSelection() {
        binding.saveButton.setEnabled(!savingBrief && (targetsLoaded || pendingTargets.isEmpty()));
        binding.createAiDraft.setEnabled(!savingBrief && pendingTargets.isEmpty() && !selectedTargets.isEmpty());
        binding.briefSelection.setText(getString(R.string.sp_brief_selection, selectedTargets.size()));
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
                        String.valueOf(binding.instagramImageUrl.getText()));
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
        model.instagramBusy().observe(this, busy -> renderInstagramControls());
        model.instagramResult().observe(this, result -> renderInstagramControls());
        renderInstagramControls();
    }

    private void renderInstagramControls() {
        MainViewModel.OAuthUiState oauth = model.oauthState().getValue();
        boolean oauthBusy = oauth != null && (oauth.status == MainViewModel.OAuthStatus.STARTING
                || oauth.status == MainViewModel.OAuthStatus.EXCHANGING);
        boolean busy = Boolean.TRUE.equals(model.instagramBusy().getValue());
        InstagramMetadata selected = model.selectedInstagramConnection();
        InstagramMetadata connection = selected != null && selected.connected ? selected : null;
        boolean connected = connection != null;
        boolean approved = model.isInstagramApprovedFor(connection);
        boolean checkingPage = model.currentFacebookPageCheck() == PageCheck.CHECKING;
        boolean disconnecting = model.disconnectState().getValue() == MainViewModel.DisconnectState.WORKING;
        boolean hasFacebook = model.selectedChannel(Platform.FACEBOOK) != null;
        boolean hasInstagram = model.selectedChannel(Platform.INSTAGRAM) != null;
        binding.disconnectFacebookButton.setVisibility(hasFacebook ? View.VISIBLE : View.GONE);
        binding.disconnectInstagramButton.setVisibility(hasInstagram ? View.VISIBLE : View.GONE);
        binding.connectFacebookButton.setText(hasFacebook ? R.string.sp_reconnect_facebook : R.string.connect_facebook);
        binding.connectInstagramButton.setText(hasInstagram ? R.string.sp_reconnect_instagram : R.string.connect_instagram);
        binding.disconnectFacebookButton.setEnabled(!disconnecting && !oauthBusy);
        binding.disconnectInstagramButton.setEnabled(!disconnecting && !oauthBusy);
        binding.connectFacebookButton.setEnabled(!disconnecting && !oauthBusy && !busy && !checkingPage);
        binding.checkFacebookButton.setEnabled(!oauthBusy && !busy && !checkingPage
                && model.connectedPageSummary() != null);
        binding.connectInstagramButton.setEnabled(!disconnecting && !oauthBusy && !busy && !checkingPage);
        binding.instagramImageUrl.setEnabled(connected && !busy && !oauthBusy);
        binding.instagramCaption.setEnabled(connected && !busy && !oauthBusy);
        binding.instagramApprove.setEnabled(connected && !busy && !oauthBusy);
        binding.instagramPublish.setEnabled(connected && approved && !busy && !oauthBusy && !disconnecting);
        binding.instagramReconcile.setEnabled(connected && !busy && !oauthBusy && !disconnecting);
        InstagramPublishRepository.Result result = model.instagramResultFor(connection);
        boolean needsPriorCheck = result != null && result.status == InstagramPublishRepository.Status.CONFIRM_PRIOR_POST;
        binding.instagramConfirmPrior.setVisibility(needsPriorCheck ? android.view.View.VISIBLE : android.view.View.GONE);
        binding.instagramConfirmPrior.setEnabled(needsPriorCheck && !busy && !disconnecting);
        binding.instagramOpen.setEnabled(result != null && result.permalink != null && !busy);
        if (connected) {
            String scopes = android.text.TextUtils.join(", ", connection.grantedScopes);
            String expiry = connection.expiresAt == null ? getString(R.string.instagram_expiry_unknown) : connection.expiresAt;
            String summary = FacebookOAuthCoordinator.instagramSummary(connection.displayName, connection.externalAccountId);
            binding.instagramAccountStatus.setText(getString(R.string.instagram_connected,
                    summary, connection.linkedPageId, scopes, expiry, connection.graphApiVersion));
        } else if (selected != null) {
            String summary = FacebookOAuthCoordinator.instagramSummary(selected.displayName, selected.externalAccountId);
            binding.instagramAccountStatus.setText(getString(R.string.instagram_account_reconnect, summary));
        } else {
            binding.instagramAccountStatus.setText(model.restoreFailures().getValue() == null
                    ? R.string.social_connections_loading
                    : model.restoreFailed(Platform.INSTAGRAM)
                            ? R.string.instagram_restore_failed : R.string.instagram_not_connected);
        }
        if (busy) binding.instagramPublishStatus.setText(R.string.instagram_working);
        else if (selected != null && !connected) binding.instagramPublishStatus.setText(R.string.instagram_reconnect);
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
