package com.socialpilot.app.data.ai.pipeline;

import androidx.room.Database;
import androidx.room.RoomDatabase;

/** Isolated QA binding. The shared database version is unchanged. */
@Database(entities = {AgentDao.Session.class, AgentDao.Step.class, AgentDao.Content.class, AgentDao.Retirement.class},
        version = 1, exportSchema = false)
public abstract class AgentTestDatabase extends RoomDatabase implements AgentDao.Schema {
    @Override public abstract AgentDao agentDao();
}
