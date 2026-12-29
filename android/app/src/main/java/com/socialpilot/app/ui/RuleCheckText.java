package com.socialpilot.app.ui;

import android.content.Context;
import android.text.TextUtils;
import com.socialpilot.app.R;
import com.socialpilot.app.domain.agent.RuleCheck;

/** Wording for a finished rule check. The model answers in a fixed English format that users should not see. */
final class RuleCheckText {
    private RuleCheckText() {}

    /** What the user should look at before approving, or null when there is nothing. */
    static String notice(Context context, RuleCheck check) {
        String links = links(context, check);
        String verdict = check.verdict == RuleCheck.Verdict.UNPARSED ? context.getString(R.string.agent_check_unread)
                : suggestsReview(check) ? context.getString(R.string.agent_check_open) : null;
        return links == null ? verdict : verdict == null ? links : links + "\n" + verdict;
    }

    /** Replaces the raw answer. An answer in an unknown format is kept, so nothing gets lost. */
    static String result(Context context, RuleCheck check, String raw) {
        if (check.verdict == RuleCheck.Verdict.UNPARSED) {
            String unread = context.getString(R.string.agent_check_unread);
            return raw == null || raw.isEmpty() ? unread : unread + "\n" + raw;
        }
        if (!suggestsReview(check)) return context.getString(R.string.agent_check_ok);
        StringBuilder text = new StringBuilder(context.getString(R.string.agent_check_revise));
        for (String issue : check.modelIssues) text.append("\n• ").append(issue);
        return text.toString();
    }

    /** The log has no separate notice, so the links follow the result. */
    static String log(Context context, RuleCheck check, String raw) {
        String links = links(context, check);
        String result = result(context, check, raw);
        return links == null ? result : result + "\n" + links;
    }

    private static boolean suggestsReview(RuleCheck check) {
        return check.verdict == RuleCheck.Verdict.REVISE || !check.modelIssues.isEmpty();
    }

    private static String links(Context context, RuleCheck check) {
        return check.unknownLinks.isEmpty() ? null
                : context.getString(R.string.agent_check_links, TextUtils.join("\n", check.unknownLinks));
    }
}
