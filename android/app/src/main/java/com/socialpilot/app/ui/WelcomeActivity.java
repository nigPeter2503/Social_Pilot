package com.socialpilot.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.socialpilot.app.R;
import com.socialpilot.app.databinding.ActivityWelcomeBinding;
import com.socialpilot.app.databinding.ItemWelcomeStepBinding;

/** Explains the three steps before any connection is made. */
public final class WelcomeActivity extends AppCompatActivity {
    private static final String PREFS = "workspace_ui";
    private static final String OPENED = "opened_workspace";
    private ActivityWelcomeBinding binding;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (hasOpenedWorkspace()) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }
        binding = ActivityWelcomeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyHeroInsets(getWindow(), binding.getRoot(), binding.welcomeHero);
        showStep(binding.welcomeWrite, 1, R.string.sp_intro_write, R.string.sp_intro_write_detail);
        showStep(binding.welcomeCreate, 2, R.string.sp_intro_create, R.string.sp_intro_create_detail);
        showStep(binding.welcomeReview, 3, R.string.sp_intro_review, R.string.sp_intro_review_detail);
        binding.welcomeConnect.setOnClickListener(view ->
                startActivity(MainActivity.workspaceIntent(this, MainActivity.Panel.CONNECT)));
        binding.welcomeOffline.setOnClickListener(view -> {
            markWorkspaceOpened(this);
            startActivity(MainActivity.workspaceIntent(this, MainActivity.Panel.BRIEF));
            finish();
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (binding != null && hasOpenedWorkspace()) finish();
    }

    private static void showStep(ItemWelcomeStepBinding step, int number, int title, int detail) {
        step.stepNumber.setText(String.valueOf(number));
        step.stepTitle.setText(title);
        step.stepDetail.setText(detail);
    }

    private boolean hasOpenedWorkspace() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(OPENED, false);
    }

    static void markWorkspaceOpened(Context context) {
        context.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(OPENED, true).apply();
    }
}
