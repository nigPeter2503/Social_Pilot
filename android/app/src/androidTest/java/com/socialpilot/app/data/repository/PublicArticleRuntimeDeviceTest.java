package com.socialpilot.app.data.repository;

import static org.junit.Assert.*;
import java.nio.charset.Charset;
import okhttp3.*;
import org.junit.Test;

/** Exercises the packaged Jsoup runtime on minSdk; interceptor never proceeds to a socket. */
public final class PublicArticleRuntimeDeviceTest {
    @Test public void packagedJsoupReadsHtmlMetadataAndCharsetWithoutNetwork() {
        String html = "<html><head><meta charset='ISO-8859-1'><title>Café &amp; news</title>"
                + "<meta name='description' content='Local fixture'></head><body>Article</body></html>";
        var client = new OkHttpClient.Builder().addInterceptor(chain -> new Response.Builder()
                .request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("fixture")
                .body(ResponseBody.create(MediaType.parse("text/html"),html.getBytes(Charset.forName("ISO-8859-1"))))
                .build()).build();
        var result = new PublicArticleRepository(client).inspect("https://example.com/article?q=1#source");
        assertTrue("Packaged parser: "+result.failure,result.isSuccess());
        assertEquals("Café & news",result.title);
        assertEquals("Local fixture",result.description);
        assertEquals("https://example.com/article?q=1#source",result.requestedUrl);
    }
}
