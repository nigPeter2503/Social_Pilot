package com.socialpilot.app.domain.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Applies only the selected UTF-16 range; the surrounding stored text is never regenerated. */
public final class TextRevision {
    private TextRevision() { }

    public static String replace(String original, int start, int end, String replacement) {
        if (original == null || replacement == null || replacement.trim().isEmpty()
                || start < 0 || end <= start || end > original.length()
                || splitsPair(original, start) || splitsPair(original, end)) {
            throw new IllegalArgumentException("Select a non-empty range on character boundaries");
        }
        return original.substring(0, start) + replacement + original.substring(end);
    }

    private static boolean splitsPair(String text, int offset) {
        return offset > 0 && offset < text.length() && Character.isHighSurrogate(text.charAt(offset - 1))
                && Character.isLowSurrogate(text.charAt(offset));
    }

    public static int openingEnd(String text) {
        int newline = text.indexOf('\n');
        int limit = newline < 0 ? text.length() : newline;
        int end = limit;
        // BreakIterator can merge a lower-case second sentence into the opening.
        // Stop at explicit sentence punctuation and retain the exact following separator/body.
        for (int i = 0; i < limit; i++) {
            char punctuation = text.charAt(i);
            if (punctuation != '.' && punctuation != '!' && punctuation != '?' && punctuation != '…') continue;
            int boundary = i + 1;
            while (boundary < limit && "\"'’”)]".indexOf(text.charAt(boundary)) >= 0) boundary++;
            if (boundary == limit || isSpace(text.charAt(boundary))
                    || Character.getType(text.codePointAt(boundary)) == Character.OTHER_SYMBOL) {
                end = boundary; break;
            }
        }
        // Preserve the separator along with the untouched body.
        while (end > 0 && isSpace(text.charAt(end - 1))) end--;
        return end;
    }

    private static boolean isSpace(char character) {
        return Character.isWhitespace(character) || Character.isSpaceChar(character);
    }

    /** A malformed response is never silently converted into fewer or extra choices. */
    public static List<String> hooks(String json) {
        if (json == null) throw new IllegalArgumentException("Expected three hooks");
        json = json.trim();
        // Accept one whole-response JSON fence, never extract JSON out of surrounding prose.
        if (json.startsWith("```json\n") || json.startsWith("```json\r\n")) {
            int firstLine = json.indexOf('\n');
            if (!json.endsWith("\n```")) throw new IllegalArgumentException("Incomplete JSON fence");
            json = json.substring(firstLine + 1, json.length() - 4).trim();
        }
        JsonElement parsed = JsonParser.parseString(json);
        if (!parsed.isJsonArray()) throw new IllegalArgumentException("Expected three hooks");
        JsonArray array = parsed.getAsJsonArray();
        if (array.size() != 3) throw new IllegalArgumentException("Expected three hooks");
        List<String> hooks = new ArrayList<>();
        for (JsonElement element : array) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
                throw new IllegalArgumentException("Invalid hook");
            String hook = element.getAsString().trim();
            if (hook.isEmpty() || hook.contains("\n") || hook.contains("\r") || hooks.contains(hook))
                throw new IllegalArgumentException("Invalid hook");
            hooks.add(hook);
        }
        return Collections.unmodifiableList(hooks);
    }
}
