package com.socialpilot.app.data.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.net.InetAddress;
import java.util.Collections;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Test;

public final class PublicArticleRepositoryTest {
    @Test public void unfinishedUtf8TitleIsDroppedWhileEarlierDescriptionSurvives() throws Exception {
        String lead="<html><head><meta charset='utf-8'><meta name='description' content='Complete summary'>";
        String html=lead+" ".repeat(131_072-lead.getBytes(java.nio.charset.StandardCharsets.UTF_8).length-10)
                +"<title>Tiêu đề dài</title></head>"+"x".repeat(5000);
        try(MockWebServer server=new MockWebServer()){
            server.enqueue(new MockResponse().setHeader("Content-Type","text/html").setBody(html));
            server.enqueue(new MockResponse().setHeader("Content-Type","text/html").setChunkedBody(html,4096));
            server.start();String input=server.url("/cut-title").newBuilder().host("example.com").build().toString();
            for(int i=0;i<2;i++){
                var result=repository().inspect(input);assertTrue(result.isSuccess());
                assertEquals("",result.title);assertEquals("Complete summary",result.description);
            }
        }
    }
    @Test public void longLoginPreviewIsMetadataOnlyWhenPasswordFormIsOutsidePrefix() throws Exception {
        try(MockWebServer server=new MockWebServer()){
            server.enqueue(new MockResponse().setHeader("Content-Type","text/html").setBody(
                    "<html><head><title>Sign in</title></head><body>"+" ".repeat(150_000)
                    +"<form><input type='password'></form></body></html>"));
            server.start();String input=server.url("/login-preview").newBuilder().host("example.com").build().toString();
            var result=repository().inspect(input);assertTrue(result.isSuccess());assertEquals("Sign in",result.title);
        }
    }
    @Test public void largeHtmlUsesBoundedMetadataWithKnownOrChunkedLength() throws Exception {
        String html = "<html><head><meta charset='utf-8'><title>Bài báo lớn</title>"
                + "<meta name='description' content='Mô tả công khai'></head><body>"
                + "x".repeat(350_000) + "</body></html>";
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html").setBody(html));
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html")
                    .setChunkedBody(html, 4096));
            server.start();
            String input = server.url("/large").newBuilder().host("example.com").build().toString();
            for (int i = 0; i < 2; i++) {
                PublicArticleRepository.Result result = repository().inspect(input);
                assertTrue(result.isSuccess());
                assertEquals("Bài báo lớn", result.title);
                assertEquals("Mô tả công khai", result.description);
            }
        }
    }

    @Test public void metadataBeyondPrefixIsNotReadWithEitherTransferMode() throws Exception {
        String html = "<html><head>" + " ".repeat(150_000)
                + "<title>Outside the preview</title></head></html>";
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html").setBody(html));
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html")
                    .setChunkedBody(html, 4096));
            server.start();
            String input = server.url("/late").newBuilder().host("example.com").build().toString();
            for (int i = 0; i < 2; i++) assertEquals(PublicArticleRepository.Failure.TOO_LARGE,
                    repository().inspect(input).failure);
        }
    }

    @Test public void readsHtmlCharsetHttpCharsetAndUtf8WithoutLosingAccents() throws Exception {
        String html = "<html><head><meta charset='windows-1252'><title>Café</title>"
                + "<meta name='description' content='Crème brûlée'></head></html>";
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html")
                    .setBody(new okio.Buffer().write(html.getBytes(java.nio.charset.Charset.forName("windows-1252")))));
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html; charset=utf-8")
                    .setBody(html));
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html")
                    .setBody(html.replace("windows-1252", "utf-8")));
            server.start();
            String input = server.url("/Java_(programming_language)").newBuilder()
                    .host("example.com").build().toString();
            for (int i = 0; i < 3; i++) {
                PublicArticleRepository.Result result = repository().inspect(input);
                assertTrue(result.isSuccess());
                assertEquals(input, result.url);
                assertEquals("Café", result.title);
                assertEquals("Crème brûlée", result.description);
            }
        }
    }
    @Test public void importsOnlyPublicHtmlMetadataAndKeepsFinalCitationUrl() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setResponseCode(302)
                    .setHeader("Location", "/article"));
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html; charset=utf-8")
                    .setBody("<html><head><title>A public article</title>"
                            + "<meta name='description' content='Summary'></head>"
                            + "<body><p>Article body is not copied into the brief.</p></body></html>"));
            server.start();
            String input = server.url("/start").newBuilder().host("example.com").build().toString();
            PublicArticleRepository.Result result = repository().inspect(input);
            assertTrue(result.isSuccess());
            assertEquals(input, result.requestedUrl);
            assertEquals(server.url("/article").newBuilder().host("example.com").build()
                    .toString(), result.url);
            assertEquals("A public article", result.title);
            assertEquals("Summary", result.description);
        }
    }

    @Test public void reportsLoginAndMissingMetadataWithoutInventingContent() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setResponseCode(401));
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html")
                    .setBody("<html><form><input type='password'></form></html>"));
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html")
                    .setBody("<html><body>Unlabelled content</body></html>"));
            server.start();
            String input = server.url("/story").newBuilder().host("example.com").build().toString();
            PublicArticleRepository importer = repository();
            assertEquals(PublicArticleRepository.Failure.LOGIN_REQUIRED,
                    importer.inspect(input).failure);
            assertEquals(PublicArticleRepository.Failure.LOGIN_REQUIRED,
                    importer.inspect(input).failure);
            PublicArticleRepository.Result missing = importer.inspect(input);
            assertFalse(missing.isSuccess());
            assertEquals(PublicArticleRepository.Failure.EMPTY_METADATA, missing.failure);
            assertEquals("", missing.title);
        }
    }

    @Test public void rejectsLocalInputBeforeNetworkRequest() {
        assertEquals(PublicArticleRepository.Failure.INVALID_URL,
                repository().inspect("http://127.0.0.1/private").failure);
    }

    @Test public void refusesRedirectToLocalAddressAndOversizedResponse() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.enqueue(new MockResponse().setResponseCode(302)
                    .setHeader("Location", "http://127.0.0.1/private"));
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html")
                    .setBody("x".repeat(131_073)));
            server.start();
            String input = server.url("/story").newBuilder().host("example.com").build().toString();
            PublicArticleRepository importer = repository();
            assertEquals(PublicArticleRepository.Failure.INVALID_URL,
                    importer.inspect(input).failure);
            assertEquals(PublicArticleRepository.Failure.TOO_LARGE,
                    importer.inspect(input).failure);
        }
    }

    private static PublicArticleRepository repository() {
        OkHttpClient client = new OkHttpClient.Builder().followRedirects(false)
                .dns(host -> Collections.singletonList(InetAddress.getByName("127.0.0.1")))
                .build();
        return new PublicArticleRepository(client);
    }
}
