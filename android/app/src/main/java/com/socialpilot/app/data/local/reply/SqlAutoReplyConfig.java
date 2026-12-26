package com.socialpilot.app.data.local.reply;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.google.gson.Gson;
import com.socialpilot.app.domain.autoreply.AutoReplyPolicy;
import java.util.Objects;
import static com.socialpilot.app.data.local.feature.FeatureSql.*;

/** Opt-in configuration is independent of the canonical account's durable quota. */
public final class SqlAutoReplyConfig {
    public interface Authority { boolean current(AutoReplyPolicy.Config config); boolean reviewed(AutoReplyPolicy.Config config); }
    public static final String SCHEMA="CREATE TABLE auto_reply_configs(channelId TEXT NOT NULL,connectionRevision INTEGER NOT NULL,scope TEXT NOT NULL,version INTEGER NOT NULL,payload TEXT NOT NULL,PRIMARY KEY(channelId,connectionRevision))";
    private final SupportSQLiteDatabase db;private final Authority authority;private final Gson gson=new Gson();
    private final Object scopeLock;
    public SqlAutoReplyConfig(SupportSQLiteDatabase db,Authority authority){this(db,authority,db);}
    public SqlAutoReplyConfig(SupportSQLiteDatabase db,Authority authority,Object scopeLock){this.db=Objects.requireNonNull(db);this.authority=Objects.requireNonNull(authority);this.scopeLock=Objects.requireNonNull(scopeLock);}
    public Object scopeLock(){return scopeLock;}
    public boolean usesDatabase(SupportSQLiteDatabase connection){return connection==db;}
    public static void createCandidateSchema(SupportSQLiteDatabase db){db.execSQL(SCHEMA);}
    public AutoReplyPolicy.Config ensureDisabled(String channel,String scope,long revision){synchronized(scopeLock){return transaction(db,()-> {
        var current=read(channel,revision);if(current!=null){if(!current.scope.equals(scope))throw new Conflict();return current;}
        var disabled=AutoReplyPolicy.Config.disabled(channel,scope,revision);
        db.execSQL("INSERT INTO auto_reply_configs VALUES(?,?,?,?,?)",new Object[]{channel,revision,scope,1,gson.toJson(disabled)});return disabled;
    });}}
    public AutoReplyPolicy.Config read(String channel,long revision){String payload=text(db,"SELECT payload FROM auto_reply_configs WHERE channelId=? AND connectionRevision=?",channel,revision);return payload==null?null:gson.fromJson(payload,AutoReplyPolicy.Config.class);}
    public boolean save(AutoReplyPolicy.Config config,long expected){synchronized(scopeLock){try{return transaction(db,()-> {
        if(expected<1||expected==Long.MAX_VALUE||config.version!=expected+1||!authority.current(config)||config.enabled&&!authority.reviewed(config))throw new Conflict();
        if(update(db,"UPDATE auto_reply_configs SET version=?,payload=? WHERE channelId=? AND connectionRevision=? AND scope=? AND version=?",config.version,gson.toJson(config),config.channel,config.connectionRevision,config.scope,expected)!=1)throw new Conflict();return true;
    });}catch(Conflict conflict){return false;}}}
    public void deleteRetired(String channel,long revision){synchronized(scopeLock){transaction(db,()->{db.execSQL("DELETE FROM auto_reply_configs WHERE channelId=? AND connectionRevision<=?",new Object[]{channel,revision});return null;});}}
}
