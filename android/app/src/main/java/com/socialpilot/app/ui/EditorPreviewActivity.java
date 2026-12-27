package com.socialpilot.app.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.LiveData;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.core.AppContainer;
import com.socialpilot.app.core.PublishJobWorker;
import com.socialpilot.app.data.local.BriefDao.BriefSnapshot;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.local.ContentVersionEntity;
import com.socialpilot.app.data.local.PublishJobDao;
import com.socialpilot.app.data.local.PublishJobEntity;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.databinding.ActivityEditorPreviewBinding;
import com.socialpilot.app.domain.editor.ContentVersion;
import com.socialpilot.app.domain.editor.PublicationProfile;
import com.socialpilot.app.data.repository.PreviewImageInspector;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Objects;
import java.util.UUID;

/** Local text preview and version approval for one brief/channel target. */
public final class EditorPreviewActivity extends AppCompatActivity {
    private final ActivityResultLauncher<Intent> aiEditor = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) load();
            });
    public static final String BRIEF_ID = "briefId";
    public static final String CHANNEL_ID = "channelId";
    static final String SHOW_PREVIEW = "showPreview";
    private ActivityEditorPreviewBinding binding;
    private AppContainer container;
    private final Handler main = new Handler(Looper.getMainLooper());
    private String briefId;
    private String channelId;
    private String restoredDraft;
    private String draftBaseVersionId;
    private long draftBaseBriefRevision;
    private boolean draftBaseKnown;
    private boolean draftConflict;
    private BriefEntity brief;
    private BriefTargetEntity target;
    private ContentVersionEntity current;
    private boolean busy;
    private int errorStatus;
    private boolean saveFailed;
    private boolean loaded;
    private boolean userEdited;
    private boolean applyingLoadedText;
    private Bitmap currentImage;
    private boolean imageMissing;
    private PreviewImageInspector.Image inspectedImage;
    private List<BriefTargetEntity> channels = Collections.emptyList();
    private List<ContentVersionEntity> versions = Collections.emptyList();
    private Set<String> approvedHistory = Collections.emptySet();
    private boolean hasEarlierApproval;
    private ChannelRepository.Snapshot displayedAccount;
    private LiveData<List<PublishJobEntity>> observedPublishHistory;
    private List<PublishJobEntity> publishHistory = Collections.emptyList();
    private boolean previewMode;
    private LiveData<List<PublishJobEntity>> observedPublishJobs;
    private List<PublishJobEntity> publishJobs = Collections.emptyList();
    private boolean publishJobsLoaded;
    private boolean enqueueing;
    private int publishFeedback;
    private final ActivityResultLauncher<Intent> instagramForm = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> load());

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityEditorPreviewBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyInsets(getWindow(), binding.getRoot(), this::updatePrimaryAction);
        binding.header.headerTitle.setText(R.string.sp_editor_heading);
        PrototypeChrome.stackAtLargeText(binding.editorChannels);
        PrototypeChrome.stackAtLargeText(binding.editorModes);
        binding.header.headerBack.setOnClickListener(view -> requestBack(false));
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { requestBack(true); }
        });
        binding.getRoot().addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> updatePrimaryAction());
        container = ((SocialPilotApplication) getApplication()).container();
        briefId = getIntent().getStringExtra(BRIEF_ID);
        channelId = state == null ? getIntent().getStringExtra(CHANNEL_ID) : state.getString(CHANNEL_ID);
        previewMode = state == null ? getIntent().getBooleanExtra(SHOW_PREVIEW, false) : state.getBoolean(SHOW_PREVIEW);
        restoredDraft = state != null && state.containsKey("unsavedText")
                ? state.getString("unsavedText") : null;
        if (restoredDraft != null) {
            draftBaseKnown = state.containsKey("draftBaseBriefRevision");
            draftBaseVersionId = state.getString("draftBaseVersionId");
            draftBaseBriefRevision = state.getLong("draftBaseBriefRevision");
        }
        if (briefId == null || channelId == null) { finish(); return; }
        binding.editorText.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (loaded && !applyingLoadedText) userEdited = true;
                renderPreview();
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        binding.saveVersion.setOnClickListener(view -> save());
        binding.approveVersion.setOnClickListener(view -> confirmApproval());
        binding.editorFacebook.setOnClickListener(view -> requestChannel("FACEBOOK"));
        binding.editorInstagram.setOnClickListener(view -> requestChannel("INSTAGRAM"));
        binding.editorEditMode.setOnClickListener(view -> showPreview(false));
        binding.editorReturnToEdit.setOnClickListener(view -> showPreview(false));
        binding.editorPreviewMode.setOnClickListener(view -> showPreview(true));
        binding.editorHistory.setOnClickListener(view -> showHistory());
        binding.editorViewImage.setOnClickListener(view -> showImage());
        binding.publishVersion.setOnClickListener(view -> confirmPublish());
        binding.aiEditVersion.setOnClickListener(view -> {
            if (binding.aiEditVersion.isEnabled()) aiEditor.launch(new Intent(this, AiTextEditActivity.class)
                    .putExtra(BRIEF_ID, briefId).putExtra(CHANNEL_ID, channelId));
        });
        binding.editAltText.setOnClickListener(view -> {
            if (binding.editAltText.isEnabled()) aiEditor.launch(new Intent(this, AltTextActivity.class)
                    .putExtra(BRIEF_ID, briefId).putExtra(CHANNEL_ID, channelId));
        });
        binding.openPublishedPost.setOnClickListener(view -> openPublishedPost(publishHistory.isEmpty() ? null : publishHistory.get(0)));
        renderMode();
        observePublishJobs();
        load();
    }

    private void observePublishJobs() {
        if (observedPublishJobs != null) observedPublishJobs.removeObservers(this);
        if (observedPublishHistory != null) observedPublishHistory.removeObservers(this);
        publishHistory = Collections.emptyList();
        observedPublishHistory = container.database.publishJobs().observeHistory(briefId, channelId);
        observedPublishHistory.observe(this, jobs -> {
            publishHistory = jobs == null ? Collections.emptyList() : jobs;
            renderPreview();
        });
        publishJobs = Collections.emptyList();
        publishJobsLoaded = false;
        observedPublishJobs = container.database.publishJobs().observeJobs(briefId, channelId);
        observedPublishJobs.observe(this, jobs -> {
            publishJobs = jobs == null ? Collections.emptyList() : jobs;
            publishJobsLoaded = true;
            renderPreview();
        });
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString(CHANNEL_ID, channelId);
        out.putBoolean(SHOW_PREVIEW, previewMode);
        String pendingText = loaded && userEdited
                ? String.valueOf(binding.editorText.getText()) : restoredDraft;
        if (pendingText != null) {
            out.putString("unsavedText", pendingText);
            if (draftBaseKnown) {
                out.putString("draftBaseVersionId", draftBaseVersionId);
                out.putLong("draftBaseBriefRevision", draftBaseBriefRevision);
            }
        }
        super.onSaveInstanceState(out);
    }

    private void load() {
        busy = true;
        loaded = false;
        userEdited = false;
        errorStatus = 0;
        publishFeedback = 0;
        currentImage = null;
        inspectedImage = null;
        imageMissing = false;
        binding.editorImage.setImageBitmap(null);
        renderPreview();
        container.io.execute(() -> {
            try {
                BriefSnapshot snapshot = container.database.briefs().snapshot(briefId);
                BriefEntity foundBrief = snapshot == null ? null : snapshot.brief;
                List<BriefTargetEntity> foundChannels = snapshot == null ? Collections.emptyList() : snapshot.targets;
                BriefTargetEntity foundTarget = targetForChannel(foundChannels, channelId);
                ContentVersionEntity foundVersion = foundTarget == null
                        || foundTarget.currentVersionId == null ? null
                        : container.database.editor().version(foundTarget.currentVersionId);
                List<ContentVersionEntity> foundHistory = foundVersion == null ? Collections.emptyList()
                        : container.database.editor().history(briefId, channelId);
                Set<String> approvals = new HashSet<>(
                        container.database.editor().approvedHistory(briefId, channelId));
                ChannelRepository.Snapshot account = container.channels.find(channelId);
                String accountName = account == null ? null : account.info.displayName;
                Bitmap foundImage = null;
                PreviewImageInspector.Image foundInspection = null;
                boolean missingImage = false;
                if (foundVersion != null && foundVersion.imageReference != null) {
                    File imageFile = container.imageStore.file(foundVersion.imageReference);
                    foundInspection = PreviewImageInspector.inspect(imageFile);
                    foundImage = foundInspection == null ? null : foundInspection.bitmap;
                    missingImage = foundImage == null;
                }
                PreviewImageInspector.Image previewInspection = foundInspection;
                Bitmap previewImage = foundImage;
                boolean previewMissing = missingImage;
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (foundBrief == null || foundTarget == null) {
                        errorStatus = R.string.editor_target_missing;
                        busy = false;
                        renderPreview();
                        return;
                    }
                    brief = foundBrief;
                    target = foundTarget;
                    current = foundVersion;
                    channels = foundChannels;
                    versions = foundHistory;
                    approvedHistory = approvals;
                    hasEarlierApproval = !approvals.isEmpty();
                    displayedAccount = account;
                    currentImage = previewImage;
                    inspectedImage = previewInspection;
                    imageMissing = previewMissing;
                    binding.editorImage.setImageBitmap(previewImage);
                    binding.editorTitle.setText(foundBrief.topic);
                    boolean instagram = "INSTAGRAM".equals(foundTarget.platform);
                    binding.editorAccount.setText(accountName == null
                            ? getString(instagram ? R.string.agent_instagram : R.string.agent_facebook) : accountName);
                    PrototypeChrome.setChannelMark(binding.editorAccount, instagram);
                    binding.editorImage.setInstagram(instagram);
                    boolean hasUnsavedDraft = restoredDraft != null;
                    String text = hasUnsavedDraft ? restoredDraft
                            : foundVersion == null ? "" : foundVersion.text;
                    if (!hasUnsavedDraft) {
                        anchorDraftToCurrent();
                    } else {
                        draftConflict = !draftBaseKnown
                                || !Objects.equals(draftBaseVersionId,
                                        foundVersion == null ? null : foundVersion.versionId)
                                || draftBaseBriefRevision != foundBrief.updatedAt;
                    }
                    restoredDraft = null;
                    applyingLoadedText = true;
                    binding.editorText.setText(text);
                    applyingLoadedText = false;
                    loaded = true;
                    userEdited = hasUnsavedDraft;
                    busy = false;
                    if (foundVersion == null) {
                        previewMode = false;
                        renderMode();
                    }
                    renderPreview();
                });
            } catch (RuntimeException error) {
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    busy = false;
                    errorStatus = R.string.editor_load_error;
                    renderPreview();
                });
            }
        });
    }

    private void renderPreview() {
        if (binding == null) return;
        String text = binding.editorText.getText() == null
                ? "" : binding.editorText.getText().toString();
        String savedText = current == null ? "" : current.text;
        String platform = target == null ? "FACEBOOK" : target.platform;
        String caption = PublicationProfile.caption(platform, text);
        boolean changed = !text.equals(savedText) || !text.equals(caption);
        boolean captionAllowed = PublicationProfile.captionAllowed(platform, caption);
        boolean imageAllowed = imageAllowed();
        int count = caption.codePointCount(0, caption.length());
        binding.editorCount.setText(getString(R.string.editor_profile_count,
                getString("INSTAGRAM".equals(platform) ? R.string.agent_instagram : R.string.agent_facebook),
                count, PublicationProfile.CAPTION_LIMIT));
        binding.editorPreview.setText(caption.trim().isEmpty() ? getString(R.string.editor_preview_empty) : caption);
        binding.editorImage.setVisibility(currentImage == null ? View.GONE : View.VISIBLE);
        binding.editorViewImage.setVisibility(currentImage == null ? View.GONE : View.VISIBLE);
        binding.editorImageDetails.setVisibility(inspectedImage != null ? View.VISIBLE : View.GONE);
        if (inspectedImage != null) binding.editorImageDetails.setText(getString(R.string.editor_image_details,
                inspectedImage.mime, inspectedImage.bytes, inspectedImage.width, inspectedImage.height));
        binding.editorImageStatus.setVisibility(imageMissing || !imageAllowed ? View.VISIBLE : View.GONE);
        binding.editorImageStatus.setText(imageMissing ? R.string.editor_image_missing : R.string.editor_image_profile_help);
        if (errorStatus != 0) {
            binding.editorStatus.setText(errorStatus);
        } else if (brief != null && target != null) {
            binding.editorStatus.setText(!captionAllowed ? R.string.editor_caption_invalid
                    : !imageAllowed ? R.string.editor_image_profile_help : draftConflict ? R.string.editor_draft_conflict
                    : saveFailed ? R.string.editor_save_error
                    : changed ? R.string.editor_unsaved
                    : current == null ? R.string.editor_no_version
                    : current.versionId.equals(target.approvedVersionId)
                    ? R.string.editor_approved : hasEarlierApproval ? R.string.sp_editor_reapproval : R.string.sp_editor_draft);
        }
        binding.editorText.setEnabled(!busy && errorStatus == 0 && brief != null && target != null);
        binding.saveVersion.setEnabled(!busy && errorStatus == 0 && brief != null && target != null
                && (changed || draftConflict) && !text.trim().isEmpty());
        binding.approveVersion.setEnabled(!busy && errorStatus == 0 && current != null && !changed
                && !draftConflict && !imageMissing && captionAllowed && imageAllowed
                && target != null && !current.versionId.equals(target.approvedVersionId));
        binding.editorBusy.setVisibility(busy ? View.VISIBLE : View.GONE);
        binding.aiEditVersion.setEnabled(loaded && !busy && !enqueueing && current != null
                && !changed && !draftConflict && !imageMissing && errorStatus == 0);
        binding.editAltText.setVisibility(current != null && current.imageReference != null ? View.VISIBLE : View.GONE);
        binding.editAltText.setEnabled(binding.aiEditVersion.isEnabled() && currentImage != null);
        boolean approved = current != null && target != null && current.versionId.equals(target.approvedVersionId);
        boolean problem = changed || draftConflict || errorStatus != 0 || saveFailed || !captionAllowed || !imageAllowed;
        int statusColor = problem ? R.color.sp_warning : approved ? R.color.sp_success : R.color.sp_muted;
        binding.editorStatus.setTextColor(androidx.core.content.ContextCompat.getColor(this, statusColor));
        PrototypeChrome.setStatusMark(binding.editorStatus, problem ? R.drawable.sp_warn
                : approved ? R.drawable.sp_check : current == null ? 0 : R.drawable.sp_clock);
        binding.saveVersion.setVisibility(changed || draftConflict ? View.VISIBLE : View.GONE);
        binding.approveVersion.setVisibility(current != null && !approved && !changed
                && !draftConflict && !imageMissing ? View.VISIBLE : View.GONE);
        binding.editorReturnToEdit.setVisibility(previewMode && current != null && !changed
                && (imageMissing || approved && target != null && "INSTAGRAM".equals(target.platform))
                ? View.VISIBLE : View.GONE);
        renderScope();
        renderPublish(changed);
        updatePrimaryAction();
    }

    private void updatePrimaryAction() {
        View primary = binding.saveVersion.getVisibility() == View.VISIBLE ? binding.saveVersion
                : binding.approveVersion.isEnabled() ? binding.approveVersion
                : binding.publishVersion.isEnabled() ? binding.publishVersion
                : binding.editorReturnToEdit.getVisibility() == View.VISIBLE ? binding.editorReturnToEdit : null;
        if (!PrototypeChrome.canPinAction(binding.getRoot())) primary = null;
        PrototypeChrome.placePrimaryAction(binding.editorActions, binding.editorFooter, primary);
        binding.editorFooterDivider.setVisibility(primary == null ? View.GONE : View.VISIBLE);
    }

    private boolean hasUnsavedCaption() {
        if (!loaded) return restoredDraft != null;
        return draftConflict || !Objects.equals(current == null ? "" : current.text,
                String.valueOf(binding.editorText.getText()));
    }

    private void requestBack(boolean systemBack) {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(binding.getRoot());
        if (insets != null && insets.isVisible(WindowInsetsCompat.Type.ime())) {
            androidx.core.view.WindowCompat.getInsetsController(getWindow(), binding.getRoot())
                    .hide(WindowInsetsCompat.Type.ime());
            if (systemBack) return;
        }
        if (busy || enqueueing) return;
        if (!hasUnsavedCaption()) {
            finish();
            return;
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.editor_leave_title)
                .setMessage(String.valueOf(binding.editorText.getText()).trim().isEmpty()
                        ? R.string.editor_leave_empty : R.string.editor_leave_message)
                .setNegativeButton(R.string.editor_keep_editing, null)
                .setNeutralButton(R.string.editor_leave_discard, (window, action) -> finish());
        if (binding.saveVersion.isEnabled() && !draftConflict) {
            dialog.setPositiveButton(R.string.editor_save_and_leave, (window, action) -> save(true));
        }
        dialog.show();
    }

    private void renderScope() {
        binding.editorChannels.setVisibility(!channels.isEmpty() ? View.VISIBLE : View.GONE);
        binding.editorFacebook.setVisibility(channelForPlatform("FACEBOOK") == null ? View.GONE : View.VISIBLE);
        binding.editorInstagram.setVisibility(channelForPlatform("INSTAGRAM") == null ? View.GONE : View.VISIBLE);
        binding.editorFacebook.setEnabled(!busy && !enqueueing);
        binding.editorInstagram.setEnabled(!busy && !enqueueing);
        binding.editorFacebook.setSelected(target != null && "FACEBOOK".equals(target.platform));
        binding.editorInstagram.setSelected(target != null && "INSTAGRAM".equals(target.platform));
        binding.editorHistory.setVisibility(versions.isEmpty() ? View.GONE : View.VISIBLE);
        binding.editorHistory.setEnabled(!busy);
        binding.editorVersionBadge.setVisibility(current == null ? View.GONE : View.VISIBLE);
        if (target == null) return;
        String name = getString("INSTAGRAM".equals(target.platform) ? R.string.agent_instagram : R.string.agent_facebook);
        if (current == null) {
            binding.approveVersion.setText(R.string.editor_approve_button);
            return;
        }
        boolean approved = current.versionId.equals(target.approvedVersionId);
        int number = versionNumber();
        binding.editorVersionBadge.setText(getString(R.string.sp_editor_version, number));
        binding.approveVersion.setText(getString(!approved && hasEarlierApproval
                ? R.string.sp_editor_approve_again : R.string.sp_editor_approve, name, number));
    }

    private int versionNumber() {
        return versionNumber(current.versionId);
    }

    private int versionNumber(String versionId) {
        for (int index = 0; index < versions.size(); index++) {
            if (versions.get(index).versionId.equals(versionId)) return index + 1;
        }
        return 1;
    }

    private static BriefTargetEntity targetForChannel(List<BriefTargetEntity> channels, String channelId) {
        for (BriefTargetEntity channel : channels) {
            if (channelId.equals(channel.channelId)) return channel;
        }
        return null;
    }

    private BriefTargetEntity channelForPlatform(String platform) {
        for (BriefTargetEntity channel : channels) {
            if (platform.equals(channel.platform)) return channel;
        }
        return null;
    }

    private void requestChannel(String platform) {
        BriefTargetEntity selected = channelForPlatform(platform);
        if (busy || enqueueing || selected == null || selected.channelId.equals(channelId)) return;
        if (hasUnsavedCaption()) {
            String name = getString("INSTAGRAM".equals(platform) ? R.string.agent_instagram : R.string.agent_facebook);
            new AlertDialog.Builder(this).setTitle(getString(R.string.sp_editor_switch_title, name))
                    .setMessage(R.string.sp_editor_switch_message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.sp_editor_discard, (dialog, which) -> switchChannel(selected))
                    .show();
        } else {
            switchChannel(selected);
        }
    }

    private void switchChannel(BriefTargetEntity selected) {
        channelId = selected.channelId;
        target = null;
        current = null;
        versions = Collections.emptyList();
        displayedAccount = null;
        restoredDraft = null;
        draftConflict = false;
        saveFailed = false;
        publishFeedback = 0;
        observePublishJobs();
        binding.editorStatus.setText(R.string.editor_loading);
        binding.editorText.setText("");
        load();
    }

    private void showPreview(boolean preview) {
        if (preview) {
            InputMethodManager ime = getSystemService(InputMethodManager.class);
            if (ime != null) ime.hideSoftInputFromWindow(binding.editorText.getWindowToken(), 0);
            binding.editorText.clearFocus();
        }
        previewMode = preview;
        renderMode();
    }

    private void renderMode() {
        binding.editorEditMode.setSelected(!previewMode);
        binding.editorPreviewMode.setSelected(previewMode);
        binding.editorEditPanel.setVisibility(previewMode ? View.GONE : View.VISIBLE);
        binding.editorPreviewPanel.setVisibility(previewMode ? View.VISIBLE : View.GONE);
    }

    private void showHistory() {
        if (versions.isEmpty()) return;
        List<ContentVersionEntity> history = versions;
        CharSequence[] titles = new CharSequence[history.size()];
        for (int index = 0; index < titles.length; index++) {
            titles[index] = historyLabel(history.get(index));
        }
        new AlertDialog.Builder(this).setTitle(R.string.sp_editor_history)
                .setItems(titles, (dialog, index) -> showHistoryPreview(history.get(index)))
                .setPositiveButton(R.string.sp_editor_close_image, null).show();
    }

    private String historyLabel(ContentVersionEntity version) {
        String channel = getString("INSTAGRAM".equals(target.platform)
                ? R.string.agent_instagram : R.string.agent_facebook);
        java.text.DateFormat format = android.text.format.DateFormat.getMediumDateFormat(this);
        java.util.Date date = new java.util.Date(version.createdAt);
        String timestamp = format.format(date) + " " + android.text.format.DateFormat.getTimeFormat(this).format(date);
        return getString(R.string.editor_history_row, channel, versionNumber(version.versionId), timestamp,
                getString(approvedHistory.contains(version.versionId)
                        ? R.string.sp_editor_approved : R.string.editor_history_unapproved));
    }

    private void showHistoryPreview(ContentVersionEntity version) {
        String title = historyLabel(version);
        container.io.execute(() -> {
            File file = version.imageReference == null ? null : container.imageStore.file(version.imageReference);
            Bitmap bitmap = file == null ? null : decodePreview(file);
            main.post(() -> {
                if (isFinishing() || isDestroyed() || !version.channelId.equals(channelId)) return;
                ScrollView scroll = new ScrollView(this);
                LinearLayout content = new LinearLayout(this);
                content.setOrientation(LinearLayout.VERTICAL);
                int padding = PrototypeChrome.dp(this, 24);
                content.setPadding(padding, padding / 2, padding, padding / 2);
                TextView caption = new TextView(this);
                caption.setTextAppearance(R.style.TextAppearance_SocialPilot_Body);
                caption.setText(version.text);
                caption.setTextIsSelectable(true);
                content.addView(caption);
                if (bitmap != null) {
                    ImageView image = new ImageView(this);
                    image.setImageBitmap(bitmap);
                    image.setAdjustViewBounds(true);
                    image.setContentDescription(getString(R.string.editor_image_preview));
                    content.addView(image, new LinearLayout.LayoutParams(-1, -2));
                } else if (version.imageReference != null) {
                    TextView missing = new TextView(this);
                    missing.setText(R.string.editor_image_missing);
                    content.addView(missing);
                }
                scroll.addView(content);
                new AlertDialog.Builder(this).setTitle(title).setView(scroll)
                        .setPositiveButton(R.string.sp_editor_close_image, null).show();
            });
        });
    }

    private void showImage() {
        if (currentImage == null) return;
        ImageView image = new ImageView(this);
        image.setImageBitmap(currentImage);
        image.setAdjustViewBounds(true);
        image.setMaxHeight(getResources().getDisplayMetrics().heightPixels * 2 / 3);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription(getString(R.string.editor_image_preview));
        image.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this).setTitle(R.string.sp_editor_view_image).setView(image)
                .setPositiveButton(R.string.sp_editor_close_image, null).show();
    }

    private PublishJobEntity currentPublishJob() {
        if (current == null) return null;
        for (PublishJobEntity job : publishJobs) {
            if (current.versionId.equals(job.approvedVersionId)) return job;
        }
        return null;
    }

    private void renderPublish(boolean changed) {
        boolean canHandoff = loaded && !busy && !enqueueing
                && !changed && !draftConflict && !imageMissing && imageAllowed()
                && target != null && current != null && PublicationProfile.captionAllowed(target.platform, current.text)
                && current.text.equals(PublicationProfile.caption(target.platform, current.text))
                && current.versionId.equals(target.approvedVersionId);
        boolean instagram = target != null && "INSTAGRAM".equals(target.platform);
        int status = publishFeedback;
        if (instagram) {
            binding.publishVersion.setVisibility(canHandoff ? View.VISIBLE : View.GONE);
            binding.publishVersion.setEnabled(canHandoff);
            binding.publishVersion.setText(R.string.instagram_publish);
            status = R.string.editor_publish_instagram_url;
        } else {
            PublishJobEntity job = currentPublishJob();
            boolean canSubmit = canHandoff && publishJobsLoaded
                    && "FACEBOOK".equals(target.platform) && current.imageReference != null;
            boolean canResume = job != null && ("QUEUED".equals(job.state)
                    || "PUBLISHED_URL_PENDING".equals(job.state));
            boolean canRetry = job != null && job.canRetryBeforeDispatch();
            boolean showAction = canSubmit && (job == null || canResume || canRetry);
            binding.publishVersion.setVisibility(showAction ? View.VISIBLE : View.GONE);
            binding.publishVersion.setEnabled(showAction);
            int publishAction = canRetry ? R.string.editor_publish_retry : canResume
                    ? R.string.editor_publish_resume : R.string.editor_publish_button;
            binding.publishVersion.setText(publishAction == R.string.editor_publish_button && current != null
                    ? getString(R.string.sp_editor_queue_version, versionNumber()) : getString(publishAction));
            if (status == 0 && job != null) {
                status = publishHistoryStatus(job, displayedAccount != null
                        && displayedAccount.scope.connectionRevision == job.connectionRevision);
            } else if (status == 0 && current != null && current.imageReference == null) {
                status = R.string.editor_publish_image_required;
            }
        }
        binding.publishStatus.setVisibility(status == 0 ? View.GONE : View.VISIBLE);
        if (status != 0) binding.publishStatus.setText(status);

        PublishJobEntity latest = target == null || publishHistory.isEmpty() ? null : publishHistory.get(0);
        binding.latestPublish.setVisibility(latest == null ? View.GONE : View.VISIBLE);
        if (latest == null) return;
        boolean currentConnection = displayedAccount != null
                && displayedAccount.scope.connectionRevision == latest.connectionRevision;
        String name = getString(instagram ? R.string.agent_instagram : R.string.agent_facebook);
        String account = displayedAccount == null ? latest.channelId : displayedAccount.info.displayName;
        int number = versionNumber(latest.approvedVersionId);
        binding.latestPublishScope.setText(getString(R.string.editor_publish_history_scope, name, account, number));
        binding.latestPublishStatus.setText(publishHistoryStatus(latest, currentConnection));
        int tone = "SUCCESS".equals(latest.state) ? R.color.sp_success
                : "UNKNOWN".equals(latest.state) || "REJECTED".equals(latest.state) ? R.color.sp_warning : R.color.sp_muted;
        binding.latestPublishStatus.setTextColor(androidx.core.content.ContextCompat.getColor(this, tone));
        PrototypeChrome.setStatusMark(binding.latestPublishStatus, tone == R.color.sp_warning ? R.drawable.sp_warn
                : tone == R.color.sp_success ? R.drawable.sp_check : R.drawable.sp_clock);
        PrototypeChrome.setAccentedCard(binding.latestPublish, tone);
        binding.latestPublishTime.setText(android.text.format.DateUtils.formatDateTime(this, latest.createdAt,
                android.text.format.DateUtils.FORMAT_SHOW_DATE | android.text.format.DateUtils.FORMAT_SHOW_TIME));
        binding.openPublishedPost.setVisibility("SUCCESS".equals(latest.state)
                && latest.permalink != null ? View.VISIBLE : View.GONE);
    }

    private int publishHistoryStatus(PublishJobEntity job, boolean currentConnection) {
        switch (job.state) {
            case "QUEUED": return currentConnection
                    ? R.string.editor_publish_queued : R.string.editor_publish_previous_connection;
            case "DISPATCHING": return R.string.editor_publish_sending;
            case "UNKNOWN": return R.string.editor_publish_unknown;
            case "PUBLISHED_URL_PENDING": return R.string.editor_publish_link_pending;
            case "SUCCESS": return R.string.editor_publish_success;
            case "REJECTED": return job.canRetryBeforeDispatch() && "NETWORK_ERROR".equals(job.errorCode)
                    ? R.string.editor_publish_network_before_send : publishRejection(job.errorCode);
            default: return R.string.editor_publish_failed;
        }
    }

    private static int publishRejection(String code) {
        if ("PERMISSION_REQUIRED".equals(code) || "AUTH_REQUIRED".equals(code))
            return R.string.editor_publish_connection_required;
        if ("APPROVAL_REQUIRED".equals(code)) return R.string.editor_unapproved;
        if ("INVALID_CONTENT".equals(code)) return R.string.editor_publish_image_required;
        return R.string.editor_publish_failed;
    }

    private void confirmPublish() {
        if (!binding.publishVersion.isEnabled() || current == null || target == null) return;
        if ("INSTAGRAM".equals(target.platform)) {
            long revision = displayedAccount == null ? 0 : displayedAccount.scope.connectionRevision;
            instagramForm.launch(MainActivity.instagramPublishIntent(this, channelId, revision,
                    briefId, current.versionId, current.text));
            return;
        }
        if (displayedAccount == null) {
            publishFeedback = R.string.editor_publish_connection_required;
            renderPreview();
            return;
        }
        String publishChannelId = channelId;
        String versionId = current.versionId;
        long revision = displayedAccount.scope.connectionRevision;
        PublishJobEntity job = currentPublishJob();
        if (job != null && "PUBLISHED_URL_PENDING".equals(job.state)) {
            enqueuePublish(publishChannelId, versionId, revision, null);
            return;
        }
        String rejectedJobId = job != null && job.canRetryBeforeDispatch() ? job.jobId : null;
        int action = rejectedJobId == null ? R.string.editor_publish_button : R.string.editor_publish_retry;
        new AlertDialog.Builder(this).setTitle(action)
                .setMessage(getString(R.string.editor_publish_confirm_scoped, versionNumber(),
                        displayedAccount.info.displayName))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(action,
                        (dialog, which) -> enqueuePublish(publishChannelId, versionId, revision, rejectedJobId))
                .show();
    }

    private void enqueuePublish(String publishChannelId, String versionId, long revision, String rejectedJobId) {
        if (!binding.publishVersion.isEnabled() || current == null
                || !publishChannelId.equals(channelId) || !versionId.equals(current.versionId)) return;
        enqueueing = true;
        publishFeedback = 0;
        renderPreview();
        container.io.execute(() -> {
            int feedback = R.string.editor_publish_failed;
            try {
                ChannelRepository.Snapshot channel = container.channels.find(publishChannelId);
                if (channel != null && channel.connected() && channel.scope.connectionRevision == revision) {
                    PublishJobDao dao = container.database.publishJobs();
                    PublishRequest request = new PublishRequest(UUID.randomUUID().toString(),
                            publishChannelId, channel.scope.connectionRevision, versionId);
                    long now = System.currentTimeMillis();
                    PublishJobDao.Admission admission = rejectedJobId == null ? dao.admit(request, now)
                            : dao.retryBeforeDispatch(request, now, rejectedJobId);
                    if (admission.jobId != null) {
                        PublishJobEntity job = dao.job(admission.jobId);
                        if (job != null && job.connectionRevision == channel.scope.connectionRevision) {
                            PublishJobWorker.enqueue(getApplicationContext(), job.jobId);
                            feedback = 0;
                        } else {
                            feedback = R.string.editor_publish_unknown;
                        }
                    } else if (admission.decision == PublishJobDao.Decision.APPROVAL_REQUIRED) {
                        feedback = R.string.editor_unapproved;
                    } else if (admission.decision == PublishJobDao.Decision.CONNECTION_CHANGED) {
                        feedback = R.string.editor_publish_connection_required;
                    } else if (admission.decision == PublishJobDao.Decision.RETRY_UNAVAILABLE) {
                        feedback = 0;
                    }
                } else {
                    feedback = R.string.editor_publish_connection_required;
                }
            } catch (RuntimeException storageFailure) {
                feedback = R.string.editor_publish_failed;
            }
            int displayedFeedback = feedback;
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                enqueueing = false;
                if (current != null && publishChannelId.equals(channelId) && versionId.equals(current.versionId)) {
                    publishFeedback = displayedFeedback;
                }
                renderPreview();
            });
        });
    }

    private void openPublishedPost(PublishJobEntity job) {
        if (job == null || job.permalink == null || !"SUCCESS".equals(job.state)) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(job.permalink)));
        } catch (ActivityNotFoundException noBrowser) {
            publishFeedback = R.string.editor_publish_no_browser;
            renderPreview();
        }
    }

    private void save() {
        save(false);
    }

    private void save(boolean leaveAfterSave) {
        if (busy || !loaded || brief == null || target == null) return;
        String text = binding.editorText.getText() == null
                ? "" : PublicationProfile.caption(target.platform, binding.editorText.getText().toString());
        if (text.trim().isEmpty()) { binding.editorText.setError(getString(R.string.editor_text_required)); return; }
        if (draftConflict) {
            new AlertDialog.Builder(this).setTitle(R.string.editor_draft_conflict_title)
                    .setMessage(R.string.editor_draft_conflict_message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setNeutralButton(R.string.editor_discard_draft, (dialog, which) -> load())
                    .setPositiveButton(R.string.editor_apply_draft, (dialog, which) -> {
                        anchorDraftToCurrent();
                        save();
                    }).show();
            return;
        }
        saveFailed = false;
        String expectedId = draftBaseVersionId;
        String image = current == null ? null : current.imageReference;
        long briefRevision = draftBaseBriefRevision;
        busy = true;
        renderPreview();
        container.io.execute(() -> {
            try {
                new com.socialpilot.app.data.repository.VersionMediaStore(container.database)
                        .saveVersion(new ContentVersion(UUID.randomUUID().toString(),
                        briefId, channelId, expectedId, text, image, System.currentTimeMillis()),
                        null, expectedId, briefRevision);
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (leaveAfterSave) finish();
                    else load();
                });
            } catch (RuntimeException error) {
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    keepDraftAndReload();
                });
            }
        });
    }

    private void anchorDraftToCurrent() {
        draftBaseVersionId = current == null ? null : current.versionId;
        draftBaseBriefRevision = brief.updatedAt;
        draftBaseKnown = true;
        draftConflict = false;
    }

    private void keepDraftAndReload() {
        restoredDraft = String.valueOf(binding.editorText.getText());
        load();
        saveFailed = true;
    }

    private void confirmApproval() {
        if (busy || imageMissing || current == null || target == null || !imageAllowed()
                || !PublicationProfile.captionAllowed(target.platform, current.text)
                || !current.text.equals(PublicationProfile.caption(target.platform, current.text))) return;
        if (!current.text.equals(String.valueOf(binding.editorText.getText()))) return;
        new AlertDialog.Builder(this).setTitle(binding.approveVersion.getText())
                .setMessage(R.string.editor_approve_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.editor_approve_button, (dialog, which) -> approve())
                .show();
    }

    private void approve() {
        if (busy || imageMissing || current == null || target == null || !imageAllowed()
                || !PublicationProfile.captionAllowed(target.platform, current.text)
                || !current.text.equals(PublicationProfile.caption(target.platform, current.text))) return;
        if (!current.text.equals(String.valueOf(binding.editorText.getText()))) return;
        String versionId = current.versionId;
        String imageRef = current.imageReference;
        String expectedHash = inspectedImage == null ? null : inspectedImage.sha256;
        String approvalPlatform = target.platform;
        busy = true;
        renderPreview();
        container.io.execute(() -> {
            try {
                PreviewImageInspector.Image checked = imageRef == null ? null
                        : PreviewImageInspector.inspect(container.imageStore.file(imageRef));
                boolean validImage = imageRef == null || checked != null
                        && Objects.equals(expectedHash, checked.sha256)
                        && draftImageAllowed(approvalPlatform, checked);
                if (checked != null) checked.bitmap.recycle();
                if (!validImage) {
                    main.post(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        busy = false;
                        currentImage = null;
                        binding.editorImage.setImageBitmap(null);
                        imageMissing = true;
                        renderPreview();
                    });
                    return;
                }
                container.database.editor().approve(briefId, channelId, versionId,
                        System.currentTimeMillis());
                main.post(() -> { if (!isFinishing() && !isDestroyed()) load(); });
            } catch (RuntimeException error) {
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    busy = false;
                    errorStatus = R.string.editor_approve_error;
                    renderPreview();
                });
            }
        });
    }

    private boolean imageAllowed() {
        return inspectedImage == null ? !imageMissing : target != null
                && draftImageAllowed(target.platform, inspectedImage);
    }

    private static boolean draftImageAllowed(String platform, PreviewImageInspector.Image image) {
        // SP032 local PNG is a draft asset. The independent Instagram URL form validates
        // the actual public JPEG before payload approval; this approval never approves that URL.
        return "INSTAGRAM".equals(platform) || PublicationProfile.imageAllowed(platform, image.mime,
                image.bytes, image.width, image.height);
    }

    private static Bitmap decodePreview(File file) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
        int sample = 1;
        while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }
}
