package com.socialpilot.app.ui.goal;

import android.os.Bundle;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.socialpilot.app.R;
import com.socialpilot.app.data.repository.goal.GoalFormAccess;

/** Counts are user input; baseline provenance, periods, definition and progress belong to the producer. */
public final class GoalFormActivity extends AppCompatActivity {
    private GoalFormViewModel model;
    private EditText baseline, target;
    private TextView status, progress;
    private Button save;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density); root.setPadding(pad,pad,pad,pad);
        TextView title = new TextView(this); title.setText(R.string.goal_form_title); root.addView(title);
        baseline = field(root, R.string.goal_form_baseline, "goalBaseline");
        target = field(root, R.string.goal_form_target, "goalTarget");
        save = new Button(this); save.setText(R.string.goal_form_save); save.setTag("goalSave"); root.addView(save);
        Button cancel = new Button(this); cancel.setText(R.string.goal_form_cancel); root.addView(cancel);
        status = new TextView(this); status.setTag("goalStatus"); root.addView(status);
        progress = new TextView(this); progress.setTag("goalProgress"); root.addView(progress);
        ScrollView scroll = new ScrollView(this); scroll.addView(root); setContentView(scroll);
        model = new ViewModelProvider(this).get(GoalFormViewModel.class);
        model.form.observe(this, value -> {
            if (value != null) {
                status.setText(R.string.goal_form_ready);
                String b = model.state.get("baseline"), t = model.state.get("target");
                baseline.setText(b == null ? (value.metadata().baseline == null ? "" : value.metadata().baseline.toPlainString()) : b);
                target.setText(t == null ? (value.metadata().target == null ? "" : value.metadata().target.toPlainString()) : t);
            }
            renderEnabled();
        });
        model.busy.observe(this, busy -> { if (busy) status.setText(R.string.goal_form_loading); renderEnabled(); });
        model.unavailable.observe(this, unavailable -> { if (unavailable) status.setText(R.string.goal_form_unavailable); });
        model.saved.observe(this, result -> {
            if (result == null) return;
            int label = switch(result.status()) {
                case SAVED -> R.string.goal_form_saved;
                case INVALID -> R.string.goal_form_invalid;
                case CONFLICT -> R.string.goal_form_conflict;
                case STALE_SCOPE -> R.string.goal_form_stale;
            };
            status.setText(label); renderEnabled();
        });
        model.progress.observe(this, result -> {
            if (result == null || result.value() == null) { progress.setText(R.string.goal_form_no_progress); return; }
            // Exact value/reason/completion are supplied by GoalReadEnvelope, never recomputed here.
            var value = result.value();
            var exact = value.progressExact;
            int completion = switch (exact.completion()) {
                case REACHED -> R.string.goal_form_reached;
                case IN_PROGRESS -> R.string.goal_form_in_progress;
                case NOT_REACHED -> R.string.goal_form_not_reached;
                default -> R.string.goal_form_no_progress;
            };
            progress.setText(getString(R.string.goal_form_progress,
                    exact.actualDecimal() == null ? "—" : exact.actualDecimal(),
                    exact.rawProgressDecimal() == null ? "—" : exact.rawProgressDecimal(), getString(completion)));
            int reason = getResources().getIdentifier("goal_form_reason_" + exact.reason().name().toLowerCase(java.util.Locale.ROOT),
                    "string", getPackageName());
            if (reason != 0) progress.append("\n" + getString(reason));
        });
        save.setOnClickListener(v -> model.save(baseline.getText().toString(), target.getText().toString()));
        cancel.setOnClickListener(v -> { model.stop(); finish(); });
        android.text.TextWatcher edits = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {
                model.state.set("baseline", baseline.getText().toString());
                model.state.set("target", target.getText().toString());
            }
            public void afterTextChanged(android.text.Editable value) {}
        };
        baseline.addTextChangedListener(edits); target.addTextChangedListener(edits);
    }
    private EditText field(LinearLayout root, int label, String tag) {
        TextView text = new TextView(this); text.setText(label); root.addView(text);
        EditText field = new EditText(this); field.setTag(tag); field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER); root.addView(field); return field;
    }
    private void renderEnabled() {
        boolean enabled = model.form.getValue() != null && !Boolean.TRUE.equals(model.busy.getValue());
        save.setEnabled(enabled); baseline.setEnabled(enabled); target.setEnabled(enabled);
    }
    @Override protected void onStart() {
        super.onStart();
        String id = model.state.get("savedGoalId");
        if (id == null) id = model.state.get("submittedGoalId");
        if (id == null) id = getIntent().getStringExtra("goalId");
        model.start(new GoalFormAccess.Selection(getIntent().getStringExtra("channelId"),
                getIntent().getLongExtra("connectionRevision", 0), id));
    }
    @Override protected void onStop() {
        model.state.set("baseline", baseline.getText().toString()); model.state.set("target", target.getText().toString());
        model.stop(); super.onStop();
    }
}
