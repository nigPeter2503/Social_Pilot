package com.socialpilot.app.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.PrimaryKey;

/** The exact image bytes and description of one version. Versions may share a file but not a description. */
@Entity(tableName = "version_media", foreignKeys = @ForeignKey(
        entity = ContentVersionEntity.class, parentColumns = "versionId",
        childColumns = "versionId", onDelete = ForeignKey.CASCADE))
public final class VersionMediaEntity {
    @PrimaryKey @NonNull public String versionId;
    @NonNull public String imageReference;
    @NonNull public String sha256;
    @NonNull public String mimeType;
    public int width;
    public int height;
    public long byteSize;
    public String altText;

    public VersionMediaEntity(@NonNull String versionId, @NonNull String imageReference, @NonNull String sha256,
            @NonNull String mimeType, int width, int height, long byteSize, String altText) {
        this.versionId = versionId;
        this.imageReference = imageReference;
        this.sha256 = sha256;
        this.mimeType = mimeType;
        this.width = width;
        this.height = height;
        this.byteSize = byteSize;
        this.altText = altText;
    }
}
