package com.socialpilot.app.domain.report;
import org.junit.Test;
import static org.junit.Assert.*;
public class WeeklyReportControllerTest {
    static class Backend implements WeeklyReportController.Backend {
        WeeklyReportController.Completion callback; int calls,cancels;
        public void generate(WeeklyReportController.Selection s,WeeklyReportController.Completion c){calls++;callback=c;}
        public void cancel(){cancels++;}
    }
    private WeeklyReportController.Selection selection(String lang){return new WeeklyReportController.Selection("a",1,WeeklyReportTest.MONDAY,"Asia/Ho_Chi_Minh",lang);}
    @Test public void cancelAndLanguageChangeDropDelayedCompletion(){
        Backend backend=new Backend();var controller=new WeeklyReportController(backend,s->{});
        controller.select(selection("vi"));controller.generate();var old=backend.callback;
        controller.cancel();old.finish(null,"REPORT_FAILED");assertEquals(WeeklyReportController.Status.CANCELLED,controller.state().status());
        controller.generate();old=backend.callback;controller.select(selection("en"));old.finish(null,"REPORT_FAILED");
        assertEquals(WeeklyReportController.Status.IDLE,controller.state().status());assertEquals("en",controller.state().selection().language());
    }
    @Test public void missingDataDoesNotProduceAReportAndCloseDropsCompletion(){
        Backend backend=new Backend();var controller=new WeeklyReportController(backend,s->{});
        controller.select(selection("vi"));controller.generate();backend.callback.finish(null,"SOURCE_UNAVAILABLE");
        assertEquals(WeeklyReportController.Status.UNAVAILABLE,controller.state().status());assertNull(controller.state().report());
        controller.generate();var old=backend.callback;controller.close();old.finish(null,"REPORT_FAILED");
        assertEquals(WeeklyReportController.Status.LOADING,controller.state().status());
    }
    @Test public void invalidMondayAndUnknownZoneAreRejectedBeforeAdmission(){
        for(Object[] bad:new Object[][]{{WeeklyReportTest.MONDAY+1,"Asia/Ho_Chi_Minh"},{WeeklyReportTest.MONDAY,"Bogus/Zone"}}){
            try{new WeeklyReportController.Selection("a",1,(Long)bad[0],(String)bad[1],"vi");fail();}catch(IllegalArgumentException expected){}
        }
    }
}
