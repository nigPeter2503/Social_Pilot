package com.socialpilot.app.ui;

import android.os.Bundle;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.data.local.ContentVersionEntity;
import java.io.File;
import java.util.List;
import java.util.UUID;

/** Local per-channel version history. Restoring never transfers the old approval. */
public final class EditorHistoryActivity extends AppCompatActivity {
    public static final String BRIEF_ID = "briefId";
    public static final String CHANNEL_ID = "channelId";

    private String briefId;
    private String channelId;
    private TextView status;
    private LinearLayout entries;
    private SocialPilotApplication app;
    private boolean restoring;
    private int generation;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_editor_history);
        PrototypeChrome.applyInsets(getWindow(), findViewById(android.R.id.content));
        status = findViewById(R.id.historyStatus);
        entries = findViewById(R.id.historyEntries);
        briefId = getIntent().getStringExtra(BRIEF_ID);
        channelId = getIntent().getStringExtra(CHANNEL_ID);
        app = (SocialPilotApplication) getApplication();
        if (briefId == null || channelId == null) {
            status.setText(R.string.history_invalid);
            return;
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (app != null && briefId != null && channelId != null && !restoring) load();
    }

    private void load() {
        int request = ++generation;
        status.setText(R.string.history_loading);
        entries.setEnabled(false);
        app.container().io.execute(() -> {
            History history;
            try {
                AppDatabase db = app.container().database;
                BriefEntity brief = db.briefs().get(briefId);
                BriefTargetEntity link = db.editor().link(briefId, channelId);
                history = brief == null || link == null ? null
                        : new History(brief.updatedAt, link.currentVersionId,
                                link.approvedVersionId, db.editor().history(briefId, channelId));
            } catch (RuntimeException error) {
                history = null;
            }
            History result = history;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || request != generation) return;
                render(result);
            });
        });
    }

    private void render(History history) {
        entries.removeAllViews();
        entries.setEnabled(true);
        if (history == null) {
            status.setText(R.string.history_invalid);
            return;
        }
        if (history.versions.isEmpty()) {
            status.setText(R.string.history_empty);
            return;
        }
        status.setText(R.string.history_title);
        for (int index = history.versions.size() - 1; index >= 0; index--) {
            ContentVersionEntity version = history.versions.get(index);
            boolean current = version.versionId.equals(history.currentVersionId);
            boolean approved = version.versionId.equals(history.approvedVersionId);
            TextView detail = new TextView(this);
            String state = getString(current ? R.string.history_current
                    : R.string.history_old);
            if (approved) state += " · " + getString(R.string.history_approved);
            String image = version.imageReference == null ? "" : "\n"
                    + getString(app.container().imageStore.file(version.imageReference) == null
                    ? R.string.history_image_missing : R.string.history_image_available);
            detail.setText(state + " · " + version.versionId + "\n" + version.text + image);
            detail.setTextSize(16);
            detail.setPadding(0, 16, 0, 8);
            entries.addView(detail);
            File imageFile = app.container().imageStore.file(version.imageReference);
            if (imageFile != null) {
                Button viewImage = new Button(this);
                viewImage.setText(R.string.history_view_image);
                viewImage.setContentDescription(getString(R.string.history_view_image) + " "
                        + version.versionId);
                viewImage.setOnClickListener(view -> showImage(imageFile));
                entries.addView(viewImage);
            }
            if (!current) {
                Button restore = new Button(this);
                restore.setText(R.string.history_restore);
                restore.setContentDescription(getString(R.string.history_restore) + " "
                        + version.versionId);
                restore.setEnabled(!restoring && (version.imageReference == null || imageFile != null));
                restore.setOnClickListener(view -> new AlertDialog.Builder(this)
                        .setMessage(R.string.history_restore_confirm)
                        .setPositiveButton(R.string.history_restore, (dialog, which) ->
                                restore(version.versionId, history.currentVersionId,
                                        history.briefUpdatedAt))
                        .setNegativeButton(android.R.string.cancel, null).show());
                entries.addView(restore);
            }
        }
    }

    private void showImage(File file) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        int sample = 1;
        while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) {
            sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (bitmap == null) {
            Toast.makeText(this, R.string.history_image_missing, Toast.LENGTH_SHORT).show();
            return;
        }
        ImageView image = new ImageView(this);
        image.setImageBitmap(bitmap);
        image.setAdjustViewBounds(true);
        new AlertDialog.Builder(this).setView(image)
                .setPositiveButton(android.R.string.ok, null).show();
    }

    private void restore(String sourceVersionId, String expectedCurrentVersionId,
            long expectedBriefUpdatedAt) {
        if (restoring) return;
        restoring = true;
        generation++;
        entries.setEnabled(false);
        for (int index = 0; index < entries.getChildCount(); index++) {
            View child = entries.getChildAt(index);
            if (child instanceof Button) child.setEnabled(false);
        }
        app.container().io.execute(() -> {
            int result;
            try {
                ContentVersionEntity source = app.container().database.editor().version(sourceVersionId);
                if (source == null) throw new IllegalStateException("History source changed");
                // Recheck on the worker after confirmation: cleanup may remove the file
                // while the dialog is open. Keep the current version and approval intact.
                if (source.imageReference != null && !readableImage(source.imageReference)) {
                    result = R.string.history_image_unreadable;
                } else {
                app.container().database.editor().restoreVersion(briefId, channelId,
                        sourceVersionId, UUID.randomUUID().toString(), expectedCurrentVersionId,
                        expectedBriefUpdatedAt, System.currentTimeMillis());
                result = R.string.history_restored;
                }
            } catch (IllegalStateException stale) {
                result = R.string.history_stale;
            } catch (RuntimeException error) {
                result = R.string.history_error;
            }
            int message = result;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                restoring = false;
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                load();
            });
        });
    }

    private boolean readableImage(String reference) {
        File file = app.container().imageStore.file(reference);
        if (file == null || file.length() == 0 || !file.canRead()) return false;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (options.outWidth <= 0 || options.outHeight <= 0) return false;
        options.inSampleSize = 1;
        while (options.outWidth / options.inSampleSize > 512
                || options.outHeight / options.inSampleSize > 512) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        Bitmap decoded = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (decoded == null) return false;
        decoded.recycle();
        return true;
    }

    private static final class History {
        final long briefUpdatedAt;
        final String currentVersionId;
        final String approvedVersionId;
        final List<ContentVersionEntity> versions;

        History(long briefUpdatedAt, String currentVersionId, String approvedVersionId,
                List<ContentVersionEntity> versions) {
            this.briefUpdatedAt = briefUpdatedAt;
            this.currentVersionId = currentVersionId;
            this.approvedVersionId = approvedVersionId;
            this.versions = versions;
        }
    }
}
