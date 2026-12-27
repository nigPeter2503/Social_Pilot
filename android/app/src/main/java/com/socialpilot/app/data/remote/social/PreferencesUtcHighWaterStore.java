package com.socialpilot.app.data.remote.social;

import android.content.SharedPreferences;
import java.time.Instant;
import java.util.Objects;

/** Owner supplies dedicated backup-excluded preferences. No default identity or reset API. */
public final class PreferencesUtcHighWaterStore implements DurableUtcHighWater.Store {
    private final SharedPreferences preferences;
    public PreferencesUtcHighWaterStore(SharedPreferences preferences) {
        this.preferences=Objects.requireNonNull(preferences);
    }
    @Override public DurableUtcHighWater.State read() {
        String phase=preferences.getString("phase",null),utc=preferences.getString("utc",null);
        if(phase==null&&utc==null)return null;
        if(phase==null)throw new IllegalStateException("Incomplete high-water journal");
        return new DurableUtcHighWater.State(DurableUtcHighWater.Phase.valueOf(phase),utc==null?null:Instant.parse(utc));
    }
    @Override public void commit(DurableUtcHighWater.State state) {
        if(!preferences.edit().putString("phase",state.phase().name())
                .putString("utc",state.utc()==null?null:state.utc().toString()).commit())
            throw new IllegalStateException("High-water durable commit failed");
    }
}
