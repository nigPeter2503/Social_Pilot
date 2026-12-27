package com.socialpilot.app.ui.inbox;

import android.widget.LinearLayout;
import androidx.lifecycle.ViewModelProvider;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.socialpilot.app.R;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.ChannelEntity;
import com.socialpilot.app.data.local.commentsync.CommentTables;
import com.socialpilot.app.data.local.commentsync.CommentRoomStore;
import com.socialpilot.app.data.local.comment.CommentCache;
import com.socialpilot.app.data.local.comment.CommentPageWriter;
import com.socialpilot.app.data.remote.social.CommentCursorCodec;
import com.socialpilot.app.data.remote.social.CommentPageRequest;
import com.socialpilot.app.data.remote.social.CommentRecord;
import com.socialpilot.app.data.repository.commentai.SelectedCommentContext;
import com.socialpilot.app.data.local.comment.CommentStore;
import com.socialpilot.app.data.repository.comment.CommentRepository;
import com.socialpilot.app.data.repository.comment.CommentSyncCoordinator;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javax.crypto.spec.SecretKeySpec;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public final class InboxScopeComposerFixtureTest {
    private static final Gson JSON = new Gson();

    @Test public void launcherInboxSwitchesToInstagramAndPassesOnlyItsSelectionToComposer() throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeTrue("Requires the dedicated Inbox fixture package",
                "com.socialpilot.app.qa.tv4sp043".equals(context.getPackageName()));
        var app = (SocialPilotApplication) context.getApplicationContext();
        AppDatabase db = app.container().database;
        var attempts = new AtomicInteger();
        var writer = CommentPageWriter.forSimulation(new CommentRoomStore(db).comments,
                new CommentCursorCodec(new SecretKeySpec(new byte[16], "AES")));
        var fixtureRepository = new CommentRepository(new CommentSyncCoordinator(new CommentCache(writer), q -> {
            attempts.incrementAndGet();
            throw new AssertionError("Inbox fixture must never call a provider");
        }, () -> 500L, () -> false, Runnable::run, 2), 1000L);
        var repositoryField = app.container().getClass().getDeclaredField("comments");
        repositoryField.setAccessible(true);
        Object prior = repositoryField.get(app.container());
        var fb = query(false, 1);
        var retired = query(true, 1);
        var ig = query(true, 2);
        db.runInTransaction(() -> {
            seed(db, fb, true, true);
            seed(db, ig, false, true);
            seed(db, retired, false, false);
        });

        repositoryField.set(app.container(), fixtureRepository);
        try (var launcher = ActivityScenario.launch(com.socialpilot.app.ui.MainActivity.class)) {
            launcher.onActivity(activity -> assertTrue(activity.findViewById(R.id.openInbox).performClick()));
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            await(() -> androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)
                    .stream().anyMatch(InboxActivity.class::isInstance));
            var model = new AtomicReference<InboxViewModel>();
            var screen = new AtomicReference<InboxActivity>();
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                var activities = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED);
                var inbox = activities.stream().filter(InboxActivity.class::isInstance)
                        .map(InboxActivity.class::cast).findFirst().orElseThrow();
                screen.set(inbox);
                model.set(new ViewModelProvider(inbox).get(InboxViewModel.class));
                model.get().select(fb.channelId, local(fb), CommentStore.Handled.HANDLED);
            });
            await(() -> hasOnly(model.get(), fb));
            onMain(() -> {
                assertEquals(1, screen.get().<LinearLayout>findViewById(R.id.inboxRows).getChildCount());
                model.get().select(ig.channelId, local(ig), CommentStore.Handled.UNHANDLED);
            });
            await(() -> hasOnly(model.get(), ig));
            onMain(() -> {
                var threads = model.get().state.getValue().options().threads();
                assertEquals(2, threads.size());
                assertTrue(threads.stream().noneMatch(thread ->
                        retired.queryFingerprint.equals(thread.query().queryFingerprint)));
                var rows = screen.get().<LinearLayout>findViewById(R.id.inboxRows);
                assertEquals(1, rows.getChildCount());
                assertTrue(rows.getChildAt(0).performClick());
            });
            await(() -> model.get().composerContext.getValue() != null);
            onMain(() -> {
                var result = model.get().composerContext.getValue();
                assertNotNull(result.facts());
                assertEquals("INSTAGRAM", result.facts().platform());
                assertEquals(ig.externalAccountId, result.facts().accountId());
                assertEquals(ig.channelId, result.facts().channelId());
                assertEquals(2, result.facts().revision());
                assertEquals(local(ig), result.facts().localPostId());
                assertEquals(ig.postId, result.facts().nativePostId());
                assertEquals("same-comment", result.facts().nativeCommentId());
                assertEquals(CommentRecord.ParentState.ROOT, result.facts().parent());
                assertNull(result.facts().parentId());
                assertNull(result.context());
                assertTrue(result.missing().contains(SelectedCommentContext.Missing.CURRENT_REPLY_AUTHORITY));
                assertFalse(model.get().composer.state().canSuggest());
                assertFalse(model.get().composer.state().canApprove());
            });
            assertEquals(0, attempts.get());
            System.out.println("TV4 Inbox: FB r1 handled=1, IG r2 unhandled=1, retired IG r1=0, "
                    + "IG r2 root selected; missing authority blocks suggestion/approval; provider=0");
        } finally {
            repositoryField.set(app.container(), prior);
        }
    }

    private static boolean hasOnly(InboxViewModel model, CommentPageRequest query) {
        var state = model.state.getValue();
        if (state == null || state.snapshot() == null || state.snapshot().rows().size() != 1) return false;
        var row = state.snapshot().rows().get(0);
        return query.queryFingerprint.equals(row.query().queryFingerprint)
                && "same-comment".equals(row.comment().observation.commentId)
                && state.snapshot().threads().size() == 1
                && state.snapshot().threads().get(0).view().state() == CommentRepository.State.OFFLINE_CACHED;
    }

    private static void await(BooleanSupplier condition) throws Exception {
        for (int i = 0; i < 160; i++) {
            var ready = new java.util.concurrent.atomic.AtomicBoolean();
            onMain(() -> ready.set(condition.getAsBoolean()));
            if (ready.get()) return;
            Thread.sleep(50);
        }
        fail("Inbox fixture did not reach the expected state");
    }

    private static void onMain(Runnable work) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(work);
    }

    private static CommentPageRequest query(boolean ig, long revision) {
        String nativePost = ig ? "qa-post-ig-" + revision : "qa-post-fb";
        return new CommentPageRequest(ig ? CommentPageRequest.Account.INSTAGRAM_PROFESSIONAL
                : CommentPageRequest.Account.FACEBOOK_PAGE, ig ? "switch-ig" : "switch-fb", revision,
                ig ? "qa-account-ig" : "qa-account-fb", nativePost,
                CommentPageRequest.Target.POST, nativePost, null,
                ig ? CommentPageRequest.Query.IG_COMMENTS : CommentPageRequest.Query.FB_TOPLEVEL,
                2, null, "v27.0", null);
    }

    private static String local(CommentPageRequest q) {
        return "local-" + q.channelId + "-" + q.connectionRevision;
    }

    private static void seed(AppDatabase db, CommentPageRequest q, boolean handled, boolean current) {
        if (current) {
            ChannelEntity channel = new ChannelEntity();
            channel.channelId = q.channelId;
            channel.platform = q.platform.name();
            channel.accountType = q.account.type.name();
            channel.externalAccountId = q.externalAccountId;
            channel.displayName = "MO_PHONG " + q.platform;
            channel.connectionRevision = q.connectionRevision;
            channel.status = "REAUTH_REQUIRED";
            db.channels().save(channel);
        }
        JsonObject scope = new JsonObject();
        scope.addProperty("platform", q.platform.name());
        scope.addProperty("channelId", q.channelId);
        scope.addProperty("connectionRevision", q.connectionRevision);
        scope.addProperty("accountType", q.account.type.name());
        scope.addProperty("externalAccountId", q.externalAccountId);
        var post = new CommentTables.Post();
        post.id = local(q);
        post.channelId = q.channelId;
        post.externalPostId = q.postId;
        JsonObject postPayload = new JsonObject();
        postPayload.addProperty("id", post.id);
        postPayload.add("scope", scope);
        postPayload.addProperty("externalPostId", q.postId);
        postPayload.addProperty("source", "MO_PHONG");
        postPayload.addProperty("content", "Synthetic post");
        postPayload.addProperty("contentSourceRef", "qa-content");
        postPayload.addProperty("ownershipEvidenceRef", "qa-ownership");
        post.payload = JSON.toJson(postPayload);
        db.commentSync().insert(post);

        var query = new CommentTables.QueryState();
        query.fingerprint = q.queryFingerprint;
        query.channelId = q.channelId;
        query.revision = q.connectionRevision;
        query.localPostId = post.id;
        query.definition = JSON.toJson(q);
        query.checkpoint = "{\"state\":\"COMPLETE\",\"lastCompleteSyncAt\":123,\"completedChains\":2}";
        query.attempt = "{\"lastAttemptAt\":200}";
        db.commentSync().remember(query);

        var comment = new CommentTables.Comment();
        comment.platform = q.platform.name();
        comment.channelId = q.channelId;
        comment.revision = q.connectionRevision;
        comment.localPostId = post.id;
        comment.commentId = current ? "same-comment" : "retired-comment";
        comment.handled = handled;
        JsonObject observation = new JsonObject();
        observation.add("scope", scope);
        observation.addProperty("postId", q.postId);
        observation.addProperty("commentId", comment.commentId);
        observation.addProperty("message", "Synthetic comment");
        observation.addProperty("contentState", "AVAILABLE");
        observation.addProperty("source", "MO_PHONG");
        observation.addProperty("sourceRef", "qa-comment-source");
        observation.addProperty("parentState", "ROOT");
        observation.addProperty("syncedAt", 123L);
        JsonObject commentPayload = new JsonObject();
        commentPayload.addProperty("localPostId", post.id);
        commentPayload.addProperty("parentState", "ROOT");
        commentPayload.addProperty("message", "Synthetic comment");
        commentPayload.add("observation", observation);
        comment.payload = JSON.toJson(commentPayload);
        db.commentSync().save(comment);
        var member = new CommentTables.Membership();
        member.fingerprint = query.fingerprint;
        member.commentId = comment.commentId;
        db.commentSync().include(member);
    }
}
