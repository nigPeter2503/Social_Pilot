package com.socialpilot.app.core;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import androidx.core.util.Supplier;
import androidx.room.Room;
import androidx.work.WorkManager;
import com.socialpilot.app.BuildConfig;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.ai.AiKeyRepository;
import com.socialpilot.app.data.ai.ByokKeyVerifier;
import com.socialpilot.app.data.ai.ModelRegistryParser;
import com.socialpilot.app.data.ai.ModelSelectionStore;
import com.socialpilot.app.data.ai.image.BitmapTemplateRenderer;
import com.socialpilot.app.data.ai.image.ImageProvider;
import com.socialpilot.app.data.ai.image.ImageService;
import com.socialpilot.app.data.ai.image.ImageCleanup;
import com.socialpilot.app.data.ai.image.ImageStore;
import com.socialpilot.app.data.ai.image.OpenAiImageProvider;
import com.socialpilot.app.data.ai.ledger.BudgetLedger;
import com.socialpilot.app.data.ai.ledger.LedgerDatabase;
import com.socialpilot.app.data.ai.pipeline.ChannelPipeline;
import com.socialpilot.app.data.ai.pipeline.CheckpointStore;
import com.socialpilot.app.data.ai.pipeline.RoomAgentStore;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.TrustedUtcRuntime;
import com.socialpilot.app.data.local.TrustedUtcStore;
import com.socialpilot.app.data.local.snapshot.RoomSnapshotDao;
import com.socialpilot.app.data.local.snapshot.RoomPostOwnership;
import com.socialpilot.app.data.remote.social.BackendReplyClock;
import com.socialpilot.app.data.remote.social.BackendUtcTransport;
import com.socialpilot.app.data.remote.social.FollowerResult;
import com.socialpilot.app.data.repository.metrics.ChannelMetricProvider;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.publishedpost.PublishedPostRepository;
import com.socialpilot.app.data.remote.social.ChannelCommentAccess;
import com.socialpilot.app.data.repository.comment.CommentRepository;
import com.socialpilot.app.data.security.KeystoreRecordCipher;
import okhttp3.OkHttpClient;
import com.socialpilot.app.data.prototype.PrototypeDatabase;
import com.socialpilot.app.data.prototype.SampleRepository;
import com.socialpilot.app.data.repository.BriefRepository;
import com.socialpilot.app.data.repository.ChannelDirectoryRepository;
import com.socialpilot.app.data.repository.DraftRepository;
import com.socialpilot.app.data.repository.ChannelRepository;
import com.socialpilot.app.data.remote.instagram.InstagramGraphClient;
import com.socialpilot.app.data.remote.instagram.MetaPublishAdapter;
import com.socialpilot.app.data.repository.InstagramPublishRepository;
import com.socialpilot.app.data.repository.metrics.MetricCollectionCoordinator;
import com.socialpilot.app.data.repository.analytics.AnalyticsProductionFactory;
import com.socialpilot.app.data.repository.commentai.ReplyRuntimeFactory;
import com.socialpilot.app.data.security.AndroidReplyKeyStore;
import com.socialpilot.app.data.security.EncryptedOAuthStore;
import com.socialpilot.app.data.security.EncryptedSecretStore;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AttemptLedger;
import com.socialpilot.app.domain.contract.ai.ModelRegistry;
import com.socialpilot.app.domain.contract.secret.SecretNamespace;
import com.socialpilot.app.domain.contract.secret.SecretStore;
import com.socialpilot.app.prototype.DemoStreamCoordinator;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AppContainer {
    private final Context contextForComments;
    public volatile com.socialpilot.app.data.repository.goal.GoalFormAccess goalForms =
            com.socialpilot.app.data.repository.goal.GoalFormAccess.unavailable();
    public com.socialpilot.app.data.repository.commentai.ReplyDraftAccess replyDrafts = com.socialpilot.app.data.repository.commentai.ReplyDraftAccess.unavailable();
    public com.socialpilot.app.data.repository.commentai.ReplySendAccess replySender = com.socialpilot.app.data.repository.commentai.ReplySendAccess.unavailable();
    public com.socialpilot.app.data.repository.commentai.SelectedCommentContext.Authority replyContextAuthority = facts -> null;

    public final ExecutorService io = Executors.newFixedThreadPool(4);
    public final AppDatabase database;
    public final DraftRepository drafts;
    public final BriefRepository briefs;
    public final MetricCollectionWork metrics;
    public final MetricCollectionEntryPoints metricCollection;
    public final MetricScheduleLifecycle metricSchedules;
    public final AnalyticsProductionFactory.Binding analytics;
    /** Shared production v7 store; provider requests still require current scoped capabilities. */
    public final RoomSnapshotDao snapshots;
    public final ChannelMetricProvider metricAccess;
    public final PrototypeDatabase prototypeDatabase;
    public final SampleRepository sampleResults;
    public final DemoStreamCoordinator sampleStreams;
    public final FacebookOAuthCoordinator facebookOAuth;
    public final ChannelDirectoryRepository channelDirectory;
    public final EncryptedOAuthStore oauthStore;
    public final InstagramPublishRepository instagram;
    public final MetaPublishAdapter metaPublish;
    /** Social-token namespace for SP-022; separate file and Keystore key from AI keys. */
    public final SecretStore socialSecrets;
    public final ChannelRepository channels;
    public final ChannelCommentAccess commentAccess;
    private final CommentRoomStore commentStore;
    private final NetworkStatus commentNetwork;
    public final PublishedPostRepository publishedPosts;
    private CommentRepository comments;
    private TrustedUtcRuntime trustedUtc;
    public final AiKeyRepository aiKeys;
    public final ModelRegistry modelRegistry;
    public final ModelSelectionStore modelSelections;
    /** One shared budget and usage ledger for every provider, task and channel ({@code ai_ledger.db}). */
    public final AttemptLedger ledger;
    public final AiGateway ai;
    public volatile com.socialpilot.app.data.report.WeeklyReportAccess weeklyReports = com.socialpilot.app.data.report.WeeklyReportAccess.unavailable();
    /** Per-channel content pipeline using the shared text and image services. */
    public final ChannelPipeline pipeline;
    /** Durable agent checkpoints and history in the shared Room database (SP-033/034). */
    public final RoomAgentStore agentHistory;
    /** Private image files ({@code files/ai_images}, excluded from backup). */
    public final ImageStore imageStore;
    /** Channel images and template fallback (SP-032); same selection, BYOK and ledger as text. */
    public final ImageService images;

    public AppContainer(Context context) { this(context, null); }

    public AppContainer(Context context, MetricCollectionCoordinator collector) {
        this(context, collector, null);
    }

    public AppContainer(Context context, MetricCollectionCoordinator collector,
            AnalyticsProductionFactory.Provider analyticsProvider) {
        this(context, collector, analyticsProvider, null);
    }

    AppContainer(Context context, MetricCollectionCoordinator collector,
            AnalyticsProductionFactory.Provider analyticsProvider, InstagramGraphClient testGraph) {
        Context app = context.getApplicationContext();
        contextForComments = app;
        database = AppDatabase.open(app);
        drafts = new DraftRepository(database.drafts(), io);
        briefs = new BriefRepository(database.briefs(), io);
        prototypeDatabase = Room.databaseBuilder(app, PrototypeDatabase.class, "socialpilot-prototype.db")
                .addMigrations(PrototypeDatabase.MIGRATION_1_2,
                        PrototypeDatabase.MIGRATION_2_3,
                        PrototypeDatabase.MIGRATION_3_4).build();
        sampleResults = new SampleRepository(prototypeDatabase.results(), Executors.newSingleThreadExecutor());
        Handler main = new Handler(Looper.getMainLooper());
        sampleStreams = new DemoStreamCoordinator((action, delay) ->
                main.postDelayed(action, delay));
        sampleResults.markInterruptedOnOpen();
        sampleResults.reconcileWorkOnOpen(WorkManager.getInstance(app));
        socialSecrets = new EncryptedSecretStore(app, SecretNamespace.SOCIAL_TOKEN);
        commentNetwork = NetworkStatus.of(app);
        commentStore = new CommentRoomStore(database);
        publishedPosts = PublishedPostRepository.forProduction(commentStore.posts);
        snapshots = new RoomSnapshotDao(database, FollowerResult.Source.API_THAT,
                new RoomPostOwnership(database, FollowerResult.Source.API_THAT));
        aiKeys = new AiKeyRepository(new EncryptedSecretStore(app, SecretNamespace.AI_PROVIDER),
                app.getSharedPreferences("ai_key_status_v1", Context.MODE_PRIVATE),
                new ByokKeyVerifier(), NetworkStatus.of(app), System::currentTimeMillis);
        modelRegistry = loadRegistry(app);
        modelSelections = new ModelSelectionStore(
                app.getSharedPreferences("ai_model_selection_v1", Context.MODE_PRIVATE), modelRegistry);
        BudgetLedger budgetLedger = new BudgetLedger(
                LedgerDatabase.open(app, LedgerDatabase.FILE_NAME).store(), System::currentTimeMillis,
                (id, revision) -> database.channels().isConnectedRevision(id, revision, System.currentTimeMillis()));
        // Only rows of earlier processes are touched, so this may run while new calls reserve.
        io.execute(budgetLedger::recoverInterrupted);
        ledger = budgetLedger;
        agentHistory = RoomAgentStore.bind(database, budgetLedger);
        ai = new AiGateway(modelSelections, AiGateway.adapters(aiKeys, modelRegistry),
                provider -> aiKeys.status(provider).usable(), ledger, io, System::currentTimeMillis,
                (id, revision) -> database.channels().isConnectedRevision(id, revision, System.currentTimeMillis()));
        imageStore = new ImageStore(new File(app.getFilesDir(), "ai_images"));
        Map<AiRequest.Provider, ImageProvider> imageProviders = new EnumMap<>(AiRequest.Provider.class);
        imageProviders.put(AiRequest.Provider.OPENAI,
                new OpenAiImageProvider(aiKeys.credentialSource(AiRequest.Provider.OPENAI)));
        images = new ImageService(modelSelections, imageProviders, provider -> aiKeys.status(provider).usable(),
                ledger, imageStore, new BitmapTemplateRenderer(),
                new ImageService.RevisionCheck() {
                    @Override public boolean current(String id, long revision) {
                        return database.channels().isConnectedRevision(id, revision, System.currentTimeMillis());
                    }

                    @Override public ImageService.Result claimIfCurrent(String id, long revision,
                            Supplier<ImageService.Result> claim) {
                        return AppContainer.this.channels.claimIfConnectedRevision(id, revision, claim);
                    }
                }, io, System::currentTimeMillis);
        InstagramGraphClient graph = testGraph != null ? testGraph : new InstagramGraphClient(connection -> database.channels().isConnectedGrant(
                connection.provider, connection.externalAccountId, connection.sessionId, System.currentTimeMillis()));
        channels = new ChannelRepository(database, socialSecrets, graph, (scope, externalId, retiredAt) -> {
            ai.cancelChannel(scope.channelId, scope.connectionRevision);
            images.cancelChannel(scope.channelId, scope.connectionRevision);
            budgetLedger.forgetChannel(scope.channelId, scope.connectionRevision);
            // retiredAt is device time and a disconnect never waits for the clock, so the marker stays pending.
            if (agentHistory != null) agentHistory.forgetChannel(scope.channelId, scope.connectionRevision);
            if ("INSTAGRAM".equals(scope.platform)) {
                InstagramPublishRepository.retireAttempt(app, scope, externalId, retiredAt);
            }
            retireMetrics(scope);
            CommentRepository repository = comments();
            if (repository != null) {
                try {
                    CommentSyncWorker.afterInvalidation(app, repository, scope.channelId, scope.connectionRevision);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Comment cancellation interrupted", interrupted);
                } catch (java.util.concurrent.ExecutionException failed) {
                    throw new IllegalStateException("Comment cancellation failed", failed);
                }
            }
        });
        commentAccess = new ChannelCommentAccess(channels, new OkHttpClient());
        metricAccess = new ChannelMetricProvider(channels, publishedPosts, new OkHttpClient(),
                commentNetwork::isOnline, System::currentTimeMillis);
        MetricCollectionCoordinator metricCollector = collector;
        if (metricCollector == null && snapshots != null) {
            metricCollector = new MetricCollectionCoordinator(snapshots, FollowerResult.Source.API_THAT,
                    metricAccess, System::currentTimeMillis, NetworkStatus.of(app)::isOnline, metricAccess::afterCommit);
        }
        metrics = new MetricCollectionWork(app, metricCollector, System::currentTimeMillis);
        metricCollection = new MetricCollectionEntryPoints(channels,metricAccess,metrics);
        metricSchedules = new MetricScheduleLifecycle(database,channels,metricCollection,metrics,io);
        AnalyticsProductionFactory.Provider provider = analyticsProvider == null
                ? new com.socialpilot.app.data.repository.analytics.DefaultAnalyticsProvider() : analyticsProvider;
        analytics = AnalyticsProductionFactory.bind(database, channels,
                provider.onRuntime(database, channels, snapshots, metricCollector),
                java.util.concurrent.TimeUnit.HOURS.toMillis(48), io, io);
        if (analytics.source() != null) {
            io.execute(() -> database.getInvalidationTracker().addObserver(new androidx.room.InvalidationTracker.Observer("published_posts") {
                @Override public void onInvalidated(java.util.Set<String> tables) {
                    io.execute(() -> {
                        try { analytics.source().materializePostMetadata(); }
                        catch (com.socialpilot.app.domain.analytics.AnalyticsSource.SourceFailure pending) {
                            android.util.Log.w("SP046", "Metadata materialization pending");
                        }
                    });
                }
            }));
        }
        pipeline = new ChannelPipeline(ai, io, System::currentTimeMillis,
                CheckpointStore.NONE, images, channels::wasRetired);
        oauthStore = new EncryptedOAuthStore(app, channels);
        channelDirectory = new ChannelDirectoryRepository(app, channels, oauthStore, io);
        instagram = new InstagramPublishRepository(app, oauthStore, graph, database.editor(),
                (session, media, link) -> {
                    var scope = session.scope();
                    if (scope == null) return;
                    var channel = channels.find(scope.channelId);
                    if (channel == null || !scope.matches(channel.scope) || !channel.connected()) return;
                    var credential = channels.credential(scope);
                    if (credential == null) return;
                    try {
                        graph.verifyPostOwner(credential, channel.graphApiVersion == null ? "v27.0" : channel.graphApiVersion, media);
                        var postScope = com.socialpilot.app.data.local.publishedpost.PublishedPostScope.from(channel.info);
                        var owner = new com.socialpilot.app.data.local.publishedpost.PublishedPostInput.Ownership(postScope, media, "ig-media-owner");
                        var canonical = okhttp3.HttpUrl.parse(link);
                        String safeLink = canonical != null && canonical.query() == null && canonical.fragment() == null ? link : null;
                        var saved = publishedPosts.upsert(new com.socialpilot.app.data.local.publishedpost.PublishedPostInput(
                                postScope, media, owner, null, safeLink, null, null, System.currentTimeMillis(),
                                com.socialpilot.app.data.local.publishedpost.PublishedPostInput.Source.API_THAT, "ig-media-owner"));
                        if (saved.status == com.socialpilot.app.data.local.publishedpost.PublishedPostRepository.Status.COMMITTED)
                            afterPublishedPost(postScope, media);
                    } catch (IOException deferred) {
                        // Saved publish identity remains PUBLISHED; reconciliation can retry ownership/import.
                    }
                });
        metaPublish = new MetaPublishAdapter(graph);
        io.execute(instagram::purgeExpiredEvidence);
        io.execute(() -> {
            try {
                ImageCleanup.run(database, imageStore);
            } catch (RuntimeException unreadable) {
                // Nothing is deleted without a complete list of used images. The next start tries again.
                android.util.Log.w("SP032", "Image cleanup postponed");
            }
        });
        io.execute(() -> {
            try {
                if (agentHistory != null && agentHistory.hasTimedRetirement()) trustedUtc().prune(agentHistory::pruneRetired);
            } catch (RuntimeException unavailable) {
                android.util.Log.w("SP033", "Agent marker cleanup postponed");
            }
        });
        facebookOAuth = new FacebookOAuthCoordinator(oauthStore, Executors.newSingleThreadExecutor(),
                BuildConfig.OAUTH_API_BASE_URL);
        metricSchedules.start();
    }

    private void retireMetrics(com.socialpilot.app.domain.contract.social.ConnectionLifecycle.Scope scope) {
        try {
            metrics.cancel(scope.channelId, scope.connectionRevision).getResult().get(20, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("metric cancellation interrupted", interrupted);
        } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException failed) {
            throw new IllegalStateException("metric cancellation pending", failed);
        }
        metrics.forgetDaily(scope.channelId, scope.connectionRevision);
        com.socialpilot.app.data.local.analytics.RoomAnalyticsSource.retireShared(database,
                new com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope(
                        com.socialpilot.app.domain.contract.social.Platform.valueOf(scope.platform),
                        scope.channelId, scope.connectionRevision),
                () -> {
                    com.socialpilot.app.data.local.report.SqlReportStore.deleteRetiredByRawChannel(
                            database.getOpenHelper().getWritableDatabase(),scope.channelId,scope.connectionRevision);
                    com.socialpilot.app.data.local.goal.SqlGoalStore.deleteRetiredByRawChannel(
                            database.getOpenHelper().getWritableDatabase(),scope.channelId,scope.connectionRevision);
                    snapshots.deleteRetired(scope.platform, scope.channelId, scope.connectionRevision);
                });
    }

    /** IO after the collection transaction; materialization never issues another provider read. */
    void afterMetricCollection(com.socialpilot.app.data.repository.metrics.MetricJob job) {
        if (analytics.source() == null) return;
        try {
            analytics.source().materializeAffected(
                    new com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope(
                            job.scope().platform(), job.scope().channelId(), job.scope().connectionRevision()), job);
        } catch (com.socialpilot.app.domain.analytics.AnalyticsSource.SourceFailure failure) {
            // The durable collection is already committed. Its replay can retry materialization.
            throw new IllegalStateException("Projection materialization pending", failure);
        }
    }

    /** IO only. The Worker and inbox share the production Channel/post/comment transaction. */
    public boolean markCommentHandled(com.socialpilot.app.data.repository.comment.CommentInbox.Row row,boolean handled) {
        return commentStore.markHandled(row,handled);
    }

    public void afterPublishedPost(com.socialpilot.app.data.local.publishedpost.PublishedPostScope scope, String nativeId) {
        try {
            var found = publishedPosts.lookupByExternalId(scope, nativeId);
            if (found.status != com.socialpilot.app.data.local.publishedpost.PublishedPostRepository.Status.FOUND) return;
            var query = commentAccess.bootstrapPostQuery(found.post, comments());
            if (query != null) CommentSyncWorker.enqueue(contextForComments, comments(), query);
        } catch (RuntimeException deferred) {
            // Publishing is durable already. Opening Inbox retries query creation, never the POST.
        }
    }

    public void bootstrapCommentQueries() {
        record Root(String channel,long revision,String post) {}
        var existing=new java.util.HashSet<Root>();
        for(var query:commentStore.inboxQueries()) if(query.target==com.socialpilot.app.data.remote.social.CommentPageRequest.Target.POST)
            existing.add(new Root(query.channelId,query.connectionRevision,query.postId));
        var json=new com.google.gson.Gson();
        for(String payload:database.commentSync().inboxPostPayloads()) {
            var post=json.fromJson(payload,com.socialpilot.app.data.local.publishedpost.PublishedPost.class);
            if(post==null||post.scope==null||existing.contains(new Root(post.scope.channelId,post.scope.connectionRevision,post.externalPostId)))continue;
            try { commentAccess.bootstrapPostQuery(post,comments()); }
            catch(com.socialpilot.app.data.local.comment.CommentPageWriter.Rejected stale) {
                if(stale.reason==com.socialpilot.app.data.local.comment.CommentPageWriter.Failure.STORAGE)throw stale;
                // Lifecycle/ownership changed since discovery. The persisted guard rejects this root.
            }
        }
    }

    /** IO only. The Worker and inbox share the production Channel/post/comment transaction. */
    public synchronized CommentRepository comments() {
        if (comments == null)
            comments = commentAccess.repository(commentStore.comments, KeystoreRecordCipher.commentCursors(),
                    commentNetwork::isOnline, io, java.util.concurrent.TimeUnit.MINUTES.toMillis(5));
        return comments;
    }

    /**
     * IO only. The single UTC clock, high-water and reply key: reply, quota and cleanup must all use this
     * instance. Limits stay null in production until the owner verifies the time source, so every use is closed.
     */
    public synchronized TrustedUtcRuntime trustedUtc() {
        if (trustedUtc == null) {
            trustedUtc = new TrustedUtcRuntime(database.getOpenHelper().getWritableDatabase(),
                    new BackendReplyClock.Transport() {
                        private BackendUtcTransport backend;

                        // Called under the clock's lock. An unusable origin fails the reading, not the app.
                        @Override public BackendReplyClock.Reading read(String requestId) throws IOException {
                            if (backend == null) backend = new BackendUtcTransport(BuildConfig.OAUTH_API_BASE_URL);
                            return backend.read(requestId);
                        }
                    },
                    TrustedUtcStore.device(contextForComments),
                    new AndroidReplyKeyStore(ReplyRuntimeFactory.KEY_ALIAS, contextForComments.getSharedPreferences(
                            ReplyRuntimeFactory.KEY_CONTINUITY_PREFERENCES, Context.MODE_PRIVATE)),
                    null, null);
        }
        return trustedUtc;
    }

    /** IO only, before opening/recreating the Goal UI. Requires the reviewed schema/source release. */
    public void bindGoalConsumer(com.socialpilot.app.data.repository.goal.GoalRuntimeFactory.Inputs inputs,
            java.util.function.Function<com.socialpilot.app.data.repository.goal.GoalFormAccess.Selection,
                    com.socialpilot.app.data.repository.goal.GoalFormAccess.Prepared> drafts) {
        var access = com.socialpilot.app.data.repository.goal.GoalRuntimeFactory.bind(
                database.getOpenHelper().getWritableDatabase(), inputs);
        goalForms = com.socialpilot.app.data.repository.goal.GoalFormAccess.bind(access, drafts);
    }

    /** IO only. Cancel/close an existing report consumer before rebinding and opening its replacement. */
    public void bindReportConsumer(com.socialpilot.app.data.report.WeeklyReportRuntimeFactory.Inputs inputs) {
        weeklyReports = com.socialpilot.app.data.report.WeeklyReportRuntimeFactory.bind(
                database.getOpenHelper().getWritableDatabase(), inputs);
    }

    private static ModelRegistry loadRegistry(Context context) {
        try (InputStream input = context.getAssets().open("ai_model_registry.json")) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int read; (read = input.read(buffer)) != -1; ) bytes.write(buffer, 0, read);
            return ModelRegistryParser.parseOrEmpty(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException missing) {
            return ModelRegistryParser.parseOrEmpty("");
        }
    }
}
