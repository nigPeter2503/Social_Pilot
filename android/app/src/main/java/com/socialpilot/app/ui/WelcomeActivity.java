package com.socialpilot.app.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import com.socialpilot.app.R;
import com.socialpilot.app.databinding.ActivityWelcomeBinding;

/** Demonstrates the workflow using local examples before any connection. */
public final class WelcomeActivity extends AppCompatActivity {
    private static final String PREFS = "workspace_ui";
    private static final String OPENED = "opened_workspace";
    private static final String DEMO_CHANNEL = "demo_instagram";
    private ActivityWelcomeBinding binding;
    private boolean instagram;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (hasOpenedWorkspace()) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }
        binding = ActivityWelcomeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        PrototypeChrome.applyInsets(getWindow(), binding.getRoot());
        binding.header.headerBack.setVisibility(View.GONE);
        binding.header.headerLogo.setVisibility(View.VISIBLE);
        binding.header.headerTitle.setText(R.string.app_name);
        PrototypeChrome.stackAtLargeText(binding.demoChannels);
        binding.demoFacebook.setOnClickListener(view -> showDemo(false));
        binding.demoInstagram.setOnClickListener(view -> showDemo(true));
        showDemo(state != null && state.getBoolean(DEMO_CHANNEL));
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

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putBoolean(DEMO_CHANNEL, instagram);
        super.onSaveInstanceState(out);
    }

    private void showDemo(boolean useInstagram) {
        instagram = useInstagram;
        binding.demoFacebook.setSelected(!instagram);
        binding.demoInstagram.setSelected(instagram);
        binding.demoAccount.setText(instagram ? R.string.sp_intro_demo_account_ig : R.string.sp_intro_demo_account);
        PrototypeChrome.setChannelMark(binding.demoAccount, instagram);
        binding.demoImage.setInstagram(instagram);
        binding.demoCaption.setText(instagram ? R.string.sp_intro_demo_caption_ig : R.string.sp_intro_demo_caption_fb);
    }

    private boolean hasOpenedWorkspace() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(OPENED, false);
    }

    static void markWorkspaceOpened(Context context) {
        context.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(OPENED, true).apply();
    }
}
