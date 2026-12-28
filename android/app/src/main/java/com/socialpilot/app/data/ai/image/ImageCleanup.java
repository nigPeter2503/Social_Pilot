package com.socialpilot.app.data.ai.image;

import com.socialpilot.app.data.local.AppDatabase;
import java.util.HashSet;
import java.util.Set;

/** Deletes image files that no version and no saved agent session can show any more. */
public final class ImageCleanup {
    private ImageCleanup() {}

    /**
     * Run off the main thread, once after the store was opened. Reading and deleting share one write
     * transaction, so an image cannot move from a session to a version between the two steps.
     */
    public static int run(AppDatabase database, ImageStore images) {
        return database.runInTransaction(() -> {
            Set<String> used = new HashSet<>(database.editor().imageReferences());
            // The raw text also protects sessions this version can no longer decode.
            for (String checkpoint : database.agentDao().payloads()) used.addAll(ImageStore.references(checkpoint));
            return images.cleanup(used);
        });
    }
}
