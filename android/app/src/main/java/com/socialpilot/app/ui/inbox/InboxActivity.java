package com.socialpilot.app.ui.inbox;

import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.core.view.*;
import com.socialpilot.app.R;
import com.socialpilot.app.data.local.comment.CommentStore;
import com.socialpilot.app.data.repository.comment.CommentInbox;
import java.text.DateFormat;
import java.util.*;

public final class InboxActivity extends AppCompatActivity {
    private InboxViewModel model;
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
        model.state.observe(this, state -> {
            TextView content = findViewById(R.id.inboxContent);
            if (state.loading()) { content.setText(R.string.inbox_loading); return; }
            if (state.failed()) { content.setText(R.string.inbox_error); return; }
            bindFilters(state.options());
            StringBuilder text = new StringBuilder();
            for (var thread : state.snapshot().threads()) {
                var q = thread.query(); var status = thread.view();
                text.append(q.platform).append(" · ").append(q.postId).append('\n');
                // Domain status is mapped to localized UI strings, not presented as an empty sync.
                text.append(getString(status.failure() != null || status.error() != null ? R.string.inbox_permission_error
                        : !status.online() ? R.string.inbox_offline : R.string.inbox_cache_notice));
                text.append(" · ").append(getString(status.freshness() == com.socialpilot.app.data.repository.comment.CommentRepository.Freshness.FRESH ? R.string.inbox_fresh : R.string.inbox_stale));
                text.append(" · ").append(getString(R.string.inbox_sync)).append(": ");
                text.append(status.lastCompleteSyncAt() == null ? getString(R.string.inbox_never)
                        : DateFormat.getDateTimeInstance().format(new Date(status.lastCompleteSyncAt()))).append("\n\n");
            }
            for (var row : state.snapshot().rows()) {
                var c = row.comment();
                text.append(row.query().platform).append(" · ").append(row.query().postId).append('\n');
                text.append(c.observation.source).append(" · ").append(c.observation.commentId).append('\n');
                text.append(c.message == null ? getString(R.string.inbox_content_missing) : c.message).append("\n\n");
            }
            if (state.snapshot().rows().isEmpty()) text.append(getString(R.string.inbox_no_matches));
            content.setText(text);
        });
    }
    private void bindFilters(CommentInbox.Snapshot snapshot) {
        ((Spinner) findViewById(R.id.inboxChannel)).setOnItemSelectedListener(null);
        ((Spinner) findViewById(R.id.inboxPost)).setOnItemSelectedListener(null);
        ((Spinner) findViewById(R.id.inboxHandled)).setOnItemSelectedListener(null);
        channels.clear(); posts.clear();
        channels.add(null); posts.add(null);
        for (var t : snapshot.threads()) {
            if (!channels.contains(t.query().channelId)) channels.add(t.query().channelId);
        }
        for (var row : snapshot.rows()) if (!posts.contains(row.comment().localPostId)) posts.add(row.comment().localPostId);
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
                String c = channels.get(channel.getSelectedItemPosition()), p = posts.get(post.getSelectedItemPosition());
                var h = CommentStore.Handled.values()[handled.getSelectedItemPosition()];
                if (!Objects.equals(c, model.saved.get("channel")) || !Objects.equals(p, model.saved.get("post")) || h != model.handled())
                    model.select(c, p, h);
            }
        };
        ((Spinner) findViewById(R.id.inboxChannel)).setOnItemSelectedListener(listener);
        ((Spinner) findViewById(R.id.inboxPost)).setOnItemSelectedListener(listener);
        handled.setOnItemSelectedListener(listener);
    }
    private void bind(int id, List<String> values, String selected, int title) {
        List<String> labels = new ArrayList<>(values); labels.set(0, getString(title));
        Spinner spinner = findViewById(id);
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        // Keep unknown saved selections to avoid silently broadening the filter after restart.
        if (selected != null && !values.contains(selected)) {
            values.add(selected); labels.add(selected);
            spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        }
        spinner.setSelection(Math.max(0, values.indexOf(selected)));
    }
    @Override protected void onStart() { super.onStart(); model.reload(); }
    @Override protected void onStop() { model.detach(); super.onStop(); }
}