package com.socialpilot.app.data.repository.commentai;

import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.domain.commentai.CommentContext;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class MetaReplyReaderTest {
    private SqlReplyStore.ApprovedReply approved(boolean ig){return new SqlReplyStore.ApprovedReply(new CommentContext(ig?"INSTAGRAM":"FACEBOOK",ig?"PROFESSIONAL":"PAGE","account","channel",2,"local","123","456","query","POST",null,CommentContext.Parent.ROOT,null,"MO_PHONG","source","content","tone","post","comment","friendly","vi"),"Tiếng Việt & exact");}
    private MetaReplyReader reader(MockWebServer server){return new MetaReplyReader(new OkHttpClient(),c->new MetaManualReplyTransport.Grant(c.key(),"fixture-token"),server.url("/"));}
    @Test public void facebookAndInstagramReadReturnedNodeAndVerifyExactText()throws Exception{
        for(boolean ig:new boolean[]{false,true})try(var server=new MockWebServer()){
            server.enqueue(new MockResponse().setBody(ig?"{\"id\":\"789\",\"text\":\"Tiếng Việt & exact\",\"parent_id\":\"456\"}":"{\"id\":\"789\",\"message\":\"Tiếng Việt & exact\",\"parent\":{\"id\":\"456\"}}"));
            assertEquals(ReplyReadbackVerifier.Status.VERIFIED,new ReplyReadbackVerifier(reader(server)).verify(approved(ig),"789"));
            var request=server.takeRequest();assertEquals("GET",request.getMethod());assertEquals("/v27.0/789",request.getRequestUrl().encodedPath());
            assertEquals(ig?"id,text,parent_id":"id,message,parent{id}",request.getRequestUrl().queryParameter("fields"));
            assertNull(request.getRequestUrl().queryParameter("access_token"));assertEquals("Bearer fixture-token",request.getHeader("Authorization"));assertEquals("no-store",request.getHeader("Cache-Control"));assertEquals(1,server.getRequestCount());
        }
    }
    @Test public void observedWrongIdParentOrTextIsMismatch()throws Exception{
        for(String body:new String[]{"{\"id\":\"999\",\"text\":\"Tiếng Việt & exact\",\"parent_id\":\"456\"}","{\"id\":\"789\",\"text\":\"Tiếng Việt & exact\",\"parent_id\":\"999\"}","{\"id\":\"789\",\"text\":\"changed\",\"parent_id\":\"456\"}"})try(var server=new MockWebServer()){
            server.enqueue(new MockResponse().setBody(body));assertEquals(ReplyReadbackVerifier.Status.MISMATCH,new ReplyReadbackVerifier(reader(server)).verify(approved(true),"789"));
        }
    }
    @Test public void revokedStaleOrMalformedTargetDoesNotRead()throws Exception{
        try(var server=new MockWebServer()){
            var p=approved(false);var denied=new MetaReplyReader(new OkHttpClient(),c->null,server.url("/"));assertNull(denied.read(p,"789"));
            var stale=new MetaReplyReader(new OkHttpClient(),c->new MetaManualReplyTransport.Grant("stale","fixture-token"),server.url("/"));assertNull(stale.read(p,"789"));
            assertNull(reader(server).read(p,"../456"));assertEquals(0,server.getRequestCount());
        }
    }
    @Test public void revokeOrTokenRotationDuringReadDiscardsObservation()throws Exception{
        for(boolean rotate:new boolean[]{false,true})try(var server=new MockWebServer()){
            server.enqueue(new MockResponse().setBody("{\"id\":\"789\",\"text\":\"Tiếng Việt & exact\",\"parent_id\":\"456\"}"));var calls=new AtomicInteger();
            var reader=new MetaReplyReader(new OkHttpClient(),c->{if(calls.incrementAndGet()==1)return new MetaManualReplyTransport.Grant(c.key(),"fixture-token");return rotate?new MetaManualReplyTransport.Grant(c.key(),"changed-token"):null;},server.url("/"));
            assertNull(reader.read(approved(true),"789"));assertEquals(1,server.getRequestCount());
        }
    }
    @Test public void errorsRedirectsAndImmediate503NeverRetry()throws Exception{
        for(int status:new int[]{403,404,429,503,307})try(var server=new MockWebServer()){
            server.enqueue(new MockResponse().setResponseCode(status).addHeader("Retry-After","0").addHeader("Location",server.url("/other")));
            assertNull(reader(server).read(approved(true),"789"));assertEquals(1,server.getRequestCount());
        }
    }
    @Test public void malformedMissingAndOversizeBodiesAreUnavailable()throws Exception{
        for(String body:new String[]{"not json","[]","{}","{\"id\":789,\"text\":\"x\",\"parent_id\":\"456\"}","{\"id\":\"789\",\"text\":\"x\"}","{\"error\":{},\"id\":\"789\",\"text\":\"x\",\"parent_id\":\"456\"}"," ".repeat(65537)})try(var server=new MockWebServer()){
            server.enqueue(new MockResponse().setBody(body));assertEquals(ReplyReadbackVerifier.Status.UNAVAILABLE,new ReplyReadbackVerifier(reader(server)).verify(approved(true),"789"));
        }
    }
    @Test public void networkDisconnectIsUnavailableWithoutSendingOrRetry()throws Exception{
        try(var server=new MockWebServer()){
            server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST));assertNull(reader(server).read(approved(true),"789"));assertEquals(1,server.getRequestCount());
        }
    }
    @Test public void invalidUtf8CannotVerifyReplacementText()throws Exception{
        try(var server=new MockWebServer()){
            var bytes=new okio.Buffer().writeUtf8("{\"id\":\"789\",\"text\":\"").writeByte(0xff).writeUtf8("\",\"parent_id\":\"456\"}");
            server.enqueue(new MockResponse().setBody(bytes));assertNull(reader(server).read(approved(true),"789"));
        }
    }
}
