package com.socialpilot.app.data.repository.commentai;

import com.google.gson.Gson;
import com.socialpilot.app.data.local.comment.StoredComment;
import com.socialpilot.app.data.local.publishedpost.PublishedPost;
import com.socialpilot.app.data.local.reply.SqlReplyStore;
import com.socialpilot.app.data.remote.social.CommentPageRequest;
import com.socialpilot.app.data.repository.comment.CommentInbox;
import com.socialpilot.app.data.repository.comment.InboxRepository;
import com.socialpilot.app.domain.commentai.CommentContext;
import com.socialpilot.app.domain.commentai.ReplyActionIdentity;
import com.socialpilot.app.domain.contract.social.*;
import androidx.sqlite.db.SupportSQLiteDatabase;

/** Synthetic values shared by HTTP/SQLite and process-crash fixtures. */
final class ReplyHttpFixture {
    static final class Loopback implements AutoCloseable {
        final okhttp3.mockwebserver.MockWebServer server=new okhttp3.mockwebserver.MockWebServer();
        final okhttp3.OkHttpClient client;
        Loopback()throws Exception{
            var certificate=new okhttp3.tls.HeldCertificate.Builder().commonName("localhost").addSubjectAlternativeName("localhost").addSubjectAlternativeName("127.0.0.1").addSubjectAlternativeName("::1").build();
            var serverTls=new okhttp3.tls.HandshakeCertificates.Builder().heldCertificate(certificate).build();
            var clientTls=new okhttp3.tls.HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate()).build();
            server.useHttps(serverTls.sslSocketFactory(),false);server.start();
            client=new okhttp3.OkHttpClient.Builder().sslSocketFactory(clientTls.sslSocketFactory(),clientTls.trustManager()).build();
        }
        public void close()throws Exception{server.shutdown();}
    }
    static final String TEXT="MO_PHONG · phản hồi & exact";
    static CommentContext context(boolean ig){
        return new CommentContext(ig?"INSTAGRAM":"FACEBOOK",ig?"PROFESSIONAL":"PAGE","12345","e104",1,
                "local","123","456","query","POST",null,CommentContext.Parent.ROOT,null,
                "MO_PHONG","fixture-source","fixture-content","fixture-tone","post","comment","friendly","en");
    }
    static ReplyActionIdentity identity(CommentContext c){
        return new ReplyActionIdentity("e104",Platform.valueOf(c.platform),AccountType.valueOf(c.accountType),c.accountId,c.nativePostId,c.thread,c.parent,c.parentId,c.nativeCommentId);
    }
    static SqlReplyStore store(SupportSQLiteDatabase db){return new SqlReplyStore(db,c->c!=null&&c.channelId.equals("e104")&&c.connectionRevision==1,
        id->new SqlReplyStore.ProtectedIdentity("synthetic-action-"+id.platform(),"synthetic-target-"+id.platform()));}
    static InboxRepository.SelectedComment selected(boolean ig){
        String platform=ig?"INSTAGRAM":"FACEBOOK",type=ig?"PROFESSIONAL":"PAGE";
        var q=new CommentPageRequest(ig?CommentPageRequest.Account.INSTAGRAM_PROFESSIONAL:CommentPageRequest.Account.FACEBOOK_PAGE,"e104",1,"12345","123",
            CommentPageRequest.Target.POST,"123",null,ig?CommentPageRequest.Query.IG_COMMENTS:CommentPageRequest.Query.FB_TOPLEVEL,10,null,"v27.0",null);
        var json=new Gson();
        var c=json.fromJson("{\"localPostId\":\"local\",\"message\":\"comment\",\"observation\":{\"scope\":{\"platform\":\""+platform+"\",\"channelId\":\"e104\",\"connectionRevision\":1},\"postId\":\"123\",\"commentId\":\"456\",\"parentState\":\"ROOT\",\"contentState\":\"AVAILABLE\",\"message\":\"comment\",\"source\":\"MO_PHONG\",\"sourceRef\":\"fixture\",\"syncedAt\":1}}",StoredComment.class);
        var post=json.fromJson("{\"id\":\"local\",\"scope\":{\"platform\":\""+platform+"\",\"accountType\":\""+type+"\",\"channelId\":\"e104\",\"connectionRevision\":1,\"externalAccountId\":\"12345\"},\"externalPostId\":\"123\",\"content\":\"post\",\"contentSourceRef\":\"fixture\",\"ownershipEvidenceRef\":\"fixture\"}",PublishedPost.class);
        return new InboxRepository.SelectedComment(new CommentInbox.Selection(q,c,null),post,null);
    }
    static String readBody(boolean ig,String parent,String text){
        var body=new com.google.gson.JsonObject();body.addProperty("id","789");body.addProperty(ig?"text":"message",text);
        if(ig)body.addProperty("parent_id",parent);else{var p=new com.google.gson.JsonObject();p.addProperty("id",parent);body.add("parent",p);}return body.toString();
    }
}
