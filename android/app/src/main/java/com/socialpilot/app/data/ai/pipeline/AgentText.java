package com.socialpilot.app.data.ai.pipeline;

import java.util.regex.Pattern;

/** Never copy a system prompt, a provider error body or a signed link into the user history. */
public final class AgentText {
    private static final Pattern SENSITIVE = Pattern.compile(
            "(?i)\\b(?:authorization|bearer|api[_ -]?key|access[_ -]?token|refresh[_ -]?token|"
            + "client[_ -]?secret|password|x-amz-signature|x-goog-signature|(?:signature|token|secret)\\s*[:=]\\s*\\S+)\\b"
            + "|\\b(?:sk-|AIza|ghp_|github_pat_|eyJ|EAA)[a-zA-Z0-9_\\-]{6,}"
            + "|https?://[^\\s\"<>]*[?@]|<(?:think(?:ing)?|reasoning)\\b");
    private AgentText() {}

    public static boolean sensitive(String text) {
        return text != null && SENSITIVE.matcher(text).find();
    }

    /** The view uses a localized placeholder for suppressed content. */
    public static String display(String text) {
        return sensitive(text) ? null : text;
    }
}
