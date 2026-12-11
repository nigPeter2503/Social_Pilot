package com.socialpilot.app.core;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class Sp046FacebookPlanTest {
    @Test public void exactOrderHasOneOwnerAndThreeRequestsPerMetric() {
        assertEquals(List.of("O1","VR","VC","VS","T1R","T1C","T1S","T2R","T2C","T2S"), Sp046FacebookPlan.PHASES);
        Map<String,Integer> counts = new HashMap<>();
        for (String phase : Sp046FacebookPlan.PHASES) {
            String url = Sp046FacebookPlan.url(phase); Integer count = counts.get(url); counts.put(url, count == null ? 1 : count + 1);
        }
        assertEquals(4, counts.size());
        assertEquals(Integer.valueOf(1), counts.get("https://graph.facebook.com/v27.0/1427548503779474_122109617565532657?fields=id%2Cfrom%7Bid%7D"));
        assertEquals(Integer.valueOf(3), counts.get("https://graph.facebook.com/v27.0/1427548503779474_122109617565532657/reactions?summary=true&limit=1"));
        assertEquals(Integer.valueOf(3), counts.get("https://graph.facebook.com/v27.0/1427548503779474_122109617565532657/comments?summary=true&filter=toplevel&limit=1"));
        assertEquals(Integer.valueOf(3), counts.get("https://graph.facebook.com/v27.0/1427548503779474_122109617565532657?fields=id%2Cshares"));
    }
    @Test public void unknownPhasesAndUnapprovedEndpointsCannotBeSelected() {
        for (String phase : List.of("T3R", "F1", "STREAM", "T1I", "reactions", "", "VR?after=x"))
            assertThrows(IllegalArgumentException.class, () -> Sp046FacebookPlan.url(phase));
        assertThrows(IllegalArgumentException.class, () -> Sp046FacebookPlan.query("O1"));
    }
}
