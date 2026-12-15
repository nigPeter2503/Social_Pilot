package com.socialpilot.app.qa.inbox;

import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import okhttp3.*;
import okhttp3.mockwebserver.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** MO_PHONG; network checks use only MockWebServer loopback as the explicit proxy. */
public class InboxRequestGateTest {
    private final String hash = String.join("", Collections.nCopies(64,"a"));
    private final String url="https://graph.facebook.com/v27.0/post/comments?fields=id&limit=2";
    private InboxRequestGate.Proof proof(long revision, Long expiry, boolean read, String local) {
        return new InboxRequestGate.Proof(new InboxRequestGate.Scope("FACEBOOK","channel",revision,"account","post",local),
                "MO_PHONG.install",hash,hash,hash,hash,7,true,expiry,expiry,expiry,true,read,true);
    }
    private InboxRequestGate gate(InboxRequestGate.Proof expected, InboxRequestGate.Current current) {
        return InboxRequestGate.approvedPhase("P2-FB",url,1,expected,current,()->100L,1000L,true);
    }
    @Test public void lockedClientRejectsBeforeProxyOrDns() throws Exception {
        try(var server=new MockWebServer()) {
            server.start(InetAddress.getByName("127.0.0.1"),0);var gate=InboxRequestGate.locked();
            var client=gate.client(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",server.getPort())));
            assertThrows(InboxRequestGate.Denied.class,()->client.newCall(new Request.Builder().url(url).build()).execute());
            assertEquals(0,server.getRequestCount());assertEquals(0,gate.dispatched());
        }
    }
    @Test public void exactPageAndMethodOnlyNoPaginationOrWrite() throws Exception {
        var p=proof(1,900L,true,"local");var gate=gate(p,()->p);
        for(String target:new String[]{url+"&after=private",url.replace("limit=2","limit=3"),url.replace("/post/","/other/"),url.replace("graph.facebook.com","example.com")})
            assertThrows(InboxRequestGate.Denied.class,()->gate.beforeDispatch(new Request.Builder().url(target).build()));
        assertThrows(InboxRequestGate.Denied.class,()->gate.beforeDispatch(new Request.Builder().url(url).post(RequestBody.create("",null)).build()));
        assertEquals(0,gate.dispatched());gate.beforeDispatch(new Request.Builder().url(url).build());assertEquals(1,gate.dispatched());
        assertThrows(InboxRequestGate.Denied.class,()->gate.beforeDispatch(new Request.Builder().url(url).build()));
    }
    @Test public void changedRevisionAndUnreadableStateFailClosed() {
        var expected=proof(1,900L,true,"local");
        assertThrows(InboxRequestGate.Denied.class,()->gate(expected,()->proof(2,900L,true,"local")).beforeDispatch(new Request.Builder().url(url).build()));
        assertThrows(InboxRequestGate.Denied.class,()->gate(expected,()->null).beforeDispatch(new Request.Builder().url(url).build()));
        assertThrows(InboxRequestGate.Denied.class,()->gate(expected,()->{throw new IllegalStateException();}).beforeDispatch(new Request.Builder().url(url).build()));
    }
    @Test public void missingExpiryRootOrCapabilityNeverDispatches() {
        for(var p:Arrays.asList(proof(1,null,true,"local"),proof(1,100L,true,"local"),proof(1,900L,false,"local"),proof(1,900L,true,null))) {
            var gate=gate(p,()->p);assertThrows(InboxRequestGate.Denied.class,()->gate.beforeDispatch(new Request.Builder().url(url).build()));assertEquals(0,gate.dispatched());
        }
    }
    @Test public void closeAndDeadlinePreventNewDispatch() {
        var p=proof(1,900L,true,"local");var gate=gate(p,()->p);gate.close();
        assertThrows(InboxRequestGate.Denied.class,()->gate.beforeDispatch(new Request.Builder().url(url).build()));
        var expired=InboxRequestGate.approvedPhase("P2-FB",url,1,p,()->p,()->1000,1000,true);
        assertThrows(InboxRequestGate.Denied.class,()->expired.beforeDispatch(new Request.Builder().url(url).build()));
    }
    @Test public void concurrentCallsCannotExceedSinglePhaseBudget() throws Exception {
        var p=proof(1,900L,true,"local");var gate=gate(p,()->p);var pool=Executors.newFixedThreadPool(8);AtomicInteger success=new AtomicInteger();
        try {List<Future<?>> work=new ArrayList<>();for(int i=0;i<32;i++)work.add(pool.submit(()->{
            try{gate.beforeDispatch(new Request.Builder().url(url).build());success.incrementAndGet();}catch(InboxRequestGate.Denied expected){}
        }));for(var future:work)future.get();assertEquals(1,success.get());assertEquals(1,gate.dispatched());}finally{pool.shutdownNow();}
    }
    @Test public void phaseDoesNotAcceptCursorTokenOrOversizedBudget() {
        var p=proof(1,900L,true,"local");
        for(String target:new String[]{url+"&after=secret",url+"&access_token=secret",url+"#fragment",url.replace("https:","http:")})
            assertThrows(IllegalArgumentException.class,()->InboxRequestGate.approvedPhase("P2-FB",target,1,p,()->p,()->100,1000,true));
        assertThrows(IllegalArgumentException.class,()->InboxRequestGate.approvedPhase("P2-FB",url,2,p,()->p,()->100,1000,true));
    }
    @Test public void retryRedirectAndAuthenticationAreDisabled() {
        var client=InboxRequestGate.locked().client(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",18896)));
        assertFalse(client.retryOnConnectionFailure());assertFalse(client.followRedirects());assertFalse(client.followSslRedirects());
        assertSame(okhttp3.Authenticator.NONE,client.authenticator());assertSame(okhttp3.Authenticator.NONE,client.proxyAuthenticator());
    }
    @Test public void actualHttpRedirect429AndSecondAttemptNeverEscapeBudget() throws Exception {
        for(int status:new int[]{302,429,503})try(var server=new MockWebServer()) {
            server.start(InetAddress.getByName("127.0.0.1"),0);
            HttpUrl phase = server.url("/phase").newBuilder().host("127.0.0.1").build();
            assertEquals("127.0.0.1", phase.host());
            String local = phase.toString();
            var p=proof(1,900L,true,"local");var gate=InboxRequestGate.simulation(local,1,p,()->p);
            server.enqueue(new MockResponse().setResponseCode(status).setHeader("Retry-After","0")
                    .setHeader("Location",server.url("/never-follow")).setBody("MO_PHONG"));
            var client=gate.client(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",server.getPort())));
            if(status==503) {
                // OkHttp may attempt a status-based follow-up even with transport retry disabled.
                // The consumed network ticket rejects it before a second HTTP dispatch.
                assertThrows(InboxRequestGate.Denied.class,()->client.newCall(new Request.Builder().url(local).build()).execute());
            } else try(var response=client.newCall(new Request.Builder().url(local).build()).execute()){assertEquals(status,response.code());}
            assertThrows(InboxRequestGate.Denied.class,()->client.newCall(new Request.Builder().url(local).build()).execute());
            assertEquals(1,server.getRequestCount());assertEquals(1,gate.admitted());assertEquals(1,gate.dispatched());
        }
    }
    @Test public void transportFailureConsumesPermitAndCannotRetry() throws Exception {
        try(var server=new MockWebServer()) {
            server.start(InetAddress.getByName("127.0.0.1"),0);
            HttpUrl phase = server.url("/phase").newBuilder().host("127.0.0.1").build();
            assertEquals("127.0.0.1", phase.host());
            String local = phase.toString();
            var p=proof(1,900L,true,"local");var gate=InboxRequestGate.simulation(local,1,p,()->p);
            server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START));
            var client=gate.client(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",server.getPort())));
            assertThrows(java.io.IOException.class,()->client.newCall(new Request.Builder().url(local).build()).execute());
            assertThrows(InboxRequestGate.Denied.class,()->client.newCall(new Request.Builder().url(local).build()).execute());
            assertEquals(1,gate.admitted());assertTrue(server.getRequestCount()<=1);
        }
    }
}
