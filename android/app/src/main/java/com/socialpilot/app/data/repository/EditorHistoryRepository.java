package com.socialpilot.app.data.repository;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import com.socialpilot.app.data.ai.image.ImageStore;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.ContentVersionEntity;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class EditorHistoryRepository {
    public record Entry(ContentVersionEntity version, boolean imageAvailable, String description) {}
    public record History(long briefUpdatedAt, String currentVersionId,
            String approvedVersionId, List<Entry> entries) {}
    public enum RestoreResult { RESTORED, STALE, IMAGE_UNREADABLE, ERROR }

    private final AppDatabase database;
    private final ImageStore images;

    public EditorHistoryRepository(AppDatabase database, ImageStore images) {
        this.database = database;
        this.images = images;
    }

    public History load(String briefId, String channelId) {
        return database.runInTransaction(() -> {
            var brief = database.briefs().get(briefId);
            var link = database.editor().link(briefId, channelId);
            if (brief == null || link == null) return null;
            List<Entry> entries = new ArrayList<>();
            for (var version : database.editor().history(briefId, channelId)) {
                var media = database.versionMedia().find(version.versionId);
                entries.add(new Entry(version, images.file(version.imageReference) != null,
                        media == null ? null : media.altText));
            }
            return new History(brief.updatedAt, link.currentVersionId, link.approvedVersionId, entries);
        });
    }

    public RestoreResult restore(String briefId, String channelId, String sourceVersionId,
            String expectedCurrentVersionId, long expectedBriefUpdatedAt) {
        try {
            var source = database.editor().version(sourceVersionId);
            if (source == null) return RestoreResult.STALE;
            // The file can disappear or become unreadable while confirmation is open.
            if (source.imageReference != null) {
                var media = database.versionMedia().find(sourceVersionId);
                if (media == null) {
                    Bitmap verified = decode(source.imageReference, 512);
                    if (verified == null) return RestoreResult.IMAGE_UNREADABLE;
                    verified.recycle();
                } else {
                    var verified = PreviewImageInspector.inspect(images.file(source.imageReference));
                    if (verified == null) return RestoreResult.IMAGE_UNREADABLE;
                    verified.bitmap.recycle();
                    if (!media.imageReference.equals(source.imageReference)
                            || !media.sha256.equals(verified.sha256)) return RestoreResult.IMAGE_UNREADABLE;
                }
            }
            new VersionMediaStore(database).restoreVersion(briefId, channelId, sourceVersionId,
                    UUID.randomUUID().toString(), expectedCurrentVersionId,
                    expectedBriefUpdatedAt, System.currentTimeMillis());
            return RestoreResult.RESTORED;
        } catch (IllegalStateException stale) {
            return RestoreResult.STALE;
        } catch (RuntimeException failure) {
            return RestoreResult.ERROR;
        }
    }

    public Bitmap loadImage(String reference) {
        return decode(reference, 1024);
    }

    private Bitmap decode(String reference, int maxDimension) {
        File file = images.file(reference);
        if (file == null || !file.canRead() || file.length() == 0) return null;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        options.inSampleSize = 1;
        while (options.outWidth / options.inSampleSize > maxDimension
                || options.outHeight / options.inSampleSize > maxDimension) {
            options.inSampleSize *= 2;
        }
        options.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }
}
