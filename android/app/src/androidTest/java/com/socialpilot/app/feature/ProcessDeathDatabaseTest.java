package com.socialpilot.app.feature;
import android.content.Context;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.sqlite.db.*;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;
import org.junit.*;
import java.util.UUID;

/** Isolated file-backed candidate schema, not a production Room migration. */
public abstract class ProcessDeathDatabaseTest {
    protected SupportSQLiteDatabase db;
    private SupportSQLiteOpenHelper helper;
    private String name;
    private final java.util.List<SupportSQLiteOpenHelper> additional=new java.util.ArrayList<>();
    protected abstract void featureSchema(SupportSQLiteDatabase db);
    protected String phase;
    @Before public void open(){
        var args=InstrumentationRegistry.getArguments();phase=args.getString("phase");
        org.junit.Assume.assumeTrue("Explicit two-process runner only", "seed".equals(phase)||"recover".equals(phase));
        String run=args.getString("runId");org.junit.Assert.assertTrue(run!=null&&run.matches("[a-zA-Z0-9-]{1,80}"));
        var ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();org.junit.Assert.assertTrue(ctx.getPackageName().contains(".qa."));
        name="process-death-"+run+".db";
        if("seed".equals(phase))org.junit.Assert.assertFalse(ctx.getDatabasePath(name).exists());
        else org.junit.Assert.assertTrue("Recover needs persisted seed DB",ctx.getDatabasePath(name).exists());
        connect();
        if("recover".equals(phase)){
            try(var row=db.query("SELECT pid FROM qa_seed")){org.junit.Assert.assertTrue(row.moveToFirst());org.junit.Assert.assertNotEquals("A new process is required",row.getInt(0),android.os.Process.myPid());}
        }
    }
    protected boolean seed(){return "seed".equals(phase);}
    protected void receipt(){
        if(seed()){db.execSQL("CREATE TABLE qa_seed(pid INTEGER NOT NULL)");db.execSQL("INSERT INTO qa_seed VALUES(?)",new Object[]{android.os.Process.myPid()});}
        var bundle=new android.os.Bundle();bundle.putString("qaPhase",phase);bundle.putString("qaPid",String.valueOf(android.os.Process.myPid()));
        bundle.putString("qaSeedPid",String.valueOf(com.socialpilot.app.data.local.feature.FeatureSql.number(db,"SELECT pid FROM qa_seed")));
        InstrumentationRegistry.getInstrumentation().sendStatus(2,bundle);
    }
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
    @After public void close(){for(var other:additional)other.close();if(helper!=null)helper.close();}
}
