package com.socialpilot.app.data.ai;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.ModelEntry;
import com.socialpilot.app.domain.contract.ai.ModelRegistry;
import java.util.Objects;

/**
 * Provider/model chosen per task. Settings only: changing a selection never touches drafts,
 * keys or recorded usage. A selection that is no longer in the registry reads as none.
 */
// commit() is deliberate: called from a worker, and the caller reports a failed save.
@SuppressLint("ApplySharedPref")
public final class ModelSelectionStore implements ContentFallback.Choices {
    // One store per app graph. Dispatch may read this token without touching preferences.
    private volatile long revision;
    private boolean consentSaved = true;

    @Override public long fallbackRevision() {
        return revision;
    }

    private final SharedPreferences preferences;
    private final ModelRegistry registry;

    public ModelSelectionStore(SharedPreferences preferences, ModelRegistry registry) {
        this.preferences = Objects.requireNonNull(preferences);
        this.registry = Objects.requireNonNull(registry);
    }

    @Override
    public synchronized ModelEntry selected(AiTaskType task) {
        return read(name(task), task);
    }

    private ModelEntry read(String key, AiTaskType task) {
        String raw = preferences.getString(key, null);
        if (raw == null) return null;
        int separator = raw.indexOf('|');
        if (separator <= 0) return null;
        try {
            ModelEntry entry = registry.find(AiRequest.Provider.valueOf(raw.substring(0, separator)),
                    raw.substring(separator + 1));
            return entry != null && entry.tasks.contains(task) ? entry : null;
        } catch (IllegalArgumentException unknownProvider) {
            return null;
        }
    }

    private static final String FALLBACK = "fallback.CONTENT_TEXT";

    /** Only the text pipeline may opt in. Never transfer consent to a different primary. */
    public synchronized boolean selectFallback(ModelEntry primary, ModelEntry alternate) {
        if (primary == null || selected(AiTaskType.CONTENT_TEXT) != primary) return false;
        if (alternate != null && (alternate.provider() == primary.provider()
                || registry.find(alternate.provider(), alternate.model()) != alternate
                || !alternate.tasks.contains(AiTaskType.CONTENT_TEXT))) return false;
        revision++;
        // commit() can change the in-process value even on a failed disk write.
        consentSaved = false;
        SharedPreferences.Editor edit = preferences.edit();
        if (alternate == null) edit.remove(FALLBACK);
        else edit.putString(FALLBACK, alternate.provider().name() + "|" + alternate.model());
        consentSaved = edit.commit();
        return consentSaved;
    }

    @Override public synchronized ModelEntry fallbackFor(AiRequest.Provider provider, String model) {
        ModelEntry primary = selected(AiTaskType.CONTENT_TEXT);
        if (!consentSaved || primary == null || primary.provider() != provider || !primary.model().equals(model)) return null;
        ModelEntry entry = read(FALLBACK, AiTaskType.CONTENT_TEXT);
        return entry == null || entry.provider() == provider ? null : entry;
    }

    /** Selecting a blocked model is allowed so the UI can show why it cannot run yet. */
    public synchronized boolean select(AiTaskType task, ModelEntry entry) {
        SharedPreferences.Editor edit = preferences.edit();
        if (task == AiTaskType.CONTENT_TEXT && (entry == null || entry != selected(task))) {
            revision++;
            edit.remove(FALLBACK);
        }
        if (entry == null) return edit.remove(name(task)).commit();
        if (registry.find(entry.provider(), entry.model()) != entry || !entry.tasks.contains(task)) {
            throw new IllegalArgumentException("Model is not registered for this task");
        }
        return edit.putString(name(task), entry.provider().name() + "|" + entry.model()).commit();
    }

    private static String name(AiTaskType task) {
        return "task." + task.name();
    }
}
