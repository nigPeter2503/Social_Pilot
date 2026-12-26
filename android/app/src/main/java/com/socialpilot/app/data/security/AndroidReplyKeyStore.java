package com.socialpilot.app.data.security;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.Key;
import java.security.KeyStore;
import java.util.Objects;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;

/** Opt-in adapter. Alias and dedicated, backup-excluded continuity preferences require owner config.
 * Uses the platform HMAC implementation required by ReplyBinding; no key export or replacement. */
public final class AndroidReplyKeyStore implements ReplyKeyLifecycle.Store {
    private final String alias;
    private final SharedPreferences continuity;

    public AndroidReplyKeyStore(String ownerApprovedAlias, SharedPreferences continuity) {
        if (ownerApprovedAlias == null || !ownerApprovedAlias.matches("[A-Za-z0-9._-]{1,120}"))
            throw new IllegalArgumentException("Dedicated reply alias required");
        this.alias = ownerApprovedAlias;
        this.continuity = Objects.requireNonNull(continuity);
    }

    @Override public ReplyKeyLifecycle.Journal journal() {
        return ReplyKeyLifecycle.Journal.valueOf(continuity.getString(alias, "EMPTY"));
    }

    @Override public void journal(ReplyKeyLifecycle.Journal state) {
        if (!continuity.edit().putString(alias, state.name()).commit())
            throw new IllegalStateException("Reply continuity journal unavailable");
    }

    @Override public SecretKey existing() throws Exception {
        KeyStore store = open();
        Key key = store.getKey(alias, null);
        if (key == null && !store.containsAlias(alias)) return null;
        if (!(key instanceof SecretKey) || !"HmacSHA256".equalsIgnoreCase(key.getAlgorithm()))
            throw new IllegalStateException("Incompatible reply key");
        return (SecretKey) key;
    }

    @Override public SecretKey create() throws Exception {
        // Used only under ReplyKeyLifecycle's process-wide provision lock.
        if (open().containsAlias(alias)) throw new IllegalStateException("Reply key already exists");
        KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(alias,
                KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
                .setKeySize(256).setDigests(KeyProperties.DIGEST_SHA256).build());
        return generator.generateKey();
    }

    private static KeyStore open() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        return store;
    }
}
