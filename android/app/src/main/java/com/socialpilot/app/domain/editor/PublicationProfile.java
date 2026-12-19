package com.socialpilot.app.domain.editor;

/** Product profile acknowledged in SP-036/SP-025; not a claim about provider maxima. */
public final class PublicationProfile {
    public static final int CAPTION_LIMIT = 2200;
    private PublicationProfile() { }

    public static String caption(String platform, String text) {
        String value = text == null ? "" : text;
        return "INSTAGRAM".equals(platform) ? value.trim() : value;
    }

    public static boolean captionAllowed(String platform, String text) {
        String value = caption(platform, text);
        return !value.trim().isEmpty()
                && value.codePointCount(0, value.length()) <= CAPTION_LIMIT;
    }

    public static boolean imageAllowed(String platform, String mime, long bytes, int width, int height) {
        if (bytes <= 0 || width <= 0 || height <= 0) return false;
        if ("FACEBOOK".equals(platform)) {
            return bytes <= 10_000_000 && ("image/jpeg".equals(mime) || "image/png".equals(mime));
        }
        if ("INSTAGRAM".equals(platform)) {
            return "image/jpeg".equals(mime) && bytes <= 8_000_000 && width >= 320 && width <= 1440
                    && (long) width * 5 >= (long) height * 4
                    && (long) width * 100 <= (long) height * 191;
        }
        return false;
    }
}
