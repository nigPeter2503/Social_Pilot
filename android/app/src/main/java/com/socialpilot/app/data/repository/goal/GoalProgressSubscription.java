package com.socialpilot.app.data.repository.goal;

import com.socialpilot.app.domain.contract.Cancelable;
import com.socialpilot.app.domain.goal.GoalReadEnvelope;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** IO prepare/calculate/deliver, then guarded UI emission. Views never calculate progress. */
public final class GoalProgressSubscription implements Cancelable {
    public record Current(String scope,long connectionRevision,long now) {}
    public interface Authority { Current current(); }
    /** Observe committed source/goal/lifecycle changes; invalidation must notify before reuse. */
    public interface Updates { Cancelable observe(Runnable refresh); }
    private final PersistedGoalReader reader;
    private final Authority authority;
    private final Updates updates;
    private final Executor io,ui;
    private long epoch,generation;
    private Consumer<GoalReadEnvelope.Result> observer;
    private Cancelable upstream;

    public GoalProgressSubscription(PersistedGoalReader reader,Authority authority,Updates updates,Executor io,Executor ui){
        this.reader=Objects.requireNonNull(reader);this.authority=Objects.requireNonNull(authority);
        this.updates=Objects.requireNonNull(updates);this.io=Objects.requireNonNull(io);this.ui=Objects.requireNonNull(ui);
    }
    public void observeProgress(String goalId,Consumer<GoalReadEnvelope.Result> changed){
        Objects.requireNonNull(goalId);Objects.requireNonNull(changed);cancel();
        final long selected;
        synchronized(this){observer=changed;selected=++epoch;reader.select(goalId);}
        Cancelable subscription=updates.observe(()->refresh(selected));
        boolean keep;
        synchronized(this){keep=selected==epoch&&observer!=null;if(keep)upstream=subscription;}
        if(!keep)subscription.cancel();else refresh(selected);
    }
    public void refresh(){final long selected;synchronized(this){selected=epoch;}refresh(selected);}
    private void refresh(long selected){
        final long request;
        synchronized(this){if(selected!=epoch||observer==null)return;request=++generation;}
        emit(selected,request,new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.NO_PROGRESS));
        io.execute(()->{
            synchronized(this){if(selected!=epoch||request!=generation||observer==null)return;}
            try{
                var prepared=reader.prepare();
                var current=authority.current();
                if(prepared==null||current==null){emit(selected,request,new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.MISSING_METADATA));return;}
                var calculation=reader.calculate(prepared,current.scope(),current.connectionRevision(),current.now());
                synchronized(this){
                    if(selected!=epoch||request!=generation||observer==null)return;
                    if(reader.deliver(prepared,calculation))emit(selected,request,calculation.result());
                }
            }catch(RuntimeException unavailable){emit(selected,request,new GoalReadEnvelope.Result(null,GoalReadEnvelope.Unavailable.MISSING_METADATA));}
        });
    }
    private void emit(long selected,long request,GoalReadEnvelope.Result result){
        ui.execute(()->{synchronized(this){if(selected==epoch&&request==generation&&observer!=null)observer.accept(result);}});
    }
    @Override public void cancel(){
        Cancelable previous;
        synchronized(this){++epoch;++generation;observer=null;previous=upstream;upstream=null;reader.cancel();}
        if(previous!=null)previous.cancel();
    }
}
