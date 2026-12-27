package com.socialpilot.app.data.repository.commentai;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.domain.commentai.CommentContext;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.CodingErrorAction;
import java.nio.ByteBuffer;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import okhttp3.*;

/** One read of the returned reply node. No pagination, resend or network retry. */
public final class MetaReplyReader implements ReplyReadbackVerifier.Reader {
    private final OkHttpClient http;
    private final MetaManualReplyTransport.Authority authority;
    private final HttpUrl endpoint;
    public MetaReplyReader(OkHttpClient http, MetaManualReplyTransport.Authority authority) {
        this(http,authority,HttpUrl.get("https://graph.facebook.com/"));
    }
    MetaReplyReader(OkHttpClient http, MetaManualReplyTransport.Authority authority, HttpUrl endpoint) {
        this.authority=Objects.requireNonNull(authority);this.endpoint=Objects.requireNonNull(endpoint);
        this.http=Objects.requireNonNull(http).newBuilder().cache(null)
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                .authenticator(Authenticator.NONE).proxyAuthenticator(Authenticator.NONE)
                .addNetworkInterceptor(chain->{
                    var response=chain.proceed(chain.request());
                    return response.code()==503&&"0".equals(response.header("Retry-After"))
                            ?response.newBuilder().removeHeader("Retry-After").build():response;
                }).callTimeout(30,TimeUnit.SECONDS).build();
    }
    @Override public ReplyReadbackVerifier.Observation read(SqlReplyStore.ApprovedReply approved,String replyId) {
        if(approved==null||approved.context()==null||!id(replyId))return null;
        var c=approved.context();
        boolean facebook="FACEBOOK".equals(c.platform)&&"PAGE".equals(c.accountType);
        boolean instagram="INSTAGRAM".equals(c.platform)&&"PROFESSIONAL".equals(c.accountType);
        if((!facebook&&!instagram)||c.parent!=CommentContext.Parent.ROOT||c.parentId!=null||!id(c.nativeCommentId))return null;
        try {
            var grant=authority.current(c);
            if(!current(grant,c))return null;
            var url=endpoint.newBuilder().addPathSegment("v27.0").addPathSegment(replyId)
                    .addQueryParameter("fields",facebook?"id,message,parent{id}":"id,text,parent_id").build();
            var request=new Request.Builder().url(url).get().header("Authorization","Bearer "+grant.accessToken())
                    .header("Cache-Control","no-store").build();
            try(var response=http.newCall(request).execute()){
                if(!response.isSuccessful()||response.body()==null)return null;
                byte[] bytes=response.peekBody(65537).bytes();if(bytes.length>65536)return null;
                String json=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
                JsonElement parsed=JsonParser.parseString(json);
                if(!parsed.isJsonObject())return null;
                JsonObject object=parsed.getAsJsonObject();if(object.has("error"))return null;
                String actualId=string(object.get("id"));
                String text=string(object.get(facebook?"message":"text"));
                JsonElement parent=object.get(facebook?"parent":"parent_id");
                String parentId=facebook?(parent!=null&&parent.isJsonObject()?string(parent.getAsJsonObject().get("id")):null):string(parent);
                if(!id(actualId)||!id(parentId)||text==null)return null;
                var after=authority.current(c);
                if(!current(after,c)||!grant.accessToken().equals(after.accessToken()))return null;
                return new ReplyReadbackVerifier.Observation(c.key(),actualId,parentId,text);
            }
        }catch(IOException|RuntimeException unavailable){return null;}
    }
    private static boolean current(MetaManualReplyTransport.Grant grant,CommentContext context){
        return grant!=null&&context.key().equals(grant.contextKey())&&grant.accessToken()!=null&&!grant.accessToken().isBlank();
    }
    private static boolean id(String value){return value!=null&&value.matches("[0-9]{1,40}(?:_[0-9]{1,40})?");}
    private static String string(JsonElement value){return value!=null&&value.isJsonPrimitive()&&value.getAsJsonPrimitive().isString()?value.getAsString():null;}
}
