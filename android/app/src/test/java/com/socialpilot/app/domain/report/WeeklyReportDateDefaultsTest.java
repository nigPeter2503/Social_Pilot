package com.socialpilot.app.domain.report;
import java.time.Instant;import java.util.Locale;import org.junit.Test;import static org.junit.Assert.*;
public class WeeklyReportDateDefaultsTest {
 private String week(String now,String zone){return WeeklyReportDateDefaults.previousWeekMonday(Instant.parse(now).toEpochMilli(),zone);}
 @Test public void sundayNeverSelectsTheOngoingWeekInUSOrVietnameseLocale(){Locale original=Locale.getDefault();try{for(Locale l:new Locale[]{Locale.US,Locale.forLanguageTag("vi-VN")}){Locale.setDefault(l);assertEquals("2026-12-07",week("2026-12-20T05:00:00Z","Asia/Ho_Chi_Minh"));}}finally{Locale.setDefault(original);}}
 @Test public void mondayAndFridayChooseLastCompletedWeek(){assertEquals("2026-12-14",week("2026-12-21T05:00:00Z","Asia/Ho_Chi_Minh"));assertEquals("2026-12-07",week("2026-12-18T05:00:00Z","Asia/Ho_Chi_Minh"));}
 @Test public void calendarDaysRemainCorrectAcrossDstBoundary(){assertEquals("2026-03-16",week("2026-03-29T10:00:00Z","Europe/Berlin"));assertEquals("2026-03-23",week("2026-03-30T10:00:00Z","Europe/Berlin"));}
}
