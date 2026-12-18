package com.socialpilot.app.domain.report;
import java.text.SimpleDateFormat;import java.util.*;
/** Last completed Monday-based week, independent of the device locale's first day of week. */
public final class WeeklyReportDateDefaults {
 private WeeklyReportDateDefaults(){}
 public static String previousWeekMonday(long now,String zone){
  TimeZone tz=TimeZone.getTimeZone(zone);Calendar day=Calendar.getInstance(tz,Locale.ROOT);day.setTimeInMillis(now);
  int daysSinceMonday=(day.get(Calendar.DAY_OF_WEEK)+5)%7;day.add(Calendar.DAY_OF_MONTH,-daysSinceMonday-7);
  SimpleDateFormat iso=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);iso.setTimeZone(tz);return iso.format(day.getTime());
 }
}
