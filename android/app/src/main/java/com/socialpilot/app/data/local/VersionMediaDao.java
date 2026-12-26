package com.socialpilot.app.data.local;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

@Dao
public interface VersionMediaDao {
    @Query("SELECT * FROM version_media WHERE versionId = :versionId LIMIT 1")
    VersionMediaEntity find(String versionId);

    @Insert void insert(VersionMediaEntity media);
}
