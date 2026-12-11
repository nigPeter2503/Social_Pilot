package com.socialpilot.app.domain.editor;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Extracts a public web URL from ACTION_SEND text without fetching it. */
public final class SharedUrlParser {
    private static final Pattern WEB_URL = Pattern.compile("https?://[^\\s<>]+",
            Pattern.CASE_INSENSITIVE);

    private SharedUrlParser() { }

    public static String firstPublicWebUrl(String sharedText) {
        if (sharedText == null || sharedText.length() > 16_384) return null;
        Matcher matcher = WEB_URL.matcher(sharedText);
        while (matcher.find()) {
            String candidate = matcher.group();
            int wrapper = matcher.start() == 0 ? -1 : "([{"
                    .indexOf(sharedText.charAt(matcher.start() - 1));
            int end = candidate.length();
            while (end > 0 && ".,;:!?".indexOf(candidate.charAt(end - 1)) >= 0) end--;
            // Only punctuation AFTER a real outside wrapper can be removed unambiguously.
            // In "Read https://example.com/?value=!", the final ! belongs to the URL.
            if (wrapper >= 0 && end > 0 && candidate.charAt(end - 1) == ")]}".charAt(wrapper)
                    && count(candidate, ")]}".charAt(wrapper)) > count(candidate, "([{"
                            .charAt(wrapper))) candidate = candidate.substring(0, end);
            while (!candidate.isEmpty()) {
                char last = candidate.charAt(candidate.length() - 1);
                int closing = ")]}".indexOf(last);
                boolean unmatched = closing >= 0
                        && count(candidate, last) > count(candidate, "([{"
                                .charAt(closing));
                if (!unmatched) break;
                candidate = candidate.substring(0, candidate.length() - 1);
            }
            if (candidate.length() > 2048) continue;
            try {
                URI uri = new URI(candidate);
                String host = uri.getHost();
                if (host == null || uri.getUserInfo() != null || uri.getFragment() != null
                        || !host.contains(".") || host.endsWith(".")
                        || host.toLowerCase(java.util.Locale.ROOT).endsWith(".local")
                        || host.matches("[0-9.]+")) continue;
                return candidate;
            } catch (URISyntaxException ignored) {
                // Try another link in the same share text.
            }
        }
        return null;
    }

    private static int count(String text, char symbol) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == symbol) count++;
        return count;
    }
}
