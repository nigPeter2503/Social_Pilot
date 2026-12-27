package com.socialpilot.app.data.local.reply;

import static org.junit.Assert.*;
import org.junit.Test;
import com.socialpilot.app.domain.contract.social.*;
import com.socialpilot.app.domain.autoreply.QuotaProtocol;
import java.time.Instant;

public class ReplyStoresTest {
    @Test public void ownerAndTrustedDayRequired() {
        var a = new QuotaProtocol.Owner("qa",Platform.FACEBOOK,AccountType.PAGE,"a","Asia/Ho_Chi_Minh");
        Instant t = Instant.parse("2026-12-20T17:00:00Z");
        assertEquals("2026-12-21", ReplyStores.bucket(a,a,t,true).localDate());
        assertEquals("2026-12-20", ReplyStores.bucket(a,a,t.minusSeconds(1),true).localDate());
        assertNull(ReplyStores.bucket(a,a,null,true));
        assertNull(ReplyStores.bucket(a,a,t,false));
        assertNull(ReplyStores.bucket(a,null,t,true));
    }
}
