package com.socialpilot.app.data.repository;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.IOException;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Worker-only inspection of the exact bounded bytes used to build the preview. */
public final class PreviewImageInspector {
    public static final class Image {
        public final Bitmap bitmap;
        public final String mime, sha256;
        public final int width, height;
        public final long bytes;
        private Image(Bitmap bitmap, String mime, String sha256, int width, int height, long bytes) {
            this.bitmap = bitmap; this.mime = mime; this.sha256 = sha256;
            this.width = width; this.height = height; this.bytes = bytes;
        }
    }

    private PreviewImageInspector() { }

    public static Image inspect(File file) {
        if (file == null || file.length() <= 0 || file.length() > 10_000_000) return null;
        try (FileInputStream input = new FileInputStream(file);
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (output.size() + read > 10_000_000) return null;
                output.write(buffer, 0, read);
            }
            byte[] bytes = output.toByteArray();
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            if (options.outWidth <= 0 || options.outHeight <= 0
                    || !("image/jpeg".equals(options.outMimeType) || "image/png".equals(options.outMimeType))) return null;
            int width = options.outWidth, height = options.outHeight;
            String mime = options.outMimeType;
            options.inSampleSize = 1;
            while (width / options.inSampleSize > 1024 || height / options.inSampleSize > 1024) options.inSampleSize *= 2;
            options.inJustDecodeBounds = false;
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            if (bitmap == null) return null;
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hash = new StringBuilder();
            for (byte value : digest) hash.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
            return new Image(bitmap, mime, hash.toString(), width, height, bytes.length);
        } catch (IOException | NoSuchAlgorithmException error) { return null; }
    }
}
