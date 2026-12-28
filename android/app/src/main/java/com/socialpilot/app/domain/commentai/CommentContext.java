package com.socialpilot.app.domain.commentai;

import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Objects;

/** Cursor-free, immutable selection. No observed capability is a write authorization. */
public final class CommentContext {
    public enum Parent { ROOT, REPLY, UNKNOWN }
    public final String platform, accountType, accountId, channelId;
    public final long connectionRevision;
    public final String localPostId, nativePostId, nativeCommentId, query, target, thread;
    public final Parent parent;
    public final String parentId, source, sourceVersion, contentVersion, toneVersion;
    public final String postText, commentText, tone, language;

    public CommentContext(String platform, String accountType, String accountId, String channelId,
            long revision, String localPostId, String nativePostId, String nativeCommentId,
            String query, String target, String thread, Parent parent, String parentId,
            String source, String sourceVersion, String contentVersion, String toneVersion,
            String postText, String commentText, String tone, String language) {
        this.platform = required(platform); this.accountType = required(accountType);
        this.accountId = required(accountId); this.channelId = required(channelId);
        if (revision < 1) throw new IllegalArgumentException("revision");
        connectionRevision = revision; this.localPostId = required(localPostId);
        this.nativePostId = required(nativePostId); this.nativeCommentId = required(nativeCommentId);
        this.query = required(query); this.target = required(target); this.thread = thread;
        this.parent = Objects.requireNonNull(parent); this.parentId = parentId;
        if (parent == Parent.REPLY && (parentId == null || parentId.trim().isEmpty())
                || parent == Parent.ROOT && parentId != null) throw new IllegalArgumentException("parent");
        this.source = required(source); this.sourceVersion = required(sourceVersion);
        this.contentVersion = required(contentVersion); this.toneVersion = required(toneVersion);
        this.postText = required(postText); this.commentText = required(commentText);
        this.tone = required(tone); this.language = required(language);
        if (!language.equals("vi") && !language.equals("en")) throw new IllegalArgumentException("language");
    }

    /** JSON tuple preserves delimiters/nulls and includes content as well as version stamps. */
    public String key() {
        return new Gson().toJson(Arrays.asList(platform, accountType, accountId, channelId,
                connectionRevision, localPostId, nativePostId, nativeCommentId, query, target,
                thread, parent.name(), parentId, source, sourceVersion, contentVersion, toneVersion,
                postText, commentText, tone, language));
    }

    private static String required(String value) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException("missing context");
        return value;
    }
}
