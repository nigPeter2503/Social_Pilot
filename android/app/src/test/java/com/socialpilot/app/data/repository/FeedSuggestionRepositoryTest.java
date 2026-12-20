package com.socialpilot.app.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.net.InetAddress;
import java.util.Collections;
import java.util.List;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Test;

public final class FeedSuggestionRepositoryTest {
    @Test public void fetchHonorsXmlDeclarationBomAndExplicitHttpCharset() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            String[] encodings = {"ISO-8859-1", "UTF-16", "ISO-8859-1"};
            for (int i=0;i<encodings.length;i++) {
                String declaration = i == 2 ? "UTF-8" : encodings[i];
                String xml = "<?xml version='1.0' encoding='"+declaration+"'?><rss><channel><item>"
                        + "<title>Café</title><link>https://news.example.com/cafe</link></item></channel></rss>";
                server.enqueue(new MockResponse().addHeader("Content-Type", "application/rss+xml"
                        + (i == 2 ? "; charset=ISO-8859-1" : ""))
                        .setBody(new okio.Buffer().write(xml.getBytes(java.nio.charset.Charset.forName(encodings[i])))));
            }
            server.start();
            var client = new OkHttpClient.Builder().dns(host -> Collections.singletonList(InetAddress.getByName("127.0.0.1"))).build();
            var repository = new FeedSuggestionRepository(client);
            String url = server.url("/feed").newBuilder().host("news.example.com").build().toString();
            for (int i=0;i<encodings.length;i++) {
                var result = repository.fetch(url,100);
                assertTrue("Encoding "+encodings[i]+": "+result.failure,result.isSuccess());
                assertEquals("Café", result.items.get(0).title);
            }
            server.enqueue(new MockResponse().addHeader("Content-Type","application/rss+xml")
                    .setBody(new okio.Buffer().write(("<?xml version='1.0' encoding='UTF-16'?>"
                            + "<!DOCTYPE rss [<!ENTITY x 'external'>]><rss><channel/></rss>").getBytes(java.nio.charset.StandardCharsets.UTF_16))));
            assertEquals(FeedSuggestionRepository.Failure.NON_FEED,repository.fetch(url,101).failure);
        }
    }
    @Test public void atomTitleUsesItsDeclaredTextConstruct() {
        String[] titles = {
                "<title type='text'>Release &lt;beta&gt; notes</title>",
                "<title>Release &lt;beta&gt; notes</title>",
                "<title type='text'>&lt;beta&gt;</title>",
                "<title type='html'>Release &lt;b&gt;beta&lt;/b&gt; notes</title>",
                "<title type='xhtml'><div xmlns='http://www.w3.org/1999/xhtml'>Release <b>beta</b> notes</div></title>"
        };
        String[] expected = {"Release <beta> notes", "Release <beta> notes", "<beta>",
                "Release beta notes", "Release beta notes"};
        for (int i = 0; i < titles.length; i++) {
            List<FeedSuggestionRepository.Item> items = FeedSuggestionRepository.parse(
                    "https://news.example.com/feed.xml",
                    "<feed xmlns='http://www.w3.org/2005/Atom'><entry>" + titles[i]
                            + "<link href='article'/></entry></feed>", 100);
            assertEquals(1, items.size());
            assertEquals(expected[i], items.get(0).title);
        }
    }

    @Test public void truncatedXmlIsNotAnEmptyValidFeed() {
        org.junit.Assert.assertNull(FeedSuggestionRepository.parse("https://news.example.com/feed.xml",
                "<rss><channel>", 100));
        assertTrue(FeedSuggestionRepository.parse("https://news.example.com/feed.xml",
                "<rss><channel/></rss>", 100).isEmpty());
    }

    @Test public void atomPrefixAlternateXmlBaseAndOffsetArePreserved() {
        String xml = "<a:feed xmlns:a='http://www.w3.org/2005/Atom' xml:base='https://publisher.example.org/'>"
                + "<a:entry xml:base='posts/'><a:title>Article</a:title>"
                + "<a:link rel='self' href='entry.xml'/><a:link rel='alternate' type='text/html' href='article'/>"
                + "<a:published>2026-11-30T08:00:00.123456+05:30</a:published></a:entry></a:feed>";
        java.util.List<FeedSuggestionRepository.Item> items = FeedSuggestionRepository.parse(
                "https://news.example.com/feed.xml", xml, 100);
        assertEquals(1, items.size());
        assertEquals("https://publisher.example.org/posts/article", items.get(0).url);
        assertEquals(java.time.Instant.parse("2026-11-30T02:30:00.123Z").toEpochMilli(), items.get(0).publishedAtMillis);
        java.util.List<FeedSuggestionRepository.Item> defaults = FeedSuggestionRepository.parse(
                "https://news.example.com/feed.xml", xml.replace("a:", "").replace("xmlns:a", "xmlns"), 100);
        assertEquals(items.get(0).url, defaults.get(0).url);
        assertEquals(items.get(0).publishedAtMillis, defaults.get(0).publishedAtMillis);
    }

    @Test public void atomDoesNotUseSelfWhenItPrecedesOrFollowsAlternate() {
        for (String links : new String[]{
                "<link rel='self' href='self.xml'/><link href='article' rel='alternate'/>",
                "<link href='article' rel='alternate'/><link rel='self' href='self.xml'/>"}) {
            assertEquals("https://example.com/article", FeedSuggestionRepository.parse(
                    "https://example.com/feed.xml", "<feed><entry><title>A</title>" + links
                            + "</entry></feed>", 100).get(0).url);
        }
    }
    @Test public void entriesWithoutArticleUrlNeverResolveToFeedUrl() {
        for (String xml : new String[] {
                "<rss><channel><item><title>Missing</title></item>"
                        + "<item><title>Blank</title><link>  </link></item></channel></rss>",
                "<feed><entry><title>Missing</title></entry>"
                        + "<entry><title>Blank</title><link href='  '/></entry></feed>"}) {
            assertTrue(FeedSuggestionRepository.parse(
                    "https://news.example.com/feed.xml", xml, 1234).isEmpty());
        }
    }

    @Test public void rssKeepsSourceAndDeduplicatesRepeatedLink() {
        String xml = "<rss version='2.0'><channel><item><title>First topic</title>"
                + "<link>https://news.example.com/one</link>"
                + "<pubDate>Mon, 30 Nov 2026 08:00:00 +0700</pubDate></item>"
                + "<item><title>Duplicate</title><link>https://news.example.com/one</link></item>"
                + "<item><title>Private</title><link>http://127.0.0.1/no</link></item>"
                + "</channel></rss>";
        List<FeedSuggestionRepository.Item> items = FeedSuggestionRepository.parse(
                "https://news.example.com/feed.xml", xml, 1234);
        assertEquals(1, items.size());
        assertEquals("First topic", items.get(0).title);
        assertEquals("https://news.example.com/one", items.get(0).url);
        assertEquals("https://news.example.com/feed.xml", items.get(0).feedUrl);
        assertEquals(1796000400000L, items.get(0).publishedAtMillis);
        assertEquals(1234, items.get(0).fetchedAtMillis);
    }

    @Test public void atomResolvesRelativeLinkAndRejectsDoctype() {
        String xml = "<feed xmlns='http://www.w3.org/2005/Atom'><entry><title>Atom topic</title>"
                + "<link href='/article'/><updated>2026-11-30T01:00:00Z</updated></entry></feed>";
        List<FeedSuggestionRepository.Item> items = FeedSuggestionRepository.parse(
                "https://news.example.com/feed", xml, 500);
        assertEquals(1, items.size());
        assertEquals("https://news.example.com/article", items.get(0).url);
        assertEquals(1796000400000L, items.get(0).publishedAtMillis);
        assertNull(FeedSuggestionRepository.parse("https://news.example.com/feed",
                "<!DOCTYPE feed><feed></feed>", 500));
    }

    @Test public void fetchRedirectsAndRejectsPrivateRedirect() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setResponseCode(302).addHeader("Location", "/rss.xml"));
            server.enqueue(new MockResponse().addHeader("Content-Type", "application/rss+xml")
                    .setBody("<rss><channel><item><title>One</title>"
                            + "<link>https://news.example.com/post</link></item></channel></rss>"));
            server.enqueue(new MockResponse().setResponseCode(302)
                    .addHeader("Location", "http://127.0.0.1/private"));
            server.start();
            HttpUrl base = server.url("/").newBuilder().host("news.example.com").build();
            OkHttpClient client = new OkHttpClient.Builder().followRedirects(false)
                    .dns(host -> Collections.singletonList(InetAddress.getByName("127.0.0.1")))
                    .build();
            FeedSuggestionRepository repository = new FeedSuggestionRepository(client);
            FeedSuggestionRepository.Result first = repository.fetch(base.toString(), 10);
            assertTrue(first.isSuccess());
            assertEquals(1, first.items.size());
            assertEquals("http://news.example.com:" + server.getPort() + "/rss.xml", first.feedUrl);
            FeedSuggestionRepository.Result blocked = repository.fetch(base.toString(), 11);
            assertFalse(blocked.isSuccess());
            assertEquals(FeedSuggestionRepository.Failure.INVALID_URL, blocked.failure);
            assertEquals(3, server.getRequestCount());
        }
    }

    @Test public void badMimeAndEmptyFeedHaveDistinctResults() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().addHeader("Content-Type", "text/html")
                    .setBody("<html>Not a feed</html>"));
            server.enqueue(new MockResponse().addHeader("Content-Type", "application/atom+xml")
                    .setBody("<feed></feed>"));
            server.start();
            HttpUrl base = server.url("/").newBuilder().host("news.example.com").build();
            OkHttpClient client = new OkHttpClient.Builder().dns(host ->
                    Collections.singletonList(InetAddress.getByName("127.0.0.1"))).build();
            FeedSuggestionRepository repository = new FeedSuggestionRepository(client);
            assertEquals(FeedSuggestionRepository.Failure.NON_FEED,
                    repository.fetch(base.toString(), 100).failure);
            FeedSuggestionRepository.Result empty = repository.fetch(base.toString(), 101);
            assertTrue(empty.isSuccess());
            assertTrue(empty.items.isEmpty());
        }
    }
}
