package com.socialpilot.app.data.report;
import com.socialpilot.app.data.ai.AiGateway;
import com.socialpilot.app.data.local.report.SqlReportStore;
import com.socialpilot.app.domain.report.*;
import com.socialpilot.app.testing.RecordingBudget;
import com.socialpilot.app.domain.contract.analytics.DashboardQuery.ChannelScope;
import com.socialpilot.app.domain.contract.social.*;
import java.math.BigDecimal;import java.util.*;
import org.junit.Test;import static org.junit.Assert.*;
public class WeeklyReportBackendTest {
    private final Deque<Runnable> io=new ArrayDeque<>();private final List<String> errors=new ArrayList<>();
    private final WeeklySource source=source();
    private WeeklySource source(){var scope=new WeeklyLeafIdentity.Scope("scope",new ChannelScope(Platform.FACEBOOK,"a",1),AccountType.PAGE,"owner");
        var q=new WeeklySource.Query("report","request","scope","a",1,"vi",1796576400000L,"Asia/Ho_Chi_Minh");
        var metric=new WeeklySource.Metric("likes","likes","v1","COUNT",WeeklySource.Kind.LEVEL,null,null);
        var leaf=new WeeklyLeafIdentity("qa",scope,"s1","collection","POST","local","native","likes","v1","COUNT",WeeklySource.Kind.LEVEL);
        return WeeklySource.freeze(q,scope,List.of(metric),List.of(new WeeklySource.Reading(leaf,metric,BigDecimal.TEN,q.start+1,q.start+1,q.start+1,q.start+2,false,true)));}
    class Access implements WeeklyReportAccess {
        int loads,admissions,cancels,completes;boolean fresh=true,failComplete;
        public WeeklySource load(WeeklyReportController.Selection selection){loads++;return source;}
        public boolean matches(WeeklySource source){return true;}
        public SqlReportStore.Ticket admit(WeeklySource source){admissions++;return new SqlReportStore.Ticket("report",1,1,"scope",1,source.key(),WeeklySourceManifest.hash(source),fresh);}
        public boolean complete(SqlReportStore.Ticket ticket,WeeklyReportEnvelope report){completes++;if(failComplete)throw new IllegalStateException("synthetic storage failure");return true;}
        public void cancel(SqlReportStore.Ticket ticket){cancels++;}
        public History history(WeeklyReportController.Selection selection){return new History(false,List.of());}
    }
    private WeeklyReportBackend backend(Access access){var gateway=new AiGateway(task->null,new EnumMap<com.socialpilot.app.domain.contract.ai.AiRequest.Provider,com.socialpilot.app.domain.contract.AiProvider>(com.socialpilot.app.domain.contract.ai.AiRequest.Provider.class),key->false,new RecordingBudget(),Runnable::run,()->source.query.end,(channel,revision)->true);
        return new WeeklyReportBackend(gateway,access,io::addLast,Runnable::run);}
    @Test public void storageFailureAfterValidatedGenerationCancelsThePendingRevision(){
        var access=new Access();access.failComplete=true;
        var entry=new com.socialpilot.app.domain.contract.ai.ModelEntry(new com.socialpilot.app.domain.contract.ai.ModelCapabilities(com.socialpilot.app.domain.contract.ai.AiRequest.Provider.OPENAI,"MO_PHONG",com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.SUPPORTED,com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.SUPPORTED,com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.UNSUPPORTED,com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.SUPPORTED,512),java.util.EnumSet.of(com.socialpilot.app.domain.contract.ai.AiTaskType.ANALYTICS_REPORT),com.socialpilot.app.domain.contract.ai.ModelEntry.Verification.VERIFIED,new com.socialpilot.app.domain.contract.ai.PriceSheet(java.util.Currency.getInstance("USD"),java.math.BigDecimal.ONE,java.math.BigDecimal.ZERO,java.math.BigDecimal.ONE,"fixture","MO_PHONG","2026-12-18T00:00:00Z"),"fixture");
        Map<com.socialpilot.app.domain.contract.ai.AiRequest.Provider,com.socialpilot.app.domain.contract.AiProvider> providers=new EnumMap<>(com.socialpilot.app.domain.contract.ai.AiRequest.Provider.class);
        providers.put(com.socialpilot.app.domain.contract.ai.AiRequest.Provider.OPENAI,(request,listener)->new com.socialpilot.app.domain.contract.AiProvider.Attempt(){public void cancel(){}public void run(){assertTrue(listener.mayDispatch());listener.onEvent(com.socialpilot.app.domain.contract.ai.AiEvent.text(request,1,com.socialpilot.app.domain.report.WeeklyReportTest.output(source)));listener.onEvent(com.socialpilot.app.domain.contract.ai.AiEvent.terminal(request,2,com.socialpilot.app.domain.contract.ai.AiEvent.Type.COMPLETED,null,com.socialpilot.app.domain.contract.ai.AiUsage.MISSING,false,true));}});
        var gateway=new AiGateway(task->entry,providers,key->true,new RecordingBudget(),Runnable::run,()->source.query.end,(channel,revision)->true);
        var backend=new WeeklyReportBackend(gateway,access,io::addLast,Runnable::run);backend.generate(selection(),(report,error)->errors.add(error));drain();assertEquals(List.of("STORAGE_UNAVAILABLE"),errors);assertEquals(1,access.cancels);
    }
    private WeeklyReportController.Selection selection(){return new WeeklyReportController.Selection("a",1,source.query.start,source.query.zone,"vi");}
    private void drain(){while(!io.isEmpty())io.removeFirst().run();}
    @Test public void cancellationBeforeQueuedStartDoesNotLoadOrAdmit(){var access=new Access();var backend=backend(access);
        backend.generate(selection(),(report,error)->errors.add(error));backend.cancel();drain();assertEquals(0,access.loads);assertEquals(0,access.admissions);assertTrue(errors.isEmpty());}
    @Test public void noModelCancelsAdmittedRevisionAndCannotPublish(){var access=new Access();var backend=backend(access);
        backend.generate(selection(),(report,error)->errors.add(error));drain();assertEquals(List.of("NO_MODEL_SELECTED"),errors);assertEquals(1,access.cancels);assertEquals(0,access.completes);}
    @Test public void cancelAfterAdmissionDropsQueuedFinishAndLogicalReplayDoesNotAdmitAgain(){var access=new Access();var backend=backend(access);
        backend.generate(selection(),(report,error)->errors.add(error));io.removeFirst().run();backend.cancel();drain();assertTrue(errors.isEmpty());assertEquals(1,access.cancels);assertEquals(0,access.completes);
        access.fresh=false;backend.generate(selection(),(report,error)->errors.add(error));drain();assertEquals(List.of("REQUEST_ALREADY_EXISTS"),errors);assertEquals(0,access.completes);}
}
