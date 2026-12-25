package com.socialpilot.app.data.repository;

import android.graphics.Bitmap;
import com.socialpilot.app.data.ai.image.ImageStore;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.domain.editor.VersionMedia;
import java.util.UUID;

/** Worker-only access to the image and description of one current version. */
public final class AltTextRepository {
    public record Draft(String briefId, String channelId, String versionId, long briefRevision,
            long connectionRevision, VersionMedia image, String description, Bitmap preview) {}

    private final AppDatabase database;
    private final ImageStore images;
    private final VersionMediaStore media;

    public AltTextRepository(AppDatabase database, ImageStore images) {
        this.database = database;
        this.images = images;
        media = new VersionMediaStore(database);
    }

    public Draft load(String briefId, String channelId) {
        return database.runInTransaction(() -> {
            var brief = database.briefs().get(briefId);
            var target = database.editor().link(briefId, channelId);
            var channel = database.channels().find(channelId);
            var version = target == null ? null : database.editor().version(target.currentVersionId);
            if (brief == null || version == null || channel == null
                    || "DISCONNECTED".equals(channel.status) || version.imageReference == null) {
                throw new IllegalStateException("Current image unavailable");
            }
            var inspected = PreviewImageInspector.inspect(images.file(version.imageReference));
            if (inspected == null) throw new IllegalStateException("Unreadable image");
            var facts = new VersionMedia(version.imageReference, inspected.sha256, inspected.mime,
                    inspected.width, inspected.height, inspected.bytes);
            var stored = media.find(version.versionId);
            if (stored != null && (!stored.imageReference.equals(facts.imageReference())
                    || !stored.sha256.equals(facts.sha256()))) {
                inspected.bitmap.recycle();
                throw new IllegalStateException("Image changed");
            }
            return new Draft(briefId, channelId, version.versionId, brief.updatedAt,
                    channel.connectionRevision, facts, stored == null || stored.altText == null
                    ? "" : stored.altText, inspected.bitmap);
        });
    }

    public boolean current(Draft expected) {
        return database.runInTransaction(() -> {
            var brief = database.briefs().get(expected.briefId());
            var target = database.editor().link(expected.briefId(), expected.channelId());
            return brief != null && brief.updatedAt == expected.briefRevision() && target != null
                    && expected.versionId().equals(target.currentVersionId)
                    && database.channels().isActiveRevision(expected.channelId(), expected.connectionRevision());
        });
    }

    public Draft save(Draft expected, String description) {
        var inspected = PreviewImageInspector.inspect(images.file(expected.image().imageReference()));
        if (inspected == null) throw new IllegalStateException("Unreadable image");
        try {
            var facts = new VersionMedia(expected.image().imageReference(), inspected.sha256,
                    inspected.mime, inspected.width, inspected.height, inspected.bytes);
            if (!expected.image().equals(facts)) throw new IllegalStateException("Image changed");
            // Pin the connection revision for typed text as well as accepted AI suggestions.
            String versionId = UUID.randomUUID().toString();
            return database.runInTransaction(() -> {
                media.describeGenerated(expected.briefId(), expected.channelId(), versionId,
                        description, facts, expected.versionId(), expected.briefRevision(),
                        expected.connectionRevision(), System.currentTimeMillis());
                var saved = media.find(versionId);
                return new Draft(expected.briefId(), expected.channelId(), versionId,
                        expected.briefRevision(), expected.connectionRevision(), facts,
                        saved.altText == null ? "" : saved.altText, expected.preview());
            });
        } finally {
            inspected.bitmap.recycle();
        }
    }
}
