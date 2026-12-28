package com.socialpilot.app.ui;

import static org.junit.Assert.*;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.socialpilot.app.SocialPilotApplication;
import com.socialpilot.app.data.local.BriefEntity;
import com.socialpilot.app.data.local.BriefDao.BriefListItem;
import java.util.*;
import org.junit.Test;

/** Renderer regression: 300 saved items never inflate more than one page of cards. */
public final class BriefPagingDeviceTest {
    @Test public void boundedPagesReachOldestBriefAfterAnUpdate() throws Exception {
        try(var screen=ActivityScenario.<MainActivity>launch(MainActivity.class)) {
            var rows=new ArrayList<BriefListItem>();
            for(int i=299;i>=0;i--){
                var row=new BriefListItem();
                row.brief=new BriefEntity("paging-"+i,null,"Topic "+i,"Goal","Audience","Tone","vi",i,i);
                row.sources=List.of();row.targets=List.of();rows.add(row);
            }
            screen.onActivity(a->{
                try {
                    var render=MainActivity.class.getDeclaredMethod("renderBriefs",List.class);render.setAccessible(true);render.invoke(a,rows);
                    var cards=MainActivity.class.getDeclaredField("draftCards");cards.setAccessible(true);
                    assertEquals(20,((Map<?,?>)cards.get(a)).size());
                    for(int page=0;page<14;page++) {
                        a.findViewById(android.R.id.content).findViewWithTag("briefNextPage").performClick();
                        assertEquals(20,((Map<?,?>)cards.get(a)).size());
                    }
                    assertTrue(((Map<?,?>)cards.get(a)).containsKey("paging-0"));
                    assertFalse(a.findViewById(android.R.id.content).findViewWithTag("briefNextPage").isEnabled());
                    rows.get(0).brief.topic="Updated";
                    render.invoke(a,rows);
                    assertEquals(20,((Map<?,?>)cards.get(a)).size());
                    assertTrue(((Map<?,?>)cards.get(a)).containsKey("paging-0"));
                    a.findViewById(android.R.id.content).findViewWithTag("briefPreviousPage").performClick();
                    assertFalse(((Map<?,?>)cards.get(a)).containsKey("paging-0"));
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
            });
        }
    }
}
