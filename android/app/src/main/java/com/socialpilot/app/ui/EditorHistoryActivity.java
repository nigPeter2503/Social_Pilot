package com.socialpilot.app.ui;

import android.os.Bundle;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.view.View;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.socialpilot.app.R;
import com.socialpilot.app.data.repository.EditorHistoryRepository.History;
import com.socialpilot.app.databinding.ActivityEditorHistoryBinding;

/** Local per-channel version history. Restoring never transfers the old approval. */
public final class EditorHistoryActivity extends AppCompatActivity {
    public static final String BRIEF_ID = "briefId";
    public static final String CHANNEL_ID = "channelId";

    private String briefId;
    private String channelId;
    private ActivityEditorHistoryBinding binding;
    private EditorHistoryViewModel model;
    private AlertDialog imageDialog;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityEditorHistoryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyInsets(getWindow(), binding.getRoot());
        binding.header.headerTitle.setText(R.string.history_title);
        binding.header.headerBack.setOnClickListener(view -> finish());
        briefId = getIntent().getStringExtra(BRIEF_ID);
        channelId = getIntent().getStringExtra(CHANNEL_ID);
        if (briefId == null || channelId == null) {
            show(R.string.history_invalid);
            return;
        }
        model = new ViewModelProvider(this).get(EditorHistoryViewModel.class);
        model.state().observe(this, this::render);
        model.restoreResult().observe(this, result -> {
            if (result == null) return;
            model.dismissRestoreResult();
            int message = switch (result) {
                case RESTORED -> R.string.history_restored;
                case STALE -> R.string.history_stale;
                case IMAGE_UNREADABLE -> R.string.history_image_unreadable;
                case ERROR -> R.string.history_error;
            };
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        });
        model.imagePreview().observe(this, preview -> {
            if (preview == null) return;
            model.cancelImage();
            if (isFinishing() || isDestroyed()
                    || !getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED)) {
                if (preview.bitmap() != null) preview.bitmap().recycle();
                return;
            }
            if (preview.bitmap() == null) {
                Toast.makeText(this, R.string.history_image_missing, Toast.LENGTH_SHORT).show();
                return;
            }
            ImageView image = new ImageView(this);
            image.setImageBitmap(preview.bitmap());
            image.setAdjustViewBounds(true);
            if (imageDialog != null) imageDialog.dismiss();
            imageDialog = new MaterialAlertDialogBuilder(this).setView(image)
                    .setPositiveButton(R.string.sp_close, null).show();
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (model != null) model.load(briefId, channelId);
    }

    @Override protected void onPause() {
        if (model != null) model.cancelImage();
        if (imageDialog != null) {
            imageDialog.dismiss();
            imageDialog = null;
        }
        super.onPause();
    }

    private void show(int message) {
        binding.historyStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) UiKit.setMessage(binding.historyStatus, UiKit.Tone.INFO, getString(message));
    }

    private void render(EditorHistoryViewModel.State state) {
        binding.historyEntries.removeAllViews();
        History history = state.history();
        boolean empty = history == null || history.entries().isEmpty();
        show(state.loading() && empty ? R.string.history_loading : history == null ? R.string.history_invalid
                : empty ? R.string.history_empty : 0);
        binding.historyNote.setVisibility(empty || history.entries().size() < 2 ? View.GONE : View.VISIBLE);
        if (history == null) return;
        boolean busy = state.loading() || state.restoring();
        for (int index = history.entries().size() - 1; index >= 0; index--) {
            var entry = history.entries().get(index);
            var version = entry.version();
            boolean current = version.versionId.equals(history.currentVersionId());
            boolean approved = version.versionId.equals(history.approvedVersionId());
            String name = "v" + (index + 1);
            LinearLayout card = UiKit.card(binding.historyEntries);
            LinearLayout top = UiKit.row(card, 8);
            LinearLayout labels = UiKit.grow(UiKit.column(top, 4));
            UiKit.text(labels, R.style.TextAppearance_SocialPilot_Section,
                    current ? getString(R.string.history_current, name) : name);
            UiKit.text(labels, R.style.TextAppearance_SocialPilot_Support, DateUtils.formatDateTime(this,
                    version.createdAt, DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME
                            | DateUtils.FORMAT_NUMERIC_DATE));
            if (approved || current) {
                UiKit.setBadge(UiKit.badge(top), approved ? UiKit.Tone.OK : UiKit.Tone.INFO,
                        approved ? R.drawable.sp_check : R.drawable.sp_clock,
                        getString(approved ? R.string.history_approved : R.string.sp_editor_draft));
            }
            // Blank lines would use up the three lines of the excerpt; the full text keeps them.
            String excerpt = version.text.trim().replaceAll("\\s*\\n\\s*", " ");
            TextView body = UiKit.text(card, R.style.TextAppearance_SocialPilot_Body, excerpt);
            body.setMaxLines(3);
            body.setEllipsize(TextUtils.TruncateAt.END);
            body.setOnClickListener(view -> {
                boolean expand = body.getMaxLines() == 3;
                body.setMaxLines(expand ? Integer.MAX_VALUE : 3);
                body.setText(expand ? version.text : excerpt);
            });
            if (entry.description() != null) UiKit.text(card, R.style.TextAppearance_SocialPilot_Support,
                    getString(R.string.agent_stage_status, getString(R.string.alt_title), entry.description()));
            if (version.imageReference != null && !entry.imageAvailable()) {
                UiKit.message(card, UiKit.Tone.WARN, getString(R.string.history_image_missing));
            }
            if (!entry.imageAvailable() && current) continue;
            LinearLayout actions = UiKit.cardActions(card);
            if (entry.imageAvailable()) {
                MaterialButton viewImage = UiKit.textButton(actions, getString(R.string.history_view_image), 0,
                        view -> model.showImage(version.imageReference));
                viewImage.setContentDescription(getString(R.string.history_view_image) + " " + name);
                viewImage.setTag("image-" + version.versionId);
                viewImage.setEnabled(!busy);
            }
            UiKit.spacer(actions);
            if (current) continue;
            MaterialButton restore = UiKit.textButton(actions, getString(R.string.history_restore_named, name), 0,
                    view -> new MaterialAlertDialogBuilder(this)
                            .setTitle(getString(R.string.history_restore_title, name))
                            .setMessage(R.string.history_restore_confirm)
                            .setPositiveButton(R.string.history_restore, (dialog, which) ->
                                    model.restore(briefId, channelId, version.versionId, history))
                            .setNegativeButton(android.R.string.cancel, null).show());
            // The version id stays off screen; the tag keeps each action addressable.
            restore.setTag("restore-" + version.versionId);
            restore.setEnabled(!busy && (version.imageReference == null || entry.imageAvailable()));
        }
    }
}
