package com.socialpilot.app.ui.inbox;

import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.socialpilot.app.R;
import com.socialpilot.app.data.local.comment.CommentStore;
import com.socialpilot.app.data.repository.comment.*;
import com.socialpilot.app.databinding.ActivityInboxBinding;
import com.socialpilot.app.databinding.DialogReplyComposerBinding;
import com.socialpilot.app.ui.MainActivity;
import com.socialpilot.app.ui.PrototypeChrome;
import com.socialpilot.app.ui.UiKit;
import java.util.*;

public final class InboxActivity extends AppCompatActivity {
    private InboxViewModel model;
    private AlertDialog composerDialog;
    private InboxRepository.Labels labels;
    private ActivityInboxBinding binding;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        binding = ActivityInboxBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyInsets(getWindow(), binding.getRoot());
        binding.header.headerTitle.setText(R.string.inbox_title);
        PrototypeChrome.showBack(binding.header, false);
        binding.header.headerIcon.setVisibility(View.VISIBLE);
        binding.header.headerIcon.setImageResource(R.drawable.sp_refresh);
        binding.header.headerIcon.setContentDescription(getString(R.string.inbox_refresh));
        binding.workspaceNav.openInbox.setSelected(true);
        for (View tab : new View[] {binding.workspaceNav.navHome, binding.workspaceNav.navDrafts,
                binding.workspaceNav.myChannelsButton}) {
            tab.setOnClickListener(view -> {
                MainActivity.openTab(this, view.getId());
                overridePendingTransition(0, 0);
            });
        }
        model = new ViewModelProvider(this).get(InboxViewModel.class);
        binding.header.headerIcon.setOnClickListener(v -> model.refreshProvider());
        binding.inboxImport.setOnClickListener(v -> model.importChannels(this::chooseImportChannel));
        binding.inboxRefresh.setOnClickListener(v -> model.refreshProvider());
        binding.inboxCancel.setOnClickListener(v -> { model.cancelRefresh(); model.reload(); });
        binding.inboxClearFilters.setOnClickListener(v -> model.select(null, null, CommentStore.Handled.ALL));
        model.state.observe(this, this::render);
    }
    private void chooseImportChannel(List<com.socialpilot.app.domain.contract.social.ChannelInfo> channels) {
        if (channels.isEmpty()) {
            Toast.makeText(this, R.string.inbox_import_no_channels, Toast.LENGTH_LONG).show();
            return;
        }
        String[] names = channels.stream().map(channel -> channel.platform + " · " + channel(channel.channelId)
                + " (" + shortId(channel.externalAccountId) + ")").toArray(String[]::new);
        new MaterialAlertDialogBuilder(this).setTitle(R.string.inbox_channel)
                .setItems(names, (dialog, which) -> showImportDialog(channels.get(which))).show();
    }

    private void showImportDialog(com.socialpilot.app.domain.contract.social.ChannelInfo channel) {
        EditText input = new EditText(this);
        input.setSingleLine();
        input.setHint(R.string.inbox_import_id);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        new MaterialAlertDialogBuilder(this).setTitle(R.string.inbox_import).setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.inbox_import, (dialog, which) -> {
                    String postId = input.getText().toString().trim();
                    binding.inboxImport.setEnabled(false);
                    model.importPost(channel, postId, queued -> {
                        binding.inboxImport.setEnabled(true);
                        Toast.makeText(this, queued ? R.string.inbox_import_queued : R.string.inbox_import_failed,
                                Toast.LENGTH_LONG).show();
                    });
                }).show();
    }

    private String date(long value) {
        return UiKit.time(this, value);
    }
    private String channel(String id) {
        String name = labels == null ? null : labels.channels().get(id);
        if (name == null || name.trim().isEmpty()) return getString(R.string.inbox_unknown_channel, shortId(id));
        int matches = 0;
        for (String candidate : labels.channels().values()) if (name.equals(candidate)) matches++;
        return matches > 1 ? name + " (" + shortId(id) + ")" : name;
    }
    private String post(String id) {
        String text = labels == null ? null : labels.posts().get(id);
        return text == null || text.trim().isEmpty() ? getString(R.string.inbox_unknown_post, shortId(id))
                : text.replaceAll("\\s+", " ").substring(0, Math.min(72, text.replaceAll("\\s+", " ").length()));
    }
    private static String shortId(String id) { return id == null ? "?" : id.substring(Math.max(0,id.length()-6)); }
    private int status(CommentRepository.View view) {
        if (view.connection() == com.socialpilot.app.domain.contract.social.ConnectionStatus.REAUTH_REQUIRED)
            return R.string.inbox_reauth;
        if (view.error() != null) {
            switch (view.error().code) {
                case PERMISSION_REQUIRED: return R.string.inbox_permission_error;
                case AUTH_REQUIRED: return R.string.inbox_reauth;
                case CHANNEL_DISCONNECTED: return R.string.inbox_disconnected;
                default: return R.string.inbox_sync_error;
            }
        }
        if (view.failure() != null) return R.string.inbox_sync_error;
        switch (view.state()) {
            case LOADING: return R.string.inbox_refreshing;
            case OFFLINE_CACHED: return R.string.inbox_offline;
            case OFFLINE_NO_CACHE: return R.string.inbox_offline_empty;
            case NO_CACHE: return R.string.inbox_no_cache;
            case PARTIAL: return R.string.inbox_partial;
            case EMPTY: return R.string.inbox_empty;
            case ERROR: return R.string.inbox_sync_error;
            default: return R.string.inbox_cached;
        }
    }
    private void render(InboxViewModel.State state) {
        binding.inboxRows.removeAllViews();
        binding.inboxNotices.removeAllViews();
        if (state.labels() != null) labels = state.labels();
        bindFilters(state.options());
        var snapshot = state.snapshot();
        boolean ready = snapshot != null;
        binding.inboxContent.setText(state.loading() ? getString(R.string.inbox_loading)
                : state.failed() ? getString(R.string.inbox_error) : "");
        binding.inboxCancel.setVisibility(View.GONE);
        binding.inboxEmpty.setVisibility(ready && snapshot.rows().isEmpty() ? View.VISIBLE : View.GONE);
        binding.inboxScopeNote.setVisibility(ready && !snapshot.rows().isEmpty() ? View.VISIBLE : View.GONE);
        if (!ready) {
            binding.inboxNotices.setVisibility(View.GONE);
            return;
        }
        renderStatus(snapshot);
        for (var row : snapshot.rows()) addComment(row);
    }
    /** One line for the list, plus one notice for each channel that needs attention. */
    private void renderStatus(CommentInbox.Snapshot snapshot) {
        Long synced = null;
        boolean complete = !snapshot.threads().isEmpty(), refreshing = false;
        Map<String, UiKit.Tone> notices = new LinkedHashMap<>();
        for (var thread : snapshot.threads()) {
            var query = thread.query(); var view = thread.view();
            String local = labels == null ? null : labels.localPosts().get(query.queryFingerprint);
            if (model.saved.get("post") != null && !Objects.equals(model.saved.get("post"), local)) continue;
            Long at = view.lastCompleteSyncAt();
            if (at == null) complete = false;
            else if (synced == null || at < synced) synced = at;
            refreshing |= view.state() == CommentRepository.State.LOADING;
            int message = status(view);
            if (message == R.string.inbox_offline) {
                notices.put(at == null ? getString(message) : getString(R.string.inbox_offline_since, date(at)),
                        UiKit.Tone.WARN);
            } else if (message != R.string.inbox_cached && message != R.string.inbox_empty
                    && message != R.string.inbox_offline_empty) {
                boolean waiting = message == R.string.inbox_refreshing || message == R.string.inbox_no_cache
                        || message == R.string.inbox_partial;
                notices.put(getString(R.string.inbox_notice, channel(query.channelId), getString(message)),
                        waiting ? UiKit.Tone.INFO : UiKit.Tone.WARN);
            } else if (message == R.string.inbox_offline_empty) notices.put(getString(message), UiKit.Tone.WARN);
        }
        binding.inboxContent.setText(complete && synced != null
                ? getString(R.string.inbox_count, snapshot.rows().size(), date(synced))
                : getString(R.string.inbox_count_never, snapshot.rows().size()));
        binding.inboxNotices.setVisibility(notices.isEmpty() ? View.GONE : View.VISIBLE);
        for (var notice : notices.entrySet()) UiKit.message(binding.inboxNotices, notice.getValue(), notice.getKey());
        binding.inboxCancel.setVisibility(refreshing ? View.VISIBLE : View.GONE);
    }
    private void addComment(CommentInbox.Row row) {
        var comment = row.comment();
        LinearLayout card = UiKit.card(binding.inboxRows);
        TextView body = UiKit.text(card, R.style.TextAppearance_SocialPilot_Body,
                comment.message == null ? getString(R.string.inbox_content_missing) : comment.message);
        body.setTextSize(17);
        LinearLayout from = UiKit.row(card, 8);
        from.addView(UiKit.channelTile(this, row.query().platform
                == com.socialpilot.app.domain.contract.social.Platform.INSTAGRAM, 24));
        String origin = channel(row.query().channelId) + "\n" + post(comment.localPostId);
        if (comment.createdAt != null) origin += "\n" + date(comment.createdAt);
        if (comment.observation.source != com.socialpilot.app.data.remote.social.CommentRecord.Source.API_THAT) {
            origin += "\n" + getString(R.string.dashboard_fixture);
        }
        UiKit.grow(UiKit.text(from, R.style.TextAppearance_SocialPilot_Support, origin));
        View.OnClickListener reply = view -> model.selectComment(row, selection -> {
            if (selection == null) {
                Toast.makeText(this, R.string.inbox_selection_expired, Toast.LENGTH_LONG).show();
                return;
            }
            var selected = selection.selection().comment(); var query = selection.selection().query();
            model.compose(selection);
            showComposer((selected.message == null ? getString(R.string.inbox_content_missing) : selected.message)
                    + "\n\n" + getString(R.string.inbox_post_of, channel(query.channelId), post(selected.localPostId)));
        });
        card.setOnClickListener(reply);
        UiKit.textButton(UiKit.cardActions(card), getString(R.string.reply_title), R.drawable.sp_pencil, reply);
        UiKit.textButton(UiKit.cardActions(card), getString(R.string.inbox_mark), R.drawable.sp_pencil,
                view -> new MaterialAlertDialogBuilder(this).setTitle(R.string.inbox_mark)
                        .setItems(new String[]{getString(R.string.inbox_mark_handled), getString(R.string.inbox_mark_unhandled)},
                                (dialog, choice) -> model.markHandled(row, choice == 0, saved -> {
                                    if (!saved) Toast.makeText(this, R.string.inbox_selection_expired, Toast.LENGTH_LONG).show();
                                })).show());
    }
    private void showComposer(String details) {
        if(composerDialog!=null)composerDialog.dismiss();
        DialogReplyComposerBinding panel=DialogReplyComposerBinding.inflate(getLayoutInflater());
        panel.header.headerTitle.setText(R.string.reply_title);
        panel.replyContext.setText(details);
        EditText text=panel.replyText;text.setText(model.composer.state().text());
        TextView status=panel.replyStatus,sendState=panel.replySendState;
        Button suggest=panel.replySuggest,approve=panel.replyApprove,send=panel.replySend;
        Runnable updateSend=()->{
            String outcome=model.sendStatus.getValue();
            boolean approved=model.composer.state().status()==com.socialpilot.app.domain.commentai.ReplyComposer.Status.APPROVED;
            boolean settled="SENDING".equals(outcome)||"SUCCESS".equals(outcome)||"UNKNOWN".equals(outcome);
            send.setEnabled(model.sendAvailable()&&approved&&!settled);
            // Only the step the user is on is offered: approve first, then send.
            send.setVisibility(approved||settled?View.VISIBLE:View.GONE);
            approve.setVisibility(approved||settled?View.GONE:View.VISIBLE);
        };
        text.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {
                if(!s.toString().equals(model.composer.state().text()))model.composer.edit(s.toString());
            }
            public void afterTextChanged(android.text.Editable s) {}
        });
        suggest.setOnClickListener(v -> model.composer.suggest());
        send.setOnClickListener(v->new MaterialAlertDialogBuilder(this).setTitle(R.string.reply_send_confirm)
                .setMessage(model.composer.state().text())
                .setPositiveButton(R.string.reply_send,(dialog,which)->model.sendApproved())
                .setNegativeButton(android.R.string.cancel,null).show());
        approve.setOnClickListener(v -> {
            String exact=text.getText().toString();
            new MaterialAlertDialogBuilder(this).setTitle(R.string.reply_confirm).setMessage(exact)
                .setPositiveButton(R.string.reply_approve,(dialog,which)->model.composer.approve(exact))
                .setNegativeButton(android.R.string.cancel,null).show();
        });
        androidx.lifecycle.Observer<com.socialpilot.app.domain.commentai.ReplyComposer.State> observer = state -> {
            if(!text.getText().toString().equals(state.text())) { text.setText(state.text()); text.setSelection(text.length()); }
            suggest.setEnabled(state.canSuggest()); approve.setEnabled(state.canApprove());
            int message;
            if(state.status()==com.socialpilot.app.domain.commentai.ReplyComposer.Status.GENERATING)message=R.string.reply_generating;
            else if(state.status()==com.socialpilot.app.domain.commentai.ReplyComposer.Status.APPROVED)message=R.string.reply_approved;
            else if(state.status()==com.socialpilot.app.domain.commentai.ReplyComposer.Status.SUGGESTED)message=R.string.reply_suggested;
            else if(state.status()==com.socialpilot.app.domain.commentai.ReplyComposer.Status.BLOCKED)message=R.string.reply_failed;
            else if(state.canSuggest()||state.canApprove())message=R.string.reply_ready;
            else message=R.string.reply_unavailable;
            UiKit.setMessage(status,message==R.string.reply_failed||message==R.string.reply_unavailable?UiKit.Tone.WARN:UiKit.Tone.INFO,getString(message));
            updateSend.run();
        };
        androidx.lifecycle.Observer<String> sendObserver=outcome->{
            int label=switch(outcome){case "SENDING"->R.string.reply_sending;case "SUCCESS"->R.string.reply_sent;
                case "UNKNOWN"->R.string.reply_send_unknown;case "BLOCKED"->R.string.reply_send_blocked;default->0;};
            String message=label==0?"":getString(label);
            var result=model.sendResult.getValue();
            if(result!=null&&result.replyId()!=null)message += "\n"+getString(R.string.reply_receipt,result.replyId())+"\n"+getString(switch(result.verification()){case VERIFIED->R.string.reply_readback_verified;case MISMATCH->R.string.reply_readback_mismatch;default->R.string.reply_readback_pending;});
            sendState.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);
            UiKit.setMessage(sendState,"UNKNOWN".equals(outcome)||"BLOCKED".equals(outcome)?UiKit.Tone.WARN:UiKit.Tone.INFO,message);updateSend.run();
        };
        model.composerState.observe(this,observer);
        model.sendStatus.observe(this,sendObserver);
        composerDialog=new AlertDialog.Builder(this,R.style.ThemeOverlay_SocialPilot_FullScreen).setView(panel.getRoot()).create();
        panel.header.headerBack.setOnClickListener(view->composerDialog.dismiss());
        composerDialog.setOnDismissListener(dialog -> { model.composerState.removeObserver(observer);model.sendStatus.removeObserver(sendObserver); model.composer.cancel(); });
        composerDialog.show();
        // The dialog wraps its content by default; the footer has to sit at the bottom of the screen.
        for(View part=panel.getRoot();part!=null&&part.getId()!=android.R.id.content;
                part=part.getParent() instanceof View parent?parent:null)
            part.getLayoutParams().height=android.view.ViewGroup.LayoutParams.MATCH_PARENT;
        var window=composerDialog.getWindow();
        if(window!=null){
            window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT,android.view.ViewGroup.LayoutParams.MATCH_PARENT);
            PrototypeChrome.applyInsets(window,panel.getRoot());
        }
    }
    private void bindFilters(CommentInbox.Snapshot snapshot) {
        String channel = model.saved.get("channel"), post = model.saved.get("post");
        CommentStore.Handled handled = model.handled();
        List<String> channels = new ArrayList<>(), posts = new ArrayList<>();
        channels.add(null); posts.add(null);
        if (snapshot != null) for (var thread : snapshot.threads()) {
            if (!channels.contains(thread.query().channelId)) channels.add(thread.query().channelId);
        }
        if (labels != null) posts.addAll(labels.posts().keySet());
        if (!channels.contains(channel)) channels.add(channel);
        if (!posts.contains(post)) posts.add(post);
        List<String> names = new ArrayList<>(), titles = new ArrayList<>(), states = new ArrayList<>();
        for (String id : channels) names.add(id == null ? getString(R.string.inbox_channel) : channel(id));
        for (String id : posts) titles.add(id == null ? getString(R.string.inbox_post) : post(id));
        var values = CommentStore.Handled.values();
        for (var value : values) states.add(getString(value == CommentStore.Handled.ALL ? R.string.inbox_all
                : value == CommentStore.Handled.HANDLED ? R.string.inbox_done : R.string.inbox_pending));
        bind(binding.inboxHandled, R.string.inbox_handled, states, handled.ordinal(), handled != CommentStore.Handled.ALL,
                index -> model.select(channel, post, values[index]));
        bind(binding.inboxChannel, R.string.inbox_pick_channel, names, channels.indexOf(channel), channel != null,
                index -> model.select(channels.get(index), post, handled));
        bind(binding.inboxPost, R.string.inbox_pick_post, titles, posts.indexOf(post), post != null,
                index -> model.select(channel, posts.get(index), handled));
        boolean filtered = channel != null || post != null || handled != CommentStore.Handled.ALL;
        binding.inboxClearFilters.setVisibility(filtered ? View.VISIBLE : View.GONE);
        binding.inboxEmptyTitle.setText(filtered ? R.string.inbox_no_matches : R.string.inbox_empty_title);
    }
    private void bind(MaterialButton chip, int title, List<String> options, int selected, boolean active,
            java.util.function.IntConsumer picked) {
        chip.setText(options.get(selected));
        chip.setSelected(active);
        chip.setOnClickListener(view -> UiKit.choose(this, getString(title), options, selected, picked));
    }
    @Override protected void onStart() { super.onStart(); model.attach(); }
    @Override protected void onStop() { if(composerDialog!=null)composerDialog.dismiss(); model.detach(); super.onStop(); }
}
