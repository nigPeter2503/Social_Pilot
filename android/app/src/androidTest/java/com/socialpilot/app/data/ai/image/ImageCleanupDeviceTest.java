package com.socialpilot.app.data.ai.image;

import static org.junit.Assert.*;

import android.content.Context;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.socialpilot.app.data.ai.pipeline.AgentDao;
import com.socialpilot.app.data.local.AppDatabase;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefTargetEntity;
import com.socialpilot.app.domain.editor.ContentVersion;
import java.io.File;
import java.util.Collections;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** The images left by an earlier process, against the real tables that may still point to them. */
@RunWith(AndroidJUnit4.class)
public final class ImageCleanupDeviceTest {
    private AppDatabase database;
    private File directory;
    private ImageStore earlier;

    @Before public void setUp() {
        Context context = ApplicationProvider.getApplicationContext();
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase.class).build();
        directory = new File(context.getCacheDir(), "sp032-cleanup-" + UUID.randomUUID());
        earlier = new ImageStore(directory);
    }

    @After public void tearDown() {
        database.close();
        File[] files = directory.listFiles();
        if (files != null) for (File file : files) file.delete();
        directory.delete();
    }

    @Test public void onlyImagesNothingCanShowAreRemoved() throws Exception {
        String current = image(), old = image(), pending = image(), deleted = image(), orphan = image();
        database.briefs().insert(new BriefEntity("brief", null, "Topic", "Goal", "Audience", "Tone", "vi", 1, 1),
                Collections.emptyList(), Collections.singletonList(new BriefTargetEntity("brief", "fb", "FACEBOOK")));
        database.editor().saveVersion(new ContentVersion("v1", "brief", "fb", null, "Cũ", old, 2), null, 1);
        database.editor().saveVersion(new ContentVersion("v2", "brief", "fb", "v1", "Mới", current, 3), "v1", 1);
        session("unfinished", "{\"format\":99,\"image\":{\"ref\":\"" + pending + "\"}}");
        session("deleted", "{\"image\":{\"ref\":\"" + deleted + "\"}}");
        session("deleted", null);

        ImageStore reopened = new ImageStore(directory);
        String fresh = reopened.save(new byte[] {1}).ref;
        assertEquals(2, ImageCleanup.run(database, reopened));

        assertNotNull(reopened.file(current));
        assertNotNull("An older version can still be restored", reopened.file(old));
        assertNotNull("An unfinished session still hands this image to the editor", reopened.file(pending));
        assertNotNull("This process has not linked its new image yet", reopened.file(fresh));
        assertNull(reopened.file(deleted));
        assertNull(reopened.file(orphan));
        assertEquals(0, ImageCleanup.run(database, reopened));
    }

    @Test public void nothingIsRemovedWhenTheUsedImagesCannotBeRead() throws Exception {
        String kept = image();
        database.getOpenHelper().getWritableDatabase().execSQL("DROP TABLE agent_sessions");
        ImageStore reopened = new ImageStore(directory);
        assertThrows(RuntimeException.class, () -> ImageCleanup.run(database, reopened));
        assertNotNull(reopened.file(kept));
    }

    private String image() throws Exception {
        return earlier.save(new byte[] {1, 2, 3}).ref;
    }

    private void session(String id, String payload) {
        AgentDao.Session row = new AgentDao.Session();
        row.sessionId = id;
        row.briefId = "brief";
        row.payload = payload;
        database.agentDao().put(row);
    }
}
