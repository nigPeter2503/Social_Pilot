package com.socialpilot.app.data.local.commentsync;

import androidx.room.*;
import java.util.List;
import com.socialpilot.app.data.local.commentsync.CommentTables.*;

@Dao
public interface CommentSyncDao {
    @Query("SELECT p.payload FROM published_posts p JOIN channels c ON c.channelId=p.channelId "
            + "WHERE c.status='CONNECTED' AND c.platform IN ('FACEBOOK','INSTAGRAM') ORDER BY p.id")
    List<String> inboxPostPayloads();
    // Read-only discovery: no schema/version change. Retired connections never enter the inbox.
    @Query("SELECT q.fingerprint FROM comment_queries q JOIN channels c ON c.channelId=q.channelId"
            + " WHERE c.connectionRevision=q.revision AND c.status!='DISCONNECTED'"
            + " AND c.platform IN ('FACEBOOK','INSTAGRAM') ORDER BY q.fingerprint")
    List<String> inboxFingerprints();
    @Query("SELECT payload FROM published_posts WHERE channelId=:channel AND externalPostId=:external")
    String post(String channel, String external);
    @Query("SELECT payload FROM published_posts WHERE id=:id")
    String post(String id);
    @Insert void insert(Post post);
    @Update int update(Post post);

    @Query("SELECT * FROM comments WHERE platform=:platform AND channelId=:channel AND commentId=:id")
    Comment comment(String platform, String channel, String id);
    @Upsert void save(Comment comment);

    @Query("UPDATE comments SET handled=:handled WHERE platform=:platform AND channelId=:channel "
            + "AND revision=:revision AND commentId=:id AND localPostId=:post "
            + "AND EXISTS(SELECT 1 FROM channels c WHERE c.channelId=:channel AND c.platform=:platform "
            + "AND c.connectionRevision=:revision AND c.status='CONNECTED') "
            + "AND EXISTS(SELECT 1 FROM comment_membership m JOIN comment_queries q ON q.fingerprint=m.fingerprint "
            + "WHERE m.commentId=:id AND q.fingerprint=:query AND q.channelId=:channel "
            + "AND q.revision=:revision AND q.localPostId=:post)")
    int markHandled(String platform,String channel,long revision,String id,String post,String query,boolean handled);

    @Insert(onConflict = OnConflictStrategy.IGNORE) void remember(QueryState query);
    @Query("SELECT definition FROM comment_queries WHERE fingerprint=:fingerprint")
    String definition(String fingerprint);
    @Query("SELECT checkpoint FROM comment_queries WHERE fingerprint=:fingerprint")
    String checkpoint(String fingerprint);
    @Query("UPDATE comment_queries SET checkpoint=:checkpoint WHERE fingerprint=:fingerprint")
    int checkpoint(String fingerprint, String checkpoint);
    @Query("SELECT attempt FROM comment_queries WHERE fingerprint=:fingerprint")
    String attempt(String fingerprint);
    @Query("UPDATE comment_queries SET attempt=:attempt, rateLimitedUntil=:until WHERE fingerprint=:fingerprint")
    int attempt(String fingerprint, String attempt, Long until);
    @Query("SELECT MAX(rateLimitedUntil) FROM comment_queries WHERE channelId=:channel AND revision=:revision AND rateLimitedUntil>:now")
    Long embargo(String channel, long revision, long now);
    @Insert(onConflict = OnConflictStrategy.IGNORE) void include(Membership membership);

    @Query("SELECT c.payload FROM comment_membership m JOIN comment_queries q ON q.fingerprint=m.fingerprint"
            + " JOIN comments c ON c.localPostId=q.localPostId AND c.channelId=q.channelId AND c.revision=q.revision"
            + " AND c.commentId=m.commentId WHERE q.fingerprint=:fingerprint AND (:handled IS NULL OR c.handled=:handled)"
            + " AND (:since IS NULL OR c.createdAt IS NULL OR c.createdAt>=:since)")
    List<String> comments(String fingerprint, Boolean handled, Long since);
    @Query("SELECT fingerprint FROM comment_queries WHERE channelId=:channel AND revision=:revision")
    List<String> fingerprints(String channel, long revision);
    @Query("DELETE FROM comment_queries WHERE channelId=:channel AND revision=:revision")
    void deleteQueries(String channel, long revision);
    @Query("DELETE FROM comments WHERE channelId=:channel AND revision=:revision")
    void deleteComments(String channel, long revision);
}
