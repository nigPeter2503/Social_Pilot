package com.socialpilot.app.data.repository.commentai;

import com.google.gson.JsonParser;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.domain.commentai.CommentContext;
import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import okhttp3.*;

/** Single HTTP attempt after the caller commits its durable dispatch claim. */
public final class MetaManualReplyTransport implements CandidateReplyDispatcher.Transport {
    public record Grant(String contextKey, String accessToken) {
        @Override public String toString() { return "ReplyGrant[redacted]"; }
    }
    public interface Authority {
        /** Verify current capability, exact account/revision, ownership and root parent before returning a grant. */
        Grant current(CommentContext context);
    }
    private final Authority authority;
    private final OkHttpClient http;
    private final HttpUrl endpoint;

    public MetaManualReplyTransport(OkHttpClient http, Authority authority) {
        this(http, authority, HttpUrl.get("https://graph.facebook.com/"));
    }

    MetaManualReplyTransport(OkHttpClient http, Authority authority, HttpUrl endpoint) {
        this.authority = Objects.requireNonNull(authority);
        this.endpoint = Objects.requireNonNull(endpoint);
        this.http = http.newBuilder().followRedirects(false).followSslRedirects(false)
                .retryOnConnectionFailure(false).authenticator(Authenticator.NONE)
                .addNetworkInterceptor(chain -> {
                    Response response = chain.proceed(chain.request());
                    // OkHttp may repeat HTTP 503 with Retry-After: 0 independently of connection retry.
                    if (response.code() == 503 && "0".equals(response.header("Retry-After")))
                        return response.newBuilder().removeHeader("Retry-After").build();
                    return response;
                })
                .callTimeout(30, TimeUnit.SECONDS).build();
    }

    @Override public CandidateReplyDispatcher.Prepared prepare(SqlReplyStore.ApprovedReply payload) {
        Objects.requireNonNull(payload);
        var context = payload.context();
        boolean facebook = "FACEBOOK".equals(context.platform) && "PAGE".equals(context.accountType);
        boolean instagram = "INSTAGRAM".equals(context.platform) && "PROFESSIONAL".equals(context.accountType);
        if ((!facebook && !instagram) || context.parent != CommentContext.Parent.ROOT
                || context.parentId != null || !context.nativeCommentId.matches("[0-9]+(?:_[0-9]+)?")
                || payload.exactText() == null || payload.exactText().isBlank()) return null;
        Grant grant = authority.current(context);
        if (grant == null || !context.key().equals(grant.contextKey())
                || grant.accessToken() == null || grant.accessToken().isBlank()) return null;
        HttpUrl url = endpoint.newBuilder().addPathSegment("v27.0").addPathSegment(context.nativeCommentId)
                .addPathSegment(facebook ? "comments" : "replies").build();
        var request = new Request.Builder().url(url)
                .header("Authorization", "Bearer " + grant.accessToken())
                .post(new FormBody.Builder().add("message", payload.exactText()).build()).build();
        Call call=http.newCall(request);
        return completion -> call.enqueue(new Callback(){
            public void onFailure(Call ignored,IOException error){completion.complete(null);}
            public void onResponse(Call ignored,Response response){
                String id=null;
                try(response){id=replyId(response);}
                catch(IOException|RuntimeException unavailable){ /* No response bodies or secrets exposed. */ }
                completion.complete(id);
            }
        });
    }

    /** Direct adapter exercise only; durable callers must use the dispatcher and its ticket boundary. */
    public String send(SqlReplyStore.ApprovedReply payload) throws IOException {
        var prepared=prepare(payload);if(prepared==null)return null;
        var result=new ReplyCompletion();
        prepared.start(result::complete);
        try{return result.await();}
        catch(InterruptedException cancelled){Thread.currentThread().interrupt();return null;}

    }

    private static String replyId(Response response) throws IOException {
        try {
            if (!response.isSuccessful() || response.body() == null) return null;
            var bytes=response.peekBody(16385).bytes();
            if(bytes.length>16384)return null;
            var json=JsonParser.parseString(new String(bytes,java.nio.charset.StandardCharsets.UTF_8));
            if(!json.isJsonObject())return null;
            var id=json.getAsJsonObject().get("id");
            return id!=null&&id.isJsonPrimitive()&&id.getAsJsonPrimitive().isString()
                    &&id.getAsString().matches("[0-9]+(?:_[0-9]+)?")?id.getAsString():null;
        }catch(RuntimeException invalidResponse){return null;}
    }
}
