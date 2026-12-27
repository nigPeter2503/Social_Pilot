package com.socialpilot.app.domain.commentai;

import com.google.gson.Gson;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;

/** Implements the existing reply-action/0.1 tuple once for manual and automatic consumers.
 * Unbound: caller must resolve owner-approved continuity/parent proof before constructing it.
 * This object grants no permission and is not a retained/keyed tombstone representation. */
public record ReplyActionIdentity(String namespace, Platform platform, AccountType accountType,
        String canonicalAccountId, String nativePostId, String canonicalThreadId,
        CommentContext.Parent parent, String parentNativeId, String nativeCommentId) {
    public ReplyActionIdentity {
        for(String s:List.of(Objects.requireNonNull(namespace),Objects.requireNonNull(canonicalAccountId),
                Objects.requireNonNull(nativePostId),Objects.requireNonNull(nativeCommentId)))
            if(s.trim().isEmpty())throw new IllegalArgumentException("Missing action identity");
        Objects.requireNonNull(platform);Objects.requireNonNull(accountType);Objects.requireNonNull(parent);
        if(parent==CommentContext.Parent.UNKNOWN || parent==CommentContext.Parent.ROOT && parentNativeId!=null
                || parent==CommentContext.Parent.REPLY && (parentNativeId==null || parentNativeId.trim().isEmpty())
                || canonicalThreadId!=null && canonicalThreadId.trim().isEmpty())throw new IllegalArgumentException("Unverified parent/thread");
        if(platform==Platform.FACEBOOK && accountType!=AccountType.PAGE
                || platform==Platform.INSTAGRAM && accountType!=AccountType.PROFESSIONAL
                || platform==Platform.LINKEDIN && (accountType!=AccountType.PERSON && accountType!=AccountType.ORGANIZATION
                    || canonicalThreadId==null))throw new IllegalArgumentException("Platform/account/thread mismatch");
    }
    public String canonicalJson() {
        return new Gson().toJson(Arrays.asList("reply-action/0.1",namespace,platform.name(),accountType.name(),
                canonicalAccountId,nativePostId,canonicalThreadId,parent==CommentContext.Parent.ROOT?"ROOT":"KNOWN",
                parentNativeId,nativeCommentId,"REPLY_COMMENT"));
    }
    /** Check prior canonical mapping BEFORE acquiring a new key for the same native target. */
    public boolean conflictsWith(ReplyActionIdentity previous) {
        return previous!=null && namespace.equals(previous.namespace) && platform==previous.platform
                && accountType==previous.accountType && canonicalAccountId.equals(previous.canonicalAccountId)
                && nativeCommentId.equals(previous.nativeCommentId) && !equals(previous);
    }
}
