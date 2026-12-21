package com.socialpilot.fixtures;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

/** Runs in the test APK's own process, outside the app under test. Never ships in the app APK. */
public final class ShareSourceActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        TextView source = new TextView(this);
        source.setText("Public URL test source — external test APK");
        setContentView(source);
        if (state == null) {
            Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, getIntent().getStringExtra("publicUrl"));
            startActivity(Intent.createChooser(send, "Share from public URL test source"));
        }
    }
}
