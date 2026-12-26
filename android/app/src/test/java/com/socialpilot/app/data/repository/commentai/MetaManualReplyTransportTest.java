package com.socialpilot.app.data.repository.commentai;

import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.domain.commentai.CommentContext;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Test;
import static org.junit.Assert.*;

public class MetaManualReplyTransportTest {
    private CommentContext context(boolean instagram) {
        return new CommentContext(instagram ? "INSTAGRAM" : "FACEBOOK", instagram ? "PROFESSIONAL" : "PAGE",
                "account","channel",1,"local","123","456","query","POST",null,CommentContext.Parent.ROOT,
                null,"MO_PHONG","source-v1","content-v1","tone-v1","post","comment","friendly","vi");
    }
    private MetaManualReplyTransport transport(MockWebServer server) {
        return new MetaManualReplyTransport(new OkHttpClient(), c ->
                new MetaManualReplyTransport.Grant(c.key(),"fixture-token"),server.url("/"));
    }
    @Test public void facebookAndInstagramUseCorrectParentEdgeAndExactText() throws Exception {
        for (boolean instagram : new boolean[]{false,true}) {
            try (var server = new MockWebServer()) {
                server.enqueue(new MockResponse().setBody("{\"id\":\"789\"}"));
                assertEquals("789",transport(server).send(new SqlReplyStore.ApprovedReply(context(instagram),"Text & tiếng Việt")));
                var request = server.takeRequest();
                assertEquals("POST",request.getMethod());
                assertEquals("/v27.0/456/" + (instagram ? "replies" : "comments"),request.getPath());
                assertEquals("Bearer fixture-token",request.getHeader("Authorization"));
                assertEquals("message=Text%20%26%20ti%E1%BA%BFng%20Vi%E1%BB%87t",request.getBody().readUtf8());
                assertEquals(1,server.getRequestCount());
            }
        }
    }
    @Test public void revokedOrMismatchedAuthoritySendsNothing() throws Exception {
        try (var server = new MockWebServer()) {
            var payload = new SqlReplyStore.ApprovedReply(context(false),"text");
            var denied = new MetaManualReplyTransport(new OkHttpClient(),c->null,server.url("/"));
            assertNull(denied.send(payload));
            var stale = new MetaManualReplyTransport(new OkHttpClient(),c->
                    new MetaManualReplyTransport.Grant("stale","fixture-token"),server.url("/"));
            assertNull(stale.send(payload));
            assertEquals(0,server.getRequestCount());
        }
    }
    @Test public void missingIdAndRateLimitStayUncertainWithoutRetry() throws Exception {
        try (var server = new MockWebServer()) {
            server.enqueue(new MockResponse().setBody("{}"));
            server.enqueue(new MockResponse().setResponseCode(429).addHeader("Retry-After","0"));
            var payload = new SqlReplyStore.ApprovedReply(context(false),"text");
            assertNull(transport(server).send(payload));
            assertNull(transport(server).send(payload));
            assertEquals(2,server.getRequestCount());
        }
    }
    @Test public void redirectIsNotFollowed() throws Exception {
        try (var server = new MockWebServer()) {
            server.enqueue(new MockResponse().setResponseCode(307).addHeader("Location",server.url("/other")));
            assertNull(transport(server).send(new SqlReplyStore.ApprovedReply(context(false),"text")));
            assertEquals(1,server.getRequestCount());
        }
    }
    @Test public void serviceUnavailableWithImmediateRetryHeaderIsNotRetried() throws Exception {
        try (var server = new MockWebServer()) {
            server.enqueue(new MockResponse().setResponseCode(503).addHeader("Retry-After","0"));
            server.enqueue(new MockResponse().setBody("{\"id\":\"789\"}"));
            assertNull(transport(server).send(new SqlReplyStore.ApprovedReply(context(false),"text")));
            assertEquals(1,server.getRequestCount());
        }
    }
}
