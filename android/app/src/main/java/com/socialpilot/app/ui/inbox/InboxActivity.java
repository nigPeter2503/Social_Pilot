package com.socialpilot.app.ui.inbox;

import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.core.view.*;
import com.socialpilot.app.R;
import com.socialpilot.app.data.local.comment.CommentStore;
import com.socialpilot.app.data.repository.comment.*;
import java.text.DateFormat;
import java.util.*;

public final class InboxActivity extends AppCompatActivity {
    private InboxViewModel model;
    private AlertDialog composerDialog;
    private InboxRepository.Labels labels;
    private final List<String> channels = new ArrayList<>(), posts = new ArrayList<>();

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_inbox);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.inboxRoot), (view, insets) -> {
            var bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            int padding = (int) (16 * getResources().getDisplayMetrics().density);
            view.setPadding(bars.left + padding, bars.top + padding, bars.right + padding, bars.bottom + padding);
            return insets;
        });
        model = new ViewModelProvider(this).get(InboxViewModel.class);
        findViewById(R.id.inboxReload).setOnClickListener(v -> model.reload());
        findViewById(R.id.inboxRefresh).setOnClickListener(v -> model.refreshProvider());
        findViewById(R.id.inboxCancel).setOnClickListener(v -> { model.cancelRefresh(); model.reload(); });
        model.state.observe(this, this::render);
    }
    private String date(Long value) {
        return value == null ? getString(R.string.inbox_never) : DateFormat.getDateTimeInstance().format(new Date(value));
    }
    private String channel(String id) {
        String name = labels == null ? null : labels.channels().get(id);
        if (name == null || name.trim().isEmpty()) return getString(R.string.inbox_unknown_channel, shortId(id));
        int matches = 0;
        for (String candidate : labels.channels().values()) if (name.equals(candidate)) matches++;
        return matches > 1 ? name + " · " + shortId(id) : name;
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
        TextView content = findViewById(R.id.inboxContent);
        LinearLayout rows = findViewById(R.id.inboxRows);
        rows.removeAllViews();
        if (state.labels() != null) labels = state.labels();
        if (state.options() != null) bindFilters(state.options());
        StringBuilder text = new StringBuilder();
        if (state.loading()) text.append(getString(R.string.inbox_loading)).append('\n');
        if (state.failed()) text.append(getString(R.string.inbox_error)).append('\n');
        if (state.snapshot() == null) { content.setText(text); return; }
        for (var thread : state.snapshot().threads()) {
            var q = thread.query(); var view = thread.view();
            String local = labels == null ? null : labels.localPosts().get(q.queryFingerprint);
            if (model.saved.get("post") != null && !Objects.equals(model.saved.get("post"), local)) continue;
            text.append(q.platform).append(" · ").append(channel(q.channelId)).append(" · ").append(post(local)).append('\n');
            text.append(getString(status(view))).append(" · ").append(getString(
                    view.freshness() == CommentRepository.Freshness.FRESH ? R.string.inbox_fresh : R.string.inbox_stale)).append('\n');
            text.append(getString(R.string.inbox_attempt)).append(": ").append(date(view.lastAttemptAt())).append('\n');
            text.append(getString(R.string.inbox_sync)).append(": ").append(date(view.lastCompleteSyncAt())).append('\n');
            text.append(getString(q.target == com.socialpilot.app.data.remote.social.CommentPageRequest.Target.COMMENT
                    ? R.string.inbox_replies_scope : R.string.inbox_top_level)).append("\n\n");
        }
        for (var row : state.snapshot().rows()) {
            var c = row.comment();
            LinearLayout commentRow = new LinearLayout(this);
            commentRow.setOrientation(LinearLayout.VERTICAL);
            TextView item = new TextView(this);
            item.setTextSize(16); item.setPadding(0,16,0,24); item.setMinHeight(48);
            String source = c.observation.source == com.socialpilot.app.data.remote.social.CommentRecord.Source.API_THAT
                    ? getString(R.string.inbox_source_live) : "MO_PHONG · " + c.observation.source;
            item.setText(row.query().platform + " · " + channel(row.query().channelId) + " · " + post(c.localPostId)
                    + "\n" + source + " · " + date(c.createdAt) + "\n"
                    + (c.message == null ? getString(R.string.inbox_content_missing) : c.message)
                    + "\n" + getString(R.string.inbox_select));
            item.setFocusable(true); item.setOnClickListener(v -> model.selectComment(row, selection -> {
                if (selection == null) { Toast.makeText(this, R.string.inbox_selection_expired, Toast.LENGTH_LONG).show(); return; }
                var selected = selection.selection().comment(); var q = selection.selection().query();
                String details = q.platform + " · " + channel(q.channelId) + "\n"
                        + getString(R.string.inbox_context) + "\n" + post(selected.localPostId)
                        + "\n" + getString(R.string.inbox_parent) + ": " + selected.parentState
                        + "\n" + getString(R.string.inbox_reply_handoff);
                model.compose(selection);
                showComposer(details);
            }));
            commentRow.setOnClickListener(v -> item.performClick());
            commentRow.addView(item);
            Button mark = new Button(this);
            mark.setText(R.string.inbox_mark);
            mark.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(R.string.inbox_mark)
                    .setItems(new String[]{getString(R.string.inbox_mark_handled),getString(R.string.inbox_mark_unhandled)},
                            (dialog,choice)->model.markHandled(row,choice==0,saved->{
                                if(!saved)Toast.makeText(this,R.string.inbox_selection_expired,Toast.LENGTH_LONG).show();
                            })).show());
            commentRow.addView(mark);
            rows.addView(commentRow);
        }
        if (state.snapshot().rows().isEmpty()) text.append(getString(R.string.inbox_no_matches));
        content.setText(text);
    }
    private void showComposer(String details) {
        if(composerDialog!=null)composerDialog.dismiss();
        LinearLayout panel=new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL);
        int padding=(int)(16*getResources().getDisplayMetrics().density); panel.setPadding(padding,padding,padding,padding);
        TextView context=new TextView(this); context.setText(details); panel.addView(context);
        EditText text=new EditText(this); text.setHint(R.string.reply_text); text.setMinLines(3);
        text.setText(model.composer.state().text()); panel.addView(text);
        TextView status=new TextView(this); panel.addView(status);
        Button suggest=new Button(this); suggest.setText(R.string.reply_suggest); panel.addView(suggest);
        Button approve=new Button(this); approve.setText(R.string.reply_approve); panel.addView(approve);
        Button send=new Button(this);send.setText(R.string.reply_send);panel.addView(send);
        TextView sendState=new TextView(this);panel.addView(sendState);
        Runnable updateSend=()->{
            String outcome=model.sendStatus.getValue();
            send.setEnabled(model.sendAvailable()&&model.composer.state().status()==com.socialpilot.app.domain.commentai.ReplyComposer.Status.APPROVED
                    &&!("SENDING".equals(outcome)||"SUCCESS".equals(outcome)||"UNKNOWN".equals(outcome)));
        };
        text.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {
                if(!s.toString().equals(model.composer.state().text()))model.composer.edit(s.toString());
            }
            public void afterTextChanged(android.text.Editable s) {}
        });
        suggest.setOnClickListener(v -> model.composer.suggest());
        send.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(R.string.reply_send_confirm)
                .setMessage(model.composer.state().text())
                .setPositiveButton(R.string.reply_send,(dialog,which)->model.sendApproved())
                .setNegativeButton(android.R.string.cancel,null).show());
        approve.setOnClickListener(v -> {
            String exact=text.getText().toString();
            new AlertDialog.Builder(this).setTitle(R.string.reply_confirm).setMessage(exact)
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
            status.setText(message);
            updateSend.run();
        };
        androidx.lifecycle.Observer<String> sendObserver=outcome->{
            int label=switch(outcome){case "SENDING"->R.string.reply_sending;case "SUCCESS"->R.string.reply_sent;
                case "UNKNOWN"->R.string.reply_send_unknown;case "BLOCKED"->R.string.reply_send_blocked;default->0;};
            String message=label==0?"":getString(label);
            var result=model.sendResult.getValue();
            if(result!=null&&result.replyId()!=null)message += "\n"+getString(R.string.reply_receipt,result.replyId())+"\n"+getString(switch(result.verification()){case VERIFIED->R.string.reply_readback_verified;case MISMATCH->R.string.reply_readback_mismatch;default->R.string.reply_readback_pending;});
            sendState.setText(message);updateSend.run();
        };
        model.composerState.observe(this,observer);
        model.sendStatus.observe(this,sendObserver);
        composerDialog=new AlertDialog.Builder(this).setTitle(R.string.reply_title).setView(panel)
            .setNegativeButton(android.R.string.cancel,null).create();
        composerDialog.setOnDismissListener(dialog -> { model.composerState.removeObserver(observer);model.sendStatus.removeObserver(sendObserver); model.composer.cancel(); });
        composerDialog.show();
    }
    private void bindFilters(CommentInbox.Snapshot snapshot) {
        ((Spinner) findViewById(R.id.inboxChannel)).setOnItemSelectedListener(null);
        ((Spinner) findViewById(R.id.inboxPost)).setOnItemSelectedListener(null);
        ((Spinner) findViewById(R.id.inboxHandled)).setOnItemSelectedListener(null);
        channels.clear(); posts.clear(); channels.add(null); posts.add(null);
        for (var t : snapshot.threads()) if (!channels.contains(t.query().channelId)) channels.add(t.query().channelId);
        if (labels != null) posts.addAll(labels.posts().keySet());
        bind(R.id.inboxChannel, channels, model.saved.get("channel"), R.string.inbox_channel);
        bind(R.id.inboxPost, posts, model.saved.get("post"), R.string.inbox_post);
        Spinner handled = findViewById(R.id.inboxHandled);
        handled.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{getString(R.string.inbox_all), getString(R.string.inbox_done), getString(R.string.inbox_pending)}));
        handled.setSelection(model.handled().ordinal());
        AdapterView.OnItemSelectedListener listener = new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                Spinner channel = findViewById(R.id.inboxChannel), post = findViewById(R.id.inboxPost);
                int ci=channel.getSelectedItemPosition(), pi=post.getSelectedItemPosition(), hi=handled.getSelectedItemPosition();
                if (ci < 0 || ci >= channels.size() || pi < 0 || pi >= posts.size() || hi < 0) return;
                String c = channels.get(ci), p = posts.get(pi);
                var h = CommentStore.Handled.values()[hi];
                if (!Objects.equals(c, model.saved.get("channel")) || !Objects.equals(p, model.saved.get("post")) || h != model.handled())
                    model.select(c, p, h);
            }
        };
        ((Spinner) findViewById(R.id.inboxChannel)).setOnItemSelectedListener(listener);
        ((Spinner) findViewById(R.id.inboxPost)).setOnItemSelectedListener(listener);
        handled.setOnItemSelectedListener(listener);
    }
    private void bind(int id, List<String> values, String selected, int title) {
        if (selected != null && !values.contains(selected)) values.add(selected);
        List<String> display = new ArrayList<>(); display.add(getString(title));
        for (int i=1;i<values.size();i++) display.add(id == R.id.inboxChannel ? channel(values.get(i)) : post(values.get(i)));
        Spinner spinner = findViewById(id);
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, display));
        spinner.setSelection(Math.max(0, values.indexOf(selected)));
    }
    @Override protected void onStart() { super.onStart(); model.attach(); }
    @Override protected void onStop() { if(composerDialog!=null)composerDialog.dismiss(); model.detach(); super.onStop(); }
}
