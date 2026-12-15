package com.socialpilot.app.domain.report;

import com.google.gson.Gson;
import com.socialpilot.app.domain.contract.social.AccountType;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Arrays;

/** Canonical producer tuple of a leaf, retained alongside the digest. No display or clock inputs. */
public record WeeklyLeafIdentity(String namespace, Scope scope, String snapshotId, String collectionId,
                                 String subject, String localPostId, String nativePostId,
                                 String definitionId, String definitionVersion, String unit, WeeklySource.Kind kind) {
    public record Scope(String scopeKey, ChannelScope channel, AccountType accountType, String externalAccountId) {
        public Scope {
            required(scopeKey); required(externalAccountId);
            if (channel == null || accountType == null) throw new IllegalArgumentException("Missing typed scope");
        }
    }
    public WeeklyLeafIdentity {
        required(namespace); required(snapshotId); required(collectionId); required(subject);
        required(localPostId); required(nativePostId); required(definitionId); required(definitionVersion); required(unit);
        if (scope == null || kind == null || kind == WeeklySource.Kind.RATE)
            throw new IllegalArgumentException("Missing leaf metadata");
    }
    /** Fixed-position JSON array: field order in caller objects and delimiter characters are irrelevant. */
    public String canonicalJson() {
        return new Gson().toJson(Arrays.asList(namespace, scope.scopeKey, scope.channel.platform().name(),
                scope.accountType.name(), scope.externalAccountId, scope.channel.channelId(),
                scope.channel.connectionRevision(), snapshotId, collectionId, subject, localPostId,
                nativePostId, definitionId, definitionVersion, unit, kind.name()));
    }
    public String key() {
        try {
            return okio.ByteString.of(MessageDigest.getInstance("SHA-256")
                    .digest(canonicalJson().getBytes(StandardCharsets.UTF_8))).hex();
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static void required(String value) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException("Missing leaf metadata");
    }
}
