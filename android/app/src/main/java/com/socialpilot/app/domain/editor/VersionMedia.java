package com.socialpilot.app.domain.editor;

/** Facts measured from the final image bytes. Never build one from a guess or a default. */
public record VersionMedia(String imageReference, String sha256, String mimeType, int width, int height, long byteSize) {
    public VersionMedia {
        if (imageReference == null || imageReference.isBlank()) throw new IllegalArgumentException("imageReference is required");
        if (sha256 == null || !sha256.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("sha256 must be lower-case hex");
        if (mimeType == null || !mimeType.matches("image/[a-z0-9.+-]+")) throw new IllegalArgumentException("image MIME type is required");
        if (width <= 0 || height <= 0 || byteSize <= 0) throw new IllegalArgumentException("image size must be positive");
    }
}
