package com.socialpilot.app.data.repository;

import android.database.SQLException;
import android.util.Log;
import androidx.core.util.Supplier;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.ChannelDao;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.local.ChannelSecretCleanup;
import com.socialpilot.app.data.remote.instagram.InstagramGraphClient;
import com.socialpilot.app.data.remote.instagram.InstagramGraphClient.AuthorizationExpired;
import com.socialpilot.app.data.remote.instagram.InstagramGraphClient.PermissionDenied;
import com.socialpilot.app.domain.contract.oauth.OAuthContract.OAuthExchangeResponse;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import com.socialpilot.app.domain.contract.secret.SecretRead;
import com.socialpilot.app.domain.contract.secret.SecretRef;
import com.socialpilot.app.domain.contract.secret.SecretStore;
import com.socialpilot.app.domain.contract.secret.SecretStoreException;
import com.socialpilot.app.domain.contract.social.AccountType;
import com.socialpilot.app.domain.contract.social.CapabilityAvailability;
import com.socialpilot.app.domain.contract.social.ChannelCapability;
import com.socialpilot.app.domain.contract.social.ChannelInfo;
import com.socialpilot.app.domain.contract.social.ConnectionLifecycle;
import com.socialpilot.app.domain.contract.social.ConnectionLifecycle.Grant;
import com.socialpilot.app.domain.contract.social.ConnectionLifecycle.Scope;
import com.socialpilot.app.domain.contract.social.ConnectionStatus;
import com.socialpilot.app.domain.contract.social.Platform;
import com.socialpilot.app.domain.contract.social.SocialOperation;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** The connection registry. Call database and credential operations on a worker. */
public final class ChannelRepository {
    private static final String RETIRED_IDENTITY = "retired:";
    public enum PageCheck { IDLE, CHECKING, VERIFIED, RECONNECT, PERMISSION_REQUIRED, FAILED }
    public enum DisconnectResult { DISCONNECTED, CLEANUP_PENDING, STALE }

    public interface RetiredWork {
        void clean(Scope scope, String externalAccountId, long retiredAtMillis);
        /** Shared reply binding lock, when reply is installed. Never call back into this repository
         * while holding it. Null keeps the existing, unbound constructor behavior. */
        default Object authorityLock() { return null; }
    }

    public static final class ExpiredGrantException extends IllegalStateException {
        private ExpiredGrantException() { super("OAuth grant has expired"); }
    }

    private final AppDatabase database;
    private final ChannelDao channels;
    private final SecretStore secrets;
    private final InstagramGraphClient graph;
    private final RetiredWork retireWork;
    private final Object authorityLock;
    private final Gson gson = new Gson();
    private final ConcurrentHashMap<Platform, Snapshot> selected = new ConcurrentHashMap<>();

    public ChannelRepository(AppDatabase database, SecretStore secrets) {
        this(database, secrets, persistedGraph(database), (scope, account, retiredAt) -> {});
    }

    ChannelRepository(AppDatabase database, SecretStore secrets, InstagramGraphClient graph) {
        this(database, secrets, graph, (scope, account, retiredAt) -> {});
    }

    public ChannelRepository(AppDatabase database, SecretStore secrets, RetiredWork retireWork) {
        this(database, secrets, persistedGraph(database), retireWork);
    }

    private static InstagramGraphClient persistedGraph(AppDatabase database) {
        return new InstagramGraphClient(connection -> database.channels().isConnectedGrant(connection.provider,
                connection.externalAccountId, connection.sessionId, System.currentTimeMillis()));
    }

    /** Revalidates the durable grant immediately before admitting an ownership GET. */
    public boolean isCurrentGrant(OAuthExchangeResponse connection) {
        return channels.isConnectedGrant(connection.provider, connection.externalAccountId,
                connection.sessionId, System.currentTimeMillis());
    }

    public ChannelRepository(AppDatabase database, SecretStore secrets, InstagramGraphClient graph,
            RetiredWork retireWork) {
        this.database = database;
        channels = database.channels();
        this.secrets = secrets;
        this.graph = graph;
        this.retireWork = retireWork;
        Object sharedLock = retireWork.authorityLock();
        authorityLock = sharedLock == null ? new Object() : sharedLock;
    }

    public synchronized void restore() {
        for (Platform platform : new Platform[] {Platform.FACEBOOK, Platform.INSTAGRAM}) {
            refreshSelected(platform);
        }
        drainCleanup();
        for (ChannelEntity row : channels.disconnected()) {
            finishRetirement(row);
        }
    }

    /** Memory-only projection for the current app screen. */
    public Snapshot selected(Platform platform) {
        return selected.get(platform);
    }

    public synchronized List<Snapshot> list() {
        List<Snapshot> result = new ArrayList<>();
        for (ChannelEntity row : channels.list()) result.add(snapshot(row));
        return Collections.unmodifiableList(result);
    }

    public synchronized Snapshot find(String channelId) {
        ChannelEntity row = channels.find(channelId);
        return row == null ? null : snapshot(row);
    }

    public synchronized boolean isCurrent(Scope scope) {
        ChannelEntity row = current(scope);
        return usable(row) && readCredential(row) != null;
    }

    /** Recheck the complete grant and perform a local write in the same Room transaction.
     * A concurrent Channel rotation cannot slip between this check and the write. */
    public synchronized <T> T writeIfCurrentGrant(Snapshot expected, Supplier<T> write) {
        return database.runInTransaction(() -> {
            ChannelEntity row = current(expected.scope);
            if (!usable(row) || readCredential(row) == null) return null;
            Snapshot now = snapshot(row);
            if (!expected.sameGrant(now)
                    || !expected.verificationIdentity().equals(now.verificationIdentity())) return null;
            return write.get();
        });
    }

    /** Claims a result under the same lock as disconnect and reconnect. Runs only local state changes. */
    public synchronized <T> T claimIfConnectedRevision(String channelId, long revision, Supplier<T> claim) {
        return channels.isConnectedRevision(channelId, revision, System.currentTimeMillis()) ? claim.get() : null;
    }

    public PageCheck checkFacebookPage(Scope scope) {
        Snapshot page = selected(Platform.FACEBOOK);
        if (page == null || !scope.matches(page.scope)) return PageCheck.IDLE;
        if (!page.connected()) return PageCheck.RECONNECT;
        OAuthExchangeResponse connection = credential(scope);
        if (connection == null) {
            return scope.matches(selectedScope(Platform.FACEBOOK)) ? PageCheck.RECONNECT : PageCheck.IDLE;
        }
        try {
            graph.validatePageConnection(connection);
            return scope.matches(selectedScope(Platform.FACEBOOK)) ? PageCheck.VERIFIED : PageCheck.IDLE;
        } catch (AuthorizationExpired invalid) {
            return applyFacebookRevocation(scope);
        } catch (PermissionDenied denied) {
            return scope.matches(selectedScope(Platform.FACEBOOK)) ? PageCheck.PERMISSION_REQUIRED : PageCheck.IDLE;
        } catch (IOException unavailable) {
            return scope.matches(selectedScope(Platform.FACEBOOK)) ? PageCheck.FAILED : PageCheck.IDLE;
        }
    }

    private Scope selectedScope(Platform platform) {
        Snapshot snapshot = selected(platform);
        return snapshot == null ? null : snapshot.scope;
    }

    private synchronized PageCheck applyFacebookRevocation(Scope scope) {
        if (!scope.matches(selectedScope(Platform.FACEBOOK))) return PageCheck.IDLE;
        requireReconnect(scope);
        return PageCheck.RECONNECT;
    }

    public synchronized Snapshot save(OAuthExchangeResponse response) {
        return save(response, true);
    }

    /** Recover a persisted identity even if its old grant expired, without replacing a selection. */
    public synchronized Snapshot importLegacy(OAuthExchangeResponse response) {
        ChannelEntity identity = findIdentity(response);
        if (identity != null && ConnectionStatus.DISCONNECTED.name().equals(identity.status)) return snapshot(identity);
        Platform platform = Platform.valueOf(response.provider);
        Snapshot current = selected(platform);
        if (current != null) return current;
        refreshSelected(platform);
        current = selected(platform);
        return current == null ? save(response, false) : current;
    }

    /**
     * The cleanup row is durable before writing the secret. Promotion removes it and enqueues the
     * previous ref in the same transaction as the Channel update.
     */
    private Snapshot save(OAuthExchangeResponse response, boolean requireFreshGrant) {
        synchronized (authorityLock) {
            return saveAuthorityLocked(response, requireFreshGrant);
        }
    }

    private Snapshot saveAuthorityLocked(OAuthExchangeResponse response, boolean requireFreshGrant) {
        Grant grant = ConnectionLifecycle.fromExchange(response.sessionId, response.provider, response);
        Long expiry = grant.effectiveExpiryMillis();
        if (requireFreshGrant) requireUnexpired(expiry);
        ChannelEntity prior = findIdentity(response);
        if (prior != null && ConnectionStatus.DISCONNECTED.name().equals(prior.status)
                && !finishRetirement(prior)) {
            throw new IllegalStateException("Previous channel cleanup is pending");
        }
        SecretRef ref = new SecretRef(SecretNamespace.SOCIAL_TOKEN, UUID.randomUUID().toString());
        channels.queueCleanup(new ChannelSecretCleanup(ref.opaque()));
        Snapshot committed;
        try {
            String secretRevision = secrets.write(ref,
                    gson.toJson(new Credential(response.accessToken, response.refreshToken)));
            SecretRead saved = secrets.read(ref);
            if (saved.status != SecretRead.Status.SUCCESS || !secretRevision.equals(saved.revision)
                    || decodeCredential(saved) == null) {
                throw new IllegalStateException("Could not verify saved social credential");
            }
            committed = database.runInTransaction(() -> {
                ChannelEntity previous = findIdentity(response);
                ChannelEntity next = new ChannelEntity();
                next.channelId = previous == null ? UUID.randomUUID().toString() : previous.channelId;
                if (previous != null && previous.connectionRevision == Long.MAX_VALUE) {
                    throw new IllegalStateException("Connection revision exhausted");
                }
                next.connectionRevision = previous == null ? 1 : previous.connectionRevision + 1;
                next.platform = response.provider;
                next.accountType = response.accountType;
                next.externalAccountId = response.externalAccountId;
                next.displayName = grant.displayName;
                next.sessionId = response.sessionId;
                next.status = ConnectionStatus.CONNECTED.name();
                next.selected = true;
                next.credentialRef = ref.opaque();
                next.credentialRevision = secretRevision;
                next.tokenType = grant.tokenType;
                next.scopesJson = gson.toJson(grant.grantedScopes);
                next.linkedPageId = grant.linkedPageId;
                next.graphApiVersion = grant.graphApiVersion;
                next.tokenExpiresAtMillis = grant.tokenExpiresAtMillis;
                next.dataAccessExpiresAtMillis = grant.dataAccessExpiresAtMillis;
                next.effectiveExpiresAtMillis = expiry;
                channels.clearSelection(next.platform);
                channels.save(next);
                channels.finishCleanup(ref.opaque());
                if (previous != null && previous.credentialRef != null) {
                    channels.queueCleanup(new ChannelSecretCleanup(previous.credentialRef));
                }
                // Credential and database I/O may have crossed the expiry boundary.
                if (requireFreshGrant) requireUnexpired(expiry);
                return snapshot(next, SecretRead.Status.SUCCESS);
            });
        } catch (SecretStoreException exception) {
            drainCleanup();
            throw new IllegalStateException("Could not store social credential", exception);
        } catch (RuntimeException exception) {
            drainCleanup();
            throw exception;
        }
        selected.put(committed.info.platform, committed);
        drainCleanup();
        return committed;
    }

    /** Internal adapter entry point. The response contains credentials and stays on the worker. */
    public synchronized OAuthExchangeResponse credential(Scope scope) {
        ChannelEntity row = current(scope);
        if (!usable(row)) return null;
        Credential value = readCredential(row);
        if (value == null) {
            requireReconnect(scope);
            return null;
        }
        return new OAuthExchangeResponse(row.sessionId, row.platform, row.externalAccountId, row.accountType,
                row.displayName, value.accessToken, value.refreshToken, row.tokenType, utc(row.effectiveExpiresAtMillis),
                row.linkedPageId, Arrays.asList(gson.fromJson(row.scopesJson, String[].class)),
                row.graphApiVersion, utc(row.tokenExpiresAtMillis),
                utc(row.dataAccessExpiresAtMillis));
    }

    public synchronized boolean requireReconnect(Scope scope) {
        synchronized (authorityLock) {
            if (channels.requireReconnect(scope.channelId, scope.platform, scope.connectionRevision) == 0) return false;
            refreshSelected(Platform.valueOf(scope.platform));
            return true;
        }
    }

    private final java.util.Map<String, Long> retiredRevisions = new java.util.HashMap<>();

    public boolean wasRetired(String channelId, long revision) {
        synchronized (retiredRevisions) {
            Long retired = retiredRevisions.get(channelId);
            return retired != null && revision <= retired;
        }
    }

    public synchronized DisconnectResult disconnect(Scope scope) {
        ChannelEntity retired;
        // Invalidation itself must share the dispatch lock; locking only the later cleanup is too late.
        synchronized (authorityLock) {
            synchronized (retiredRevisions) {
                retired = commitDisconnect(scope);
                if (retired != null) retiredRevisions.put(scope.channelId, scope.connectionRevision);
            }
        }
        if (retired == null) return DisconnectResult.STALE;
        refreshSelected(Platform.valueOf(scope.platform));
        graph.cancelAccount(scope.platform, retired.externalAccountId);
        boolean workClean = finishRetirement(retired);
        boolean secretsClean = drainCleanup();
        return workClean && secretsClean ? DisconnectResult.DISCONNECTED : DisconnectResult.CLEANUP_PENDING;
    }

    private ChannelEntity commitDisconnect(Scope scope) {
        return database.runInTransaction(() -> {
            ChannelEntity row = current(scope);
            if (row == null || ConnectionStatus.DISCONNECTED.name().equals(row.status)) return null;
            if (row.credentialRef != null) channels.queueCleanup(new ChannelSecretCleanup(row.credentialRef));
            row.status = ConnectionStatus.DISCONNECTED.name();
            row.selected = false;
            row.credentialRef = null;
            row.credentialRevision = null;
            row.displayName = row.platform;
            row.sessionId = "";
            row.tokenType = "";
            row.scopesJson = "[]";
            row.capabilitiesJson = "[]";
            row.linkedPageId = null;
            row.graphApiVersion = null;
            row.tokenExpiresAtMillis = null;
            row.dataAccessExpiresAtMillis = null;
            row.effectiveExpiresAtMillis = System.currentTimeMillis(); // The grant ended at disconnect.
            channels.save(row);
            database.publishJobs().deleteUnsentJobs(scope.channelId, scope.connectionRevision);
            return row;
        });
    }

    private boolean finishRetirement(ChannelEntity retired) {
        if (retired.externalAccountId.startsWith(RETIRED_IDENTITY)) return true;
        try {
            Scope scope = new Scope(retired.platform, retired.channelId, retired.connectionRevision);
            retireWork.clean(scope, retired.externalAccountId, retired.effectiveExpiresAtMillis);
            retired.externalAccountId = retiredIdentity(retired.externalAccountId);
            channels.save(retired);
            return true;
        } catch (RuntimeException retryOnRestore) {
            Log.w("ChannelRepository", "Channel cleanup deferred");
            return false;
        }
    }

    private ChannelEntity findIdentity(OAuthExchangeResponse response) {
        ChannelEntity connected = channels.findIdentity(response.provider, response.accountType, response.externalAccountId);
        return connected != null ? connected : channels.findIdentity(response.provider, response.accountType,
                retiredIdentity(response.externalAccountId));
    }

    private static String retiredIdentity(String externalAccountId) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256")
                    .digest(externalAccountId.getBytes(StandardCharsets.UTF_8));
            return RETIRED_IDENTITY + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP);
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 unavailable", failure);
        }
    }

    /** Apply a result only to the same connected revision, preserving other operation results. */
    public synchronized boolean recordCapability(Scope scope, ChannelCapability capability) {
        return recordCapability(scope, null, capability);
    }

    /** A concurrent permission check on this same revision can supersede an in-flight GET. */
    public synchronized boolean recordCapability(Scope scope, ChannelCapability expected, ChannelCapability capability) {
        return recordCapability(scope, null, expected, capability);
    }

    /** Explicit verification must compare the complete grant inside the capability write transaction. */
    public synchronized boolean recordVerifiedCapability(Snapshot grant, ChannelCapability expected,
            ChannelCapability capability) {
        return recordCapability(grant.scope, grant, expected, capability);
    }

    /** Capability and retry/attempt metadata share one full-grant CAS and Room transaction. */
    public synchronized boolean recordInitialFollowerProbe(Snapshot grant, ChannelCapability expected,
            InitialFollowerProbeState expectedProbe, ChannelCapability capability, InitialFollowerProbeState nextProbe) {
        if (capability.operation != SocialOperation.READ_FOLLOWER_COUNT) throw new IllegalArgumentException("Follower only");
        synchronized (authorityLock) {
            return recordCapabilityAuthorityLocked(grant.scope, grant, expected, capability, true, expectedProbe, nextProbe);
        }
    }

    private boolean recordCapability(Scope scope, Snapshot grant, ChannelCapability expected, ChannelCapability capability) {
        synchronized (authorityLock) {
            return recordCapabilityAuthorityLocked(scope, grant, expected, capability);
        }
    }

    private boolean recordCapabilityAuthorityLocked(Scope scope, Snapshot grant, ChannelCapability expected, ChannelCapability capability) {
        return recordCapabilityAuthorityLocked(scope, grant, expected, capability, false, null, null);
    }

    private boolean recordCapabilityAuthorityLocked(Scope scope, Snapshot grant, ChannelCapability expected,
            ChannelCapability capability, boolean updateProbe, InitialFollowerProbeState expectedProbe,
            InitialFollowerProbeState nextProbe) {
        boolean changed = database.runInTransaction(() -> {
            ChannelEntity row = current(scope);
            if (!usable(row) || readCredential(row) == null) return false;
            if (grant != null && !grant.sameGrant(snapshot(row))) return false;
            EnumMap<SocialOperation, ChannelCapability> updated = capabilities(row);
            ChannelCapability prior = updated.get(capability.operation);
            if (grant != null && expected == null && prior != null) return false;
            if (expected != null && (prior == null || expected.operation != prior.operation
                    || expected.availability != prior.availability
                    || !java.util.Objects.equals(expected.reasonCode, prior.reasonCode)
                    || !java.util.Objects.equals(expected.verifiedAt, prior.verifiedAt))) return false;
            updated.put(capability.operation, capability);
            ChannelCapabilityState state = new ChannelCapabilityState(row.capabilitiesJson);
            if (updateProbe && !java.util.Objects.equals(expectedProbe, state.initialFollowerProbe)) return false;
            if (updateProbe) state.initialFollowerProbe = nextProbe;
            else if (capability.operation == SocialOperation.READ_FOLLOWER_COUNT
                    && capability.availability == CapabilityAvailability.AVAILABLE) state.initialFollowerProbe = null;
            state.capabilities.clear();
            state.capabilities.addAll(updated.values());
            // Decision event identity prevents equal-value/ABA permission writes reviving old probes.
            if (capability.operation == SocialOperation.READ_POST_METRICS) state.postDecisionRef = UUID.randomUUID().toString();
            return channels.saveCapabilities(scope.channelId, scope.platform, scope.connectionRevision,
                    state.encode()) != 0;
        });
        if (changed) refreshSelected(Platform.valueOf(scope.platform));
        return changed;
    }

    public interface AttemptUpdate {
        boolean apply();
    }

    /** Local journal only. No token, Snapshot, Keystore material, sample or collection attempt. */
    public synchronized String postMetricEvidence(String channelId) {
        ChannelEntity row = channels.find(channelId);
        return row == null ? "[]" : new ChannelCapabilityState(row.capabilitiesJson).postEvidence;
    }

    /** CAS and ownership validation share the Channel/PublishedPost database transaction.
     * The caller supplies only an already normalized verification result; never performs HTTP here. */
    public synchronized boolean recordPostMetricEvidence(Snapshot expected, String priorJournal,
            String nextJournal, Supplier<Boolean> ownershipStillCurrent) {
        return database.runInTransaction(() -> {
            ChannelEntity row = current(expected.scope);
            if (!usable(row) || readCredential(row) == null) return false;
            Snapshot now = snapshot(row);
            if (!expected.sameGrant(now) || !expected.verificationIdentity().equals(now.verificationIdentity())
                    || !samePostDecision(expected, now)) return false;
            ChannelCapabilityState state = new ChannelCapabilityState(row.capabilitiesJson);
            if (!state.postEvidence.equals(priorJournal) || !ownershipStillCurrent.get()) return false;
            state.postEvidence = nextJournal;
            return channels.saveCapabilities(row.channelId, row.platform, row.connectionRevision, state.encode()) != 0;
        });
    }

    private static boolean samePostDecision(Snapshot left, Snapshot right) {
        ChannelCapability a = storedPostDecision(left), b = storedPostDecision(right);
        return a == null || b == null ? a == b : a.availability == b.availability
                && java.util.Objects.equals(a.reasonCode, b.reasonCode)
                && java.util.Objects.equals(a.verifiedAt, b.verifiedAt);
    }

    public static ChannelCapability storedPostDecision(Snapshot value) {
        if (value != null) for (ChannelCapability capability : value.capabilities)
            if (capability.operation == SocialOperation.READ_POST_METRICS) return capability;
        return null;
    }

    /** Serializes an attempt write with disconnect and promotion for the same durable identity. */
    public synchronized boolean updatePublishAttempt(Scope scope, String accountId,
                                                     AttemptUpdate update) {
        if (scope == null || accountId == null) return false;
        ChannelEntity row = channels.find(scope.channelId);
        return row != null && scope.platform.equals(row.platform)
                && accountId.equals(row.externalAccountId)
                && row.connectionRevision >= scope.connectionRevision
                && !ConnectionStatus.DISCONNECTED.name().equals(row.status)
                && update.apply();
    }

    private ChannelEntity current(Scope scope) {
        ChannelEntity row = channels.find(scope.channelId);
        return row != null && scope.platform.equals(row.platform)
                && scope.connectionRevision == row.connectionRevision ? row : null;
    }

    private void refreshSelected(Platform platform) {
        ChannelEntity row = channels.selected(platform.name());
        if (row == null) selected.remove(platform);
        else selected.put(platform, snapshot(row));
    }

    private Snapshot snapshot(ChannelEntity row) {
        SecretRead secret = readSecret(row);
        SecretRead.Status credentialStatus = secret.status;
        if (credentialStatus == SecretRead.Status.SUCCESS && decodeCredential(secret) == null) {
            credentialStatus = SecretRead.Status.UNREADABLE;
        }
        return snapshot(row, credentialStatus);
    }

    private Snapshot snapshot(ChannelEntity row, SecretRead.Status credentialStatus) {
        ConnectionStatus status = ConnectionStatus.valueOf(row.status);
        if (status == ConnectionStatus.CONNECTED
                && (!usable(row) || credentialStatus != SecretRead.Status.SUCCESS)) {
            status = ConnectionStatus.REAUTH_REQUIRED;
        }
        ChannelInfo info = new ChannelInfo(row.channelId, Platform.valueOf(row.platform), row.externalAccountId,
                AccountType.valueOf(row.accountType), row.displayName, status,
                row.connectionRevision, row.credentialRef);
        return new Snapshot(info, row, credentialStatus,
                Arrays.asList(gson.fromJson(row.scopesJson, String[].class)), new ArrayList<>(capabilities(row).values()));
    }

    private static void requireUnexpired(Long expiry) {
        if (expiry != null && System.currentTimeMillis() >= expiry) throw new ExpiredGrantException();
    }

    private static boolean usable(ChannelEntity row) {
        return row != null && ConnectionStatus.CONNECTED.name().equals(row.status)
                && (row.effectiveExpiresAtMillis == null || System.currentTimeMillis() < row.effectiveExpiresAtMillis);
    }

    private Credential readCredential(ChannelEntity row) {
        return decodeCredential(readSecret(row));
    }

    private SecretRead readSecret(ChannelEntity row) {
        if (row.credentialRef == null) return SecretRead.missing();
        SecretRead secret = secrets.read(SecretRef.parse(row.credentialRef));
        return secret.status == SecretRead.Status.SUCCESS && !secret.revision.equals(row.credentialRevision)
                ? SecretRead.unreadable() : secret;
    }

    private Credential decodeCredential(SecretRead secret) {
        if (secret.status != SecretRead.Status.SUCCESS) return null;
        try {
            Credential value = gson.fromJson(secret.value, Credential.class);
            return value == null || value.accessToken == null || value.accessToken.trim().isEmpty() ? null : value;
        } catch (JsonParseException damaged) {
            return null;
        }
    }

    private EnumMap<SocialOperation, ChannelCapability> capabilities(ChannelEntity row) {
        EnumMap<SocialOperation, ChannelCapability> result = new EnumMap<>(SocialOperation.class);
        for (ChannelCapability capability : new ChannelCapabilityState(row.capabilitiesJson).capabilities) {
            result.put(capability.operation, capability);
        }
        return result;
    }

    private boolean drainCleanup() {
        List<String> pending;
        try {
            pending = channels.pendingCleanup();
        } catch (SQLException unavailable) {
            Log.w("ChannelRepository", "Credential cleanup journal unavailable");
            return false;
        }
        boolean completed = true;
        for (String ref : pending) {
            try {
                if (channels.references(ref)) continue;
                secrets.delete(SecretRef.parse(ref));
                channels.finishCleanup(ref);
            } catch (SecretStoreException | SQLException retryOnRestore) {
                Log.w("ChannelRepository", "Credential cleanup deferred");
                completed = false;
            }
        }
        return completed;
    }

    private static String utc(Long epochMillis) {
        if (epochMillis == null) return null;
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(epochMillis));
    }

    private static final class Credential {
        final String accessToken;
        final String refreshToken;

        Credential(String accessToken, String refreshToken) {
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
        }
    }

    public static final class Snapshot {
        public final ChannelInfo info;
        public final Scope scope;
        public final String sessionId;
        public final String linkedPageId;
        public final String graphApiVersion;
        public final String expiresAt;
        public final List<String> grantedScopes;
        public final List<ChannelCapability> capabilities;
        public final InitialFollowerProbeState initialFollowerProbe;
        public final SecretRead.Status credentialStatus;
        public final String credentialRevision;
        private final Long expiryMillis;
        private final Long tokenExpiryMillis;
        private final Long dataExpiryMillis;
        private final String postDecisionRef;

        private Snapshot(ChannelInfo info, ChannelEntity row, SecretRead.Status credentialStatus, List<String> scopes,
                List<ChannelCapability> capabilities) {
            this.info = info;
            this.credentialStatus = credentialStatus;
            credentialRevision = row.credentialRevision;
            scope = new Scope(row.platform, row.channelId, row.connectionRevision);
            sessionId = row.sessionId;
            linkedPageId = row.linkedPageId;
            graphApiVersion = row.graphApiVersion;
            expiresAt = utc(row.effectiveExpiresAtMillis);
            expiryMillis = row.effectiveExpiresAtMillis;
            tokenExpiryMillis = row.tokenExpiresAtMillis;
            dataExpiryMillis = row.dataAccessExpiresAtMillis;
            postDecisionRef = new ChannelCapabilityState(row.capabilitiesJson).postDecisionRef;
            initialFollowerProbe = new ChannelCapabilityState(row.capabilitiesJson).initialFollowerProbe;
            grantedScopes = Collections.unmodifiableList(scopes);
            this.capabilities = Collections.unmodifiableList(capabilities);
        }

        public boolean connected() {
            return info.connectionStatus == ConnectionStatus.CONNECTED
                    && (expiryMillis == null || System.currentTimeMillis() < expiryMillis);
        }

        public boolean sameGrant(Snapshot other) {
            return other != null && info.platform == other.info.platform && info.accountType == other.info.accountType
                    && info.channelId.equals(other.info.channelId) && info.externalAccountId.equals(other.info.externalAccountId)
                    && info.connectionRevision == other.info.connectionRevision && info.connectionStatus == other.info.connectionStatus
                    && java.util.Objects.equals(info.tokenReference, other.info.tokenReference)
                    && java.util.Objects.equals(credentialRevision, other.credentialRevision)
                    && credentialStatus == other.credentialStatus && java.util.Objects.equals(sessionId, other.sessionId)
                    && java.util.Objects.equals(linkedPageId, other.linkedPageId)
                    && java.util.Objects.equals(graphApiVersion, other.graphApiVersion)
                    && java.util.Objects.equals(expiryMillis, other.expiryMillis) && grantedScopes.equals(other.grantedScopes);
        }

        /** Stable, non-secret identity of the ORIGINAL grant. Never serialize this Snapshot.
         * Length-safe JSON encoding includes all expiry components and opaque credential revision/ref. */
        public String verificationIdentity() {
            String identity = new Gson().toJson(Arrays.asList("sp045-grant-v1", info.platform, info.accountType,
                    info.channelId, info.externalAccountId, info.connectionRevision, info.connectionStatus,
                    info.tokenReference, credentialRevision, credentialStatus, sessionId, linkedPageId,
                    graphApiVersion, expiryMillis, tokenExpiryMillis, dataExpiryMillis, grantedScopes, postDecisionRef));
            try {
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
                StringBuilder hex = new StringBuilder();
                for (byte value : digest) hex.append(String.format(Locale.ROOT, "%02x", value & 255));
                return hex.toString();
            } catch (NoSuchAlgorithmException failure) { throw new IllegalStateException("SHA-256 unavailable", failure); }
        }

        public ChannelCapability capability(SocialOperation operation) {
            for (ChannelCapability capability : capabilities) {
                if (capability.operation == operation) return capability;
            }
            return new ChannelCapability(operation, CapabilityAvailability.UNVERIFIED, "NOT_CHECKED", null);
        }
    }
}
