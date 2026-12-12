package com.socialpilot.app.data.repository.metrics;

import com.socialpilot.app.data.remote.social.*;
import com.socialpilot.app.domain.contract.social.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PostVerificationJournalTest {
    private final PostVerificationJournal journal = new PostVerificationJournal(null);
    private PostRequest request(String collection) {
        return new PostRequest(FollowerRequest.Account.INSTAGRAM_PROFESSIONAL, "channel-A", 7,
                "999000000000001", "media-A", "v27.0", collection, PostRequest.Query.IG_REACH, null);
    }
    private PublishedPostMetricBindings.Evidence evidence() {
        ChannelCapability available = new ChannelCapability(SocialOperation.READ_POST_METRICS,
                CapabilityAvailability.AVAILABLE,"MO_PHONG","2026-12-09T00:00:00Z");
        return new PublishedPostMetricBindings.Evidence(request("probe-only"),"local-A","owner-A",
                PublishedPostMetricBindings.MediaType.IMAGE,"decision-A",
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",null,null,available,
                Collections.singletonMap(PostResult.Metric.REACH_COUNT,available));
    }
    @Test public void restoreRetainsOriginalIdentityWithoutSnapshotOrCollection() {
        String serialized=journal.append("[]",evidence());
        var restored=journal.find(serialized,request("T2"));
        assertNotNull(restored); assertNull(restored.verifiedGrant); assertNull(restored.priorDecision);
        assertEquals(evidence().grantIdentity,restored.grantIdentity);
        assertEquals("local-A",restored.localPostId); assertEquals("owner-A",restored.ownershipEvidenceRef);
        assertEquals("decision-A",restored.decisionRef); assertEquals(PublishedPostMetricBindings.MediaType.IMAGE,restored.mediaType);
        for(String forbidden:Arrays.asList("probe-only","collectionId","verifiedGrant","accessToken","tokenReference"))
            assertFalse(forbidden,serialized.contains(forbidden));
    }
    @Test public void replacementRetainsExactlyOneTargetRecord() {
        String first=journal.append("[]",evidence());
        assertEquals(first,journal.append(first,evidence()));
        assertNotNull(journal.find(first,request("other-label")));
    }
    @Test(expected=RuntimeException.class) public void duplicateTargetFailsClosed() {
        String value=journal.append("[]",evidence());
        journal.find(value.substring(0,value.length()-1)+","+value.substring(1),request("T2"));
    }
    @Test(expected=RuntimeException.class) public void missingIdentityNeverRePins() {
        journal.find(journal.append("[]",evidence()).replace(evidence().grantIdentity,""),request("T2"));
    }
    @Test(expected=RuntimeException.class) public void changedDefinitionCannotUseOldProof() {
        journal.find(journal.append("[]",evidence()).replace("LIFETIME","ROLLING_12_MONTHS"),request("T2"));
    }
    @Test(expected=RuntimeException.class) public void unknownRecordVersionIsRejected() {
        journal.find(journal.append("[]",evidence()).replace("\"formatVersion\":1","\"formatVersion\":2"),request("T2"));
    }
}
