package com.socialpilot.app.data.repository;

import static org.junit.Assert.*;
import java.nio.charset.Charset;
import okhttp3.*;
import org.junit.Test;

/** Packaged XML/Jsoup integration on API23/36; no interceptor proceeds to the network. */
public final class FeedRuntimeDeviceTest {
    private FeedSuggestionRepository.Result fetch(String xml,String encoding,String type) {
        byte[] bytes=xml.getBytes(Charset.forName(encoding));
        var client=new OkHttpClient.Builder().addInterceptor(chain -> new Response.Builder()
                .request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("fixture")
                .body(ResponseBody.create(MediaType.parse(type),bytes)).build()).build();
        return new FeedSuggestionRepository(client).fetch("https://example.com/feed",100);
    }
    @Test public void rssTitlesAndAtomHtmlUsePackagedJsoup() {
        for(String title:new String[]{"Café","Café &lt;b&gt;news&lt;/b&gt;"}) {
            var result=fetch("<rss><channel><item><title>"+title+"</title><link>https://example.com/article</link></item></channel></rss>",
                    "UTF-8","application/rss+xml");
            assertTrue(result.isSuccess());assertEquals(title.equals("Café")?"Café":"Café news",result.items.get(0).title);
        }
        var atom=fetch("<feed xmlns='http://www.w3.org/2005/Atom'><entry><title type='html'>Café &lt;b&gt;news&lt;/b&gt;</title>"
                +"<link href='https://example.com/article'/></entry></feed>","UTF-8","application/atom+xml");
        assertTrue(atom.isSuccess());assertEquals("Café news",atom.items.get(0).title);
    }
    @Test public void declarationBomAndHttpCharsetKeepCafe() {
        for(int i=0;i<3;i++) {
            String encoding=i==1?"UTF-16":"ISO-8859-1";
            String declaration=i==2?"UTF-8":encoding;
            var result=fetch("<?xml version='1.0' encoding='"+declaration+"'?><rss><channel><item><title>Café</title>"
                    +"<link>https://example.com/article</link></item></channel></rss>",encoding,
                    "application/rss+xml"+(i==2?"; charset=ISO-8859-1":""));
            assertTrue("encoding "+encoding+": "+result.failure,result.isSuccess());
            assertEquals("Café",result.items.get(0).title);
        }
    }
    @Test public void utf16DtdIsRejectedAndFailedRefreshKeepsGoodCache() {
        var context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().getTargetContext();
        org.junit.Assume.assumeTrue("QA installation only",context.getPackageName().contains("thienreviews")||context.getPackageName().contains("sp047qa"));
        var preferences=context.getSharedPreferences("sp038_public_feed_v1",0);
        preferences.edit().clear().commit();
        try {
            var cache=new FeedSuggestionCache(context);
            cache.save(fetch("<rss><channel><item><title>Café</title><link>https://example.com/article</link></item></channel></rss>","UTF-8","application/rss+xml"));
            var bad=fetch("<?xml version='1.0' encoding='UTF-16'?><!DOCTYPE rss [<!ENTITY a 'bad'>]><rss><channel/></rss>","UTF-16","application/rss+xml");
            assertEquals(FeedSuggestionRepository.Failure.NON_FEED,bad.failure);
            cache.save(bad);assertEquals("Café",cache.load("https://example.com/feed").get(0).title);
        } finally {preferences.edit().clear().commit();}
    }
}
