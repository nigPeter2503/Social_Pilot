package com.socialpilot.app.data.repository;

import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.ContentVersionEntity;
import com.socialpilot.app.data.local.VersionMediaEntity;
import com.socialpilot.app.domain.editor.ContentVersion;
import com.socialpilot.app.domain.editor.VersionMedia;
import java.util.Objects;

/**
 * Writes a version together with its image facts and description. Each call is one Room transaction and
 * keeps the EditorDao checks: a changed brief, current version or connection saves nothing. New versions
 * are never approved. Run off the main thread.
 */
public final class VersionMediaStore {
    private final AppDatabase db;

    public VersionMediaStore(AppDatabase db) { this.db = Objects.requireNonNull(db); }

    /** Null for versions without an image and for versions saved before image facts were recorded. */
    public VersionMediaEntity find(String versionId) { return db.versionMedia().find(versionId); }

    /** Manual edit. Keeping the image keeps its description, a different image starts without one. */
    public void saveVersion(ContentVersion version, VersionMedia measured, String expectedCurrentVersionId,
            long expectedBriefUpdatedAt) {
        db.runInTransaction(() -> {
            db.editor().saveVersion(version, expectedCurrentVersionId, expectedBriefUpdatedAt);
            attach(version, measured);
        });
    }

    /** AI output. The connection revision is checked in the same transaction. */
    public void saveGeneratedVersion(ContentVersion version, VersionMedia measured, String expectedCurrentVersionId,
            long expectedBriefUpdatedAt, long expectedConnectionRevision) {
        db.runInTransaction(() -> {
            db.editor().saveGeneratedVersion(version, expectedCurrentVersionId, expectedBriefUpdatedAt,
                    expectedConnectionRevision);
            attach(version, measured);
        });
    }

    /** Description typed by the user. Blank text removes it. Creates an unapproved child of the current version. */
    public void describe(String briefId, String channelId, String newVersionId, String altText, VersionMedia measured,
            String expectedCurrentVersionId, long expectedBriefUpdatedAt, long createdAtEpochMillis) {
        db.runInTransaction(() -> {
            ContentVersion next = sameContent(briefId, channelId, newVersionId, expectedCurrentVersionId,
                    createdAtEpochMillis);
            db.editor().saveVersion(next, expectedCurrentVersionId, expectedBriefUpdatedAt);
            put(next, altText, measured, find(expectedCurrentVersionId));
        });
    }

    /** Suggested description accepted by the user. Also rejects a retired connection revision. */
    public void describeGenerated(String briefId, String channelId, String newVersionId, String altText,
            VersionMedia measured, String expectedCurrentVersionId, long expectedBriefUpdatedAt,
            long expectedConnectionRevision, long createdAtEpochMillis) {
        db.runInTransaction(() -> {
            ContentVersion next = sameContent(briefId, channelId, newVersionId, expectedCurrentVersionId,
                    createdAtEpochMillis);
            db.editor().saveGeneratedVersion(next, expectedCurrentVersionId, expectedBriefUpdatedAt,
                    expectedConnectionRevision);
            put(next, altText, measured, find(expectedCurrentVersionId));
        });
    }

    /** Restores text, image and description of an older version, without its approval. */
    public void restoreVersion(String briefId, String channelId, String sourceVersionId, String newVersionId,
            String expectedCurrentVersionId, long expectedBriefUpdatedAt, long createdAtEpochMillis) {
        db.runInTransaction(() -> {
            db.editor().restoreVersion(briefId, channelId, sourceVersionId, newVersionId, expectedCurrentVersionId,
                    expectedBriefUpdatedAt, createdAtEpochMillis);
            VersionMediaEntity source = find(sourceVersionId);
            if (source != null) copy(source, newVersionId);
        });
    }

    private ContentVersion sameContent(String briefId, String channelId, String newVersionId, String currentId,
            long createdAt) {
        ContentVersionEntity current = currentId == null ? null : db.editor().version(currentId);
        if (current == null || current.imageReference == null || !current.briefId.equals(briefId)
                || !current.channelId.equals(channelId)) {
            throw new IllegalArgumentException("a description needs the current version and its image");
        }
        return new ContentVersion(newVersionId, briefId, channelId, currentId, current.text,
                current.imageReference, createdAt);
    }

    private void attach(ContentVersion version, VersionMedia measured) {
        if (version.imageReference() == null) {
            if (measured != null) throw new IllegalArgumentException("version has no image");
            return;
        }
        VersionMediaEntity parent = version.parentVersionId() == null ? null : find(version.parentVersionId());
        boolean sameImage = parent != null && parent.imageReference.equals(version.imageReference());
        if (sameImage) put(version, parent.altText, measured == null ? facts(parent) : measured, parent);
        else if (measured != null) put(version, null, measured, null);
    }

    private void put(ContentVersion version, String altText, VersionMedia measured, VersionMediaEntity stored) {
        if (measured == null || !measured.imageReference().equals(version.imageReference())) {
            throw new IllegalArgumentException("image facts must belong to this version");
        }
        // The same reference with other bytes means the description may belong to a different picture.
        if (stored != null && !facts(stored).equals(measured)) {
            throw new IllegalStateException("image bytes changed under the same reference");
        }
        db.versionMedia().insert(new VersionMediaEntity(version.versionId(), measured.imageReference(),
                measured.sha256(), measured.mimeType(), measured.width(), measured.height(), measured.byteSize(),
                altText == null || altText.isBlank() ? null : altText.trim()));
    }

    private void copy(VersionMediaEntity source, String versionId) {
        db.versionMedia().insert(new VersionMediaEntity(versionId, source.imageReference, source.sha256,
                source.mimeType, source.width, source.height, source.byteSize, source.altText));
    }

    private static VersionMedia facts(VersionMediaEntity row) {
        return new VersionMedia(row.imageReference, row.sha256, row.mimeType, row.width, row.height, row.byteSize);
    }
}
