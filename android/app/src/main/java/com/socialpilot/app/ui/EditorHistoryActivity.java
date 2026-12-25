package com.socialpilot.app.ui;

import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import com.socialpilot.app.R;
import com.socialpilot.app.data.repository.EditorHistoryRepository.History;

/** Local per-channel version history. Restoring never transfers the old approval. */
public final class EditorHistoryActivity extends AppCompatActivity {
    public static final String BRIEF_ID = "briefId";
    public static final String CHANNEL_ID = "channelId";

    private String briefId;
    private String channelId;
    private TextView status;
    private LinearLayout entries;
    private EditorHistoryViewModel model;
    private AlertDialog imageDialog;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_editor_history);
        PrototypeChrome.applyInsets(getWindow(), findViewById(android.R.id.content));
        status = findViewById(R.id.historyStatus);
        entries = findViewById(R.id.historyEntries);
        briefId = getIntent().getStringExtra(BRIEF_ID);
        channelId = getIntent().getStringExtra(CHANNEL_ID);
        if (briefId == null || channelId == null) {
            status.setText(R.string.history_invalid);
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
            imageDialog = new AlertDialog.Builder(this).setView(image)
                    .setPositiveButton(android.R.string.ok, null).show();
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

    private void render(EditorHistoryViewModel.State state) {
        entries.removeAllViews();
        History history = state.history();
        if (state.loading()) {
            status.setText(R.string.history_loading);
        } else if (history == null) {
            status.setText(R.string.history_invalid);
        } else if (history.entries().isEmpty()) {
            status.setText(R.string.history_empty);
        } else {
            status.setText(R.string.history_title);
        }
        if (history == null) return;
        boolean busy = state.loading() || state.restoring();
        for (int index = history.entries().size() - 1; index >= 0; index--) {
            var entry = history.entries().get(index);
            var version = entry.version();
            boolean current = version.versionId.equals(history.currentVersionId());
            boolean approved = version.versionId.equals(history.approvedVersionId());
            TextView detail = new TextView(this);
            String label = getString(current ? R.string.history_current : R.string.history_old);
            if (approved) label += " · " + getString(R.string.history_approved);
            String image = version.imageReference == null ? "" : "\n"
                    + getString(entry.imageAvailable()
                    ? R.string.history_image_available : R.string.history_image_missing);
            String description = entry.description() == null ? "" : "\n"
                    + getString(R.string.alt_title) + "\n" + entry.description();
            detail.setText(label + " · " + version.versionId + "\n" + version.text + image + description);
            detail.setTextSize(16);
            detail.setPadding(0, 16, 0, 8);
            entries.addView(detail);
            if (entry.imageAvailable()) {
                Button viewImage = new Button(this);
                viewImage.setText(R.string.history_view_image);
                viewImage.setContentDescription(getString(R.string.history_view_image) + " "
                        + version.versionId);
                viewImage.setEnabled(!busy);
                viewImage.setOnClickListener(view -> model.showImage(version.imageReference));
                entries.addView(viewImage);
            }
            if (!current) {
                Button restore = new Button(this);
                restore.setText(R.string.history_restore);
                restore.setContentDescription(getString(R.string.history_restore) + " "
                        + version.versionId);
                restore.setEnabled(!busy && (version.imageReference == null || entry.imageAvailable()));
                restore.setOnClickListener(view -> new AlertDialog.Builder(this)
                        .setMessage(R.string.history_restore_confirm)
                        .setPositiveButton(R.string.history_restore, (dialog, which) ->
                                model.restore(briefId, channelId, version.versionId, history))
                        .setNegativeButton(android.R.string.cancel, null).show());
                entries.addView(restore);
            }
        }
    }
}
