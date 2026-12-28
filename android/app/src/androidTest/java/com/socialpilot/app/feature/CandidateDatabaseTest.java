package com.socialpilot.app.feature;
import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.sqlite.db.*;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;
import org.junit.*;
import java.util.UUID;

/** Isolated file-backed candidate schema, not a production Room migration. */
public abstract class CandidateDatabaseTest {
    protected SupportSQLiteDatabase db;
    private SupportSQLiteOpenHelper helper;
    private String name;
    private final java.util.List<SupportSQLiteOpenHelper> additional=new java.util.ArrayList<>();
    protected abstract void featureSchema(SupportSQLiteDatabase db);
    @Before public void open(){name="candidate-"+UUID.randomUUID()+".db";connect();}
    protected void reopen(){helper.close();connect();}
    private void connect(){Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        helper=new FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(new SupportSQLiteOpenHelper.Callback(1){
            public void onConfigure(SupportSQLiteDatabase db){db.setForeignKeyConstraintsEnabled(true);}
            public void onCreate(SupportSQLiteDatabase db){
                db.execSQL("CREATE TABLE channels(channelId TEXT NOT NULL PRIMARY KEY)");
                db.execSQL("INSERT INTO channels VALUES('a'),('b')");
                db.execSQL("CREATE TABLE metric_samples(snapshotId TEXT NOT NULL,definitionId TEXT NOT NULL,periodKey TEXT NOT NULL,PRIMARY KEY(snapshotId,definitionId,periodKey))");
                db.execSQL("INSERT INTO metric_samples VALUES('s1','raw','period'),('s2','raw','period')");
                db.execSQL("CREATE TABLE metric_collection_attempts(source TEXT NOT NULL,channelId TEXT NOT NULL,subjectType TEXT NOT NULL,subjectId TEXT NOT NULL,collectionId TEXT NOT NULL,attemptId TEXT NOT NULL,connectionRevision INTEGER NOT NULL,PRIMARY KEY(source,channelId,subjectType,subjectId,collectionId,attemptId))");
                db.execSQL("INSERT INTO metric_collection_attempts VALUES('MO_PHONG','a','POST','native','collection','raw-attempt',1)");
                featureSchema(db);
            }
            public void onUpgrade(SupportSQLiteDatabase db,int oldVersion,int newVersion){throw new IllegalStateException("candidate only");}
        }).build());db=helper.getWritableDatabase();
    }
    protected SupportSQLiteDatabase additionalConnection(){
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        var other=new FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(context).name(name).callback(new SupportSQLiteOpenHelper.Callback(1){
            public void onConfigure(SupportSQLiteDatabase db){db.setForeignKeyConstraintsEnabled(true);}
            public void onCreate(SupportSQLiteDatabase db){throw new IllegalStateException("already exists");}
            public void onUpgrade(SupportSQLiteDatabase db,int oldVersion,int newVersion){throw new IllegalStateException("candidate");}
        }).build());additional.add(other);return other.getWritableDatabase();
    }
    @After public void close(){for(var other:additional)other.close();if(helper!=null)helper.close();if(name!=null)InstrumentationRegistry.getInstrumentation().getTargetContext().deleteDatabase(name);}
}
