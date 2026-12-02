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
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.core.AppContainer;
import com.socialpilot.app.core.PublishJobWorker;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.local.ContentVersionEntity;
import com.socialpilot.app.data.local.PublishJobDao;
import com.socialpilot.app.data.local.PublishJobEntity;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.databinding.ActivityEditorPreviewBinding;
import com.socialpilot.app.domain.editor.ContentVersion;
import com.socialpilot.app.domain.contract.social.PublishRequest;
import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Local text preview and version approval for one brief/channel target. */
public final class EditorPreviewActivity extends AppCompatActivity {
    public static final String BRIEF_ID = "briefId";
    public static final String CHANNEL_ID = "channelId";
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
    private boolean loaded;
    private boolean userEdited;
    private boolean applyingLoadedText;
    private Bitmap currentImage;
    private boolean imageMissing;
    private List<PublishJobEntity> publishJobs = Collections.emptyList();
    private boolean enqueueing;
    private int publishFeedback;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityEditorPreviewBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        container = ((SocialPilotApplication) getApplication()).container();
        briefId = getIntent().getStringExtra(BRIEF_ID);
        channelId = getIntent().getStringExtra(CHANNEL_ID);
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
        binding.publishVersion.setOnClickListener(view -> confirmPublish());
        binding.openPublishedPost.setOnClickListener(view -> openPublishedPost());
        container.database.publishJobs().observeJobs(briefId, channelId).observe(this, jobs -> {
            publishJobs = jobs == null ? Collections.emptyList() : jobs;
            renderPreview();
        });
        renderPreview();
        load();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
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
        imageMissing = false;
        binding.editorImage.setImageBitmap(null);
        renderPreview();
        container.io.execute(() -> {
            try {
                BriefEntity foundBrief = container.database.briefs().get(briefId);
                BriefTargetEntity foundTarget = container.database.editor().link(briefId, channelId);
                ContentVersionEntity foundVersion = foundTarget == null
                        || foundTarget.currentVersionId == null ? null
                        : container.database.editor().version(foundTarget.currentVersionId);
                Bitmap foundImage = null;
                boolean missingImage = false;
                if (foundVersion != null && foundVersion.imageReference != null) {
                    File imageFile = container.imageStore.file(foundVersion.imageReference);
                    foundImage = imageFile == null ? null : decodePreview(imageFile);
                    missingImage = foundImage == null;
                }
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
                    currentImage = previewImage;
                    imageMissing = previewMissing;
                    binding.editorImage.setImageBitmap(previewImage);
                    binding.editorTitle.setText(getString(R.string.editor_title_for,
                            foundBrief.topic, foundTarget.platform));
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
        boolean changed = !text.equals(savedText);
        int count = text.codePointCount(0, text.length());
        binding.editorCount.setText(getResources().getQuantityString(
                R.plurals.editor_character_count, count, count));
        binding.editorPreview.setText(text.trim().isEmpty() ? getString(R.string.editor_preview_empty) : text);
        binding.editorImage.setVisibility(currentImage == null ? View.GONE : View.VISIBLE);
        binding.editorImageStatus.setVisibility(imageMissing ? View.VISIBLE : View.GONE);
        if (imageMissing) binding.editorImageStatus.setText(R.string.editor_image_missing);
        if (errorStatus != 0) {
            binding.editorStatus.setText(errorStatus);
        } else if (brief != null && target != null) {
            binding.editorStatus.setText(draftConflict ? R.string.editor_draft_conflict
                    : changed ? R.string.editor_unsaved
                    : current == null ? R.string.editor_no_version
                    : current.versionId.equals(target.approvedVersionId)
                    ? R.string.editor_approved : R.string.editor_unapproved);
        }
        binding.editorText.setEnabled(!busy && errorStatus == 0 && brief != null && target != null);
        binding.saveVersion.setEnabled(!busy && errorStatus == 0 && brief != null && target != null
                && (changed || draftConflict) && !text.trim().isEmpty());
        binding.approveVersion.setEnabled(!busy && errorStatus == 0 && current != null && !changed
                && !draftConflict && !imageMissing
                && target != null && !current.versionId.equals(target.approvedVersionId));
        binding.editorBusy.setVisibility(busy ? View.VISIBLE : View.GONE);
        renderPublish(changed);
    }

    private PublishJobEntity currentPublishJob() {
        if (current == null) return null;
        for (PublishJobEntity job : publishJobs) {
            if (current.versionId.equals(job.approvedVersionId)) return job;
        }
        return null;
    }

    private void renderPublish(boolean changed) {
        PublishJobEntity job = currentPublishJob();
        boolean canSubmit = loaded && !busy && !enqueueing && !changed && !draftConflict && !imageMissing
                && target != null && current != null && current.versionId.equals(target.approvedVersionId)
                && "FACEBOOK".equals(target.platform) && current.imageReference != null;
        boolean canResume = job != null && ("QUEUED".equals(job.state) || "PUBLISHED_URL_PENDING".equals(job.state));
        boolean canRetry = job != null && job.canRetryBeforeDispatch();
        binding.publishVersion.setEnabled(canSubmit && (job == null || canResume || canRetry));
        int publishAction = canRetry ? R.string.editor_publish_retry : canResume
                ? R.string.editor_publish_resume : R.string.editor_publish_button;
        binding.publishVersion.setText(publishAction);
        binding.openPublishedPost.setVisibility(job != null && "SUCCESS".equals(job.state)
                && job.permalink != null ? View.VISIBLE : View.GONE);
        int status = publishFeedback;
        if (status == 0 && job != null) {
            switch (job.state) {
                case "QUEUED": status = R.string.editor_publish_queued; break;
                case "DISPATCHING": status = R.string.editor_publish_sending; break;
                case "UNKNOWN": status = R.string.editor_publish_unknown; break;
                case "PUBLISHED_URL_PENDING": status = R.string.editor_publish_link_pending; break;
                case "SUCCESS": status = R.string.editor_publish_success; break;
                case "REJECTED":
                    status = canRetry && "NETWORK_ERROR".equals(job.errorCode)
                            ? R.string.editor_publish_network_before_send : publishRejection(job.errorCode);
                    break;
                default: break;
            }
        } else if (status == 0 && target != null && "INSTAGRAM".equals(target.platform)) {
            status = R.string.editor_publish_instagram_pending;
        } else if (status == 0 && current != null && current.imageReference == null) {
            status = R.string.editor_publish_image_required;
        }
        binding.publishStatus.setVisibility(status == 0 ? View.GONE : View.VISIBLE);
        if (status != 0) binding.publishStatus.setText(status);
    }

    private static int publishRejection(String code) {
        if ("PERMISSION_REQUIRED".equals(code) || "AUTH_REQUIRED".equals(code))
            return R.string.editor_publish_connection_required;
        if ("APPROVAL_REQUIRED".equals(code)) return R.string.editor_unapproved;
        if ("INVALID_CONTENT".equals(code)) return R.string.editor_publish_image_required;
        return R.string.editor_publish_failed;
    }

    private void confirmPublish() {
        if (!binding.publishVersion.isEnabled() || current == null) return;
        String versionId = current.versionId;
        PublishJobEntity job = currentPublishJob();
        if (job != null && "PUBLISHED_URL_PENDING".equals(job.state)) {
            enqueuePublish(versionId, null);
            return;
        }
        String rejectedJobId = job != null && job.canRetryBeforeDispatch() ? job.jobId : null;
        int action = rejectedJobId == null ? R.string.editor_publish_button : R.string.editor_publish_retry;
        new AlertDialog.Builder(this).setTitle(action)
                .setMessage(R.string.editor_publish_confirm)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(action, (dialog, which) -> enqueuePublish(versionId, rejectedJobId))
                .show();
    }

    private void enqueuePublish(String versionId, String rejectedJobId) {
        if (!binding.publishVersion.isEnabled() || current == null || !versionId.equals(current.versionId)) return;
        enqueueing = true;
        publishFeedback = 0;
        renderPreview();
        container.io.execute(() -> {
            int feedback = R.string.editor_publish_failed;
            try {
                ChannelRepository.Snapshot channel = container.channels.find(channelId);
                if (channel != null && channel.connected()) {
                    PublishJobDao dao = container.database.publishJobs();
                    PublishRequest request = new PublishRequest(UUID.randomUUID().toString(),
                            channelId, channel.scope.connectionRevision, versionId);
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
                if (current != null && versionId.equals(current.versionId)) publishFeedback = displayedFeedback;
                renderPreview();
            });
        });
    }

    private void openPublishedPost() {
        PublishJobEntity job = currentPublishJob();
        if (job == null || job.permalink == null || !"SUCCESS".equals(job.state)) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(job.permalink)));
        } catch (ActivityNotFoundException noBrowser) {
            publishFeedback = R.string.editor_publish_no_browser;
            renderPreview();
        }
    }

    private void save() {
        if (busy || brief == null || target == null) return;
        String text = binding.editorText.getText() == null
                ? "" : binding.editorText.getText().toString().trim();
        if (text.isEmpty()) { binding.editorText.setError(getString(R.string.editor_text_required)); return; }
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
        String expectedId = draftBaseVersionId;
        String image = current == null ? null : current.imageReference;
        long briefRevision = draftBaseBriefRevision;
        busy = true;
        renderPreview();
        container.io.execute(() -> {
            try {
                container.database.editor().saveVersion(new ContentVersion(UUID.randomUUID().toString(),
                        briefId, channelId, expectedId, text, image, System.currentTimeMillis()),
                        expectedId, briefRevision);
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    load();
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
    }

    private void confirmApproval() {
        if (busy || imageMissing || current == null || target == null) return;
        if (!current.text.equals(String.valueOf(binding.editorText.getText()))) return;
        new AlertDialog.Builder(this).setTitle(R.string.editor_approve_title)
                .setMessage(R.string.editor_approve_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.editor_approve_button, (dialog, which) -> approve())
                .show();
    }

    private void approve() {
        if (busy || imageMissing || current == null || target == null) return;
        if (!current.text.equals(String.valueOf(binding.editorText.getText()))) return;
        String versionId = current.versionId;
        String imageRef = current.imageReference;
        busy = true;
        renderPreview();
        container.io.execute(() -> {
            try {
                if (imageRef != null && !imageReadable(imageRef)) {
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

    private boolean imageReadable(String ref) {
        File file = container.imageStore.file(ref);
        if (file == null) return false;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        return bounds.outWidth > 0 && bounds.outHeight > 0;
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
