package com.socialpilot.app.data.ai.pipeline;

import androidx.room.Database;
import androidx.room.RoomDatabase;

/** Isolated QA binding. The shared database version is unchanged. */
@Database(entities = {AgentDao.Session.class, AgentDao.Step.class, AgentDao.Content.class, AgentDao.Retirement.class},
        version = 1, exportSchema = false)
public abstract class AgentTestDatabase extends RoomDatabase implements AgentDao.Schema {
    /** Revisions listed here replace the default of treating every connection as live. */
    public final java.util.Map<String, Long> live = new java.util.concurrent.ConcurrentHashMap<>();

    @Override public abstract AgentDao agentDao();

    @Override public boolean ownsAgentRevision(String channelId, long revision) {
        Long current = live.get(channelId);
        return current == null || current == revision;
    }
}
