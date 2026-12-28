package com.socialpilot.app.data.repository.goal;

import androidx.sqlite.db.SupportSQLiteDatabase;
import com.socialpilot.app.data.local.feature.FeatureSql;
import com.socialpilot.app.data.local.goal.SqlGoalStore;
import com.socialpilot.app.domain.goal.GoalRevisionEditor;
import java.util.concurrent.Executor;

/** Required producer/authority inputs; no baseline, identity, time or scope fallback. */
public final class GoalRuntimeFactory {
    private GoalRuntimeFactory() {}
    public record Inputs(FeatureSql.Guard guard,SqlGoalStore.References references,PersistedGoalReader.Producer producer,
            GoalProgressSubscription.Authority authority,GoalProgressSubscription.Updates updates,Executor io,Executor ui) {}
    public record Access(SqlGoalStore store,GoalRevisionEditor editor,Inputs inputs,String unavailable){
        public boolean available(){return store!=null;}
        public GoalProgressSubscription subscription(){
            if(!available())throw new IllegalStateException(unavailable);
            return new GoalProgressSubscription(new PersistedGoalReader(store,inputs.producer()),inputs.authority(),inputs.updates(),inputs.io(),inputs.ui());
        }
    }
    public static Access bind(SupportSQLiteDatabase db,Inputs in){
        if(db==null||in==null||in.guard()==null||in.references()==null||in.producer()==null||in.authority()==null
                ||in.updates()==null||in.io()==null||in.ui()==null)return new Access(null,null,null,"REQUIRED_PRODUCER_INPUT");
        if(db.getVersion()<13)return new Access(null,null,null,"GOAL_SCHEMA_NOT_RELEASED");
        try(var rows=db.query("SELECT goalId FROM goal_heads LIMIT 0")) { rows.getCount(); }
        catch(RuntimeException missing){return new Access(null,null,null,"GOAL_SCHEMA_UNAVAILABLE");}
        var store=new SqlGoalStore(db,in.guard(),in.references());
        return new Access(store,new GoalRevisionEditor(store),in,null);
    }
}
