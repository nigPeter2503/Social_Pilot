package com.socialpilot.app.feature;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.*;
import java.util.UUID;
import org.junit.*;

abstract class OfflinePageFixture {
    static final long START = 1796576400000L, WEEK = 604800000L;
    static final String ZONE = "Asia/Ho_Chi_Minh", PAGE = "qa-page";
    final String name = "offline-" + UUID.randomUUID();
    AppDatabase room;
    SupportSQLiteDatabase db;
    boolean allowed = true;

    void connect() {
        if (room != null) room.close();
        room = AppDatabase.open(InstrumentationRegistry.getInstrumentation().getTargetContext(), name);
        db = room.getOpenHelper().getWritableDatabase();
        Assert.assertEquals(14, db.getVersion());
    }

    @Before public void seedPage() {
        connect();
        var page = new ChannelEntity();
        page.channelId = page.externalAccountId = PAGE;
        page.platform = "FACEBOOK";
        page.accountType = "PAGE";
        page.connectionRevision = 2;
        room.channels().save(page);
        db.execSQL("INSERT INTO metric_definitions VALUES('follower','{}')");
    }

    void seed(String id, long at, long count) {
        db.execSQL("INSERT INTO snapshots VALUES(?,?,2,'MO_PHONG','CHANNEL',?,?,'{}')",
                new Object[]{id, PAGE, PAGE, "collection-" + id});
        db.execSQL("INSERT INTO metric_samples VALUES(?,'follower','NONE',?,?)",
                new Object[]{id, at, Long.toString(count)});
    }

    @After public void cleanup() {
        if (room != null) room.close();
        InstrumentationRegistry.getInstrumentation().getTargetContext().deleteDatabase(name);
    }
}
