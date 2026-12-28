package com.socialpilot.app.ui;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import androidx.activity.OnBackPressedCallback;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.socialpilot.app.R;
import com.socialpilot.app.databinding.ActivityAltTextBinding;

public final class AltTextActivity extends AppCompatActivity {
    private ActivityAltTextBinding binding;
    private AltTextViewModel model;
    private boolean rendering;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAltTextBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyInsets(getWindow(), binding.getRoot());
        binding.header.headerTitle.setText(R.string.alt_title);
        String briefId = getIntent().getStringExtra(EditorPreviewActivity.BRIEF_ID);
        String channelId = getIntent().getStringExtra(EditorPreviewActivity.CHANNEL_ID);
        if (briefId == null || channelId == null) {
            finish();
            return;
        }
        model = new ViewModelProvider(this).get(AltTextViewModel.class);
        var lengthFilter = new android.text.InputFilter.LengthFilter(AltTextViewModel.MAX_DESCRIPTION_LENGTH);
        binding.altDescription.setFilters(new android.text.InputFilter[]{
                (source, start, end, dest, dstart, dend) -> rendering ? null
                        : lengthFilter.filter(source, start, end, dest, dstart, dend)});
        binding.altLengthHint.setText(getString(R.string.alt_input_limit, AltTextViewModel.MAX_DESCRIPTION_LENGTH));
        binding.altDescription.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                if (!rendering) model.edit(text.toString());
            }
            @Override public void afterTextChanged(Editable text) { }
        });
        binding.altSave.setOnClickListener(view -> model.save());
        binding.altSuggest.setOnClickListener(view -> model.suggest());
        binding.altUseSuggestion.setOnClickListener(view -> model.useSuggestion());
        binding.altCancel.setOnClickListener(view -> model.cancelSuggestion());
        binding.header.headerBack.setOnClickListener(view -> requestBack());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { requestBack(); }
        });
        model.state().observe(this, state -> {
            rendering = true;
            if (!binding.altDescription.getText().toString().equals(state.text())) {
                binding.altDescription.setText(state.text());
            }
            rendering = false;
            binding.altDescription.setEnabled(state.image() != null && !state.busy());
            binding.altSave.setEnabled(!state.busy() && state.dirty());
            binding.altSuggest.setEnabled(state.image() != null && !state.busy());
            binding.altCancel.setVisibility(state.generating() ? View.VISIBLE : View.GONE);
            binding.altSuggestionCard.setVisibility(state.suggestion() == null ? View.GONE : View.VISIBLE);
            binding.altSuggestion.setText(state.suggestion());
            binding.altUseSuggestion.setVisibility(state.suggestion() == null ? View.GONE : View.VISIBLE);
            binding.altUseSuggestion.setEnabled(!state.busy());
            binding.altStatus.setText(state.message() == 0 ? "" : getString(state.message()));
            binding.altStatus.setVisibility(state.message() == 0 ? View.GONE : View.VISIBLE);
            if (state.message() == R.string.alt_saved) setResult(RESULT_OK);
            binding.altBusy.setVisibility(state.busy() ? View.VISIBLE : View.GONE);
            if (state.image() != null) binding.altImage.setImageBitmap(state.image().preview());
        });
        model.load(briefId, channelId);
    }

    private void requestBack() {
        var state = model.state().getValue();
        if (state.saving()) return;
        if (!state.dirty()) {
            finish();
            return;
        }
        new MaterialAlertDialogBuilder(this).setMessage(R.string.alt_discard)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.editor_discard_draft, (dialog, which) -> finish()).show();
    }

    @Override protected void onStop() {
        if (model != null) model.cancelSuggestion();
        super.onStop();
    }
}
