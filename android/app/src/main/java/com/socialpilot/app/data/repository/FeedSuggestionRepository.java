package com.socialpilot.app.data.repository;

import com.socialpilot.app.domain.editor.SharedUrlParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.UnknownHostException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.parser.Parser;

/** Bounded reader of a user-selected public RSS/Atom feed. It never calls an AI provider. */
public final class FeedSuggestionRepository {
    private static final int MAX_BYTES = 524_288;
    private final OkHttpClient client;

    public enum Failure { INVALID_URL, PRIVATE_HOST, RATE_LIMIT, HTTP_ERROR, NON_FEED,
        TOO_LARGE, NETWORK_ERROR, REDIRECT_LIMIT }

    public static final class Item {
        public final String title;
        public final String url;
        public final String feedUrl;
        public final long publishedAtMillis;
        public final long fetchedAtMillis;

        public Item(String title, String url, String feedUrl, long publishedAtMillis,
                long fetchedAtMillis) {
            this.title = title;
            this.url = url;
            this.feedUrl = feedUrl;
            this.publishedAtMillis = publishedAtMillis;
            this.fetchedAtMillis = fetchedAtMillis;
        }
    }

    public static final class Result {
        public final String feedUrl;
        public final List<Item> items;
        public final Failure failure;

        Result(String feedUrl, List<Item> items, Failure failure) {
            this.feedUrl = feedUrl;
            this.items = items;
            this.failure = failure;
        }
        public boolean isSuccess() { return failure == null; }
    }

    public FeedSuggestionRepository() {
        this(new OkHttpClient.Builder().followRedirects(false)
                .dns(new PublicArticleRepository.PublicDns())
                .callTimeout(10, TimeUnit.SECONDS).build());
    }

    FeedSuggestionRepository(OkHttpClient client) { this.client = client; }

    public Result fetch(String input, long now) {
        if (!publicUrl(input)) return failed(input, Failure.INVALID_URL);
        HttpUrl url = HttpUrl.parse(input);
        if (url == null) return failed(input, Failure.INVALID_URL);
        for (int redirects = 0; redirects <= 3; redirects++) {
            try (Response response = client.newCall(new Request.Builder().url(url)
                    .header("User-Agent", "SocialPilot/0.1 public-feed")
                    .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml")
                    .build()).execute()) {
                if (response.isRedirect()) {
                    if (redirects == 3) return failed(input, Failure.REDIRECT_LIMIT);
                    String location = response.header("Location");
                    HttpUrl next = location == null ? null : url.resolve(location);
                    if (next == null || !publicUrl(next.toString())) {
                        return failed(input, Failure.INVALID_URL);
                    }
                    url = next;
                    continue;
                }
                if (response.code() == 429) return failed(input, Failure.RATE_LIMIT);
                if (!response.isSuccessful()) return failed(input, Failure.HTTP_ERROR);
                ResponseBody body = response.body();
                if (body == null || body.contentType() == null
                        || !xmlType(body.contentType().subtype())) {
                    return failed(input, Failure.NON_FEED);
                }
                if (body.contentLength() > MAX_BYTES) return failed(input, Failure.TOO_LARGE);
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                try (InputStream stream = body.byteStream()) {
                    byte[] buffer = new byte[4096];
                    int count;
                    while ((count = stream.read(buffer)) != -1) {
                        if (bytes.size() + count > MAX_BYTES) return failed(input, Failure.TOO_LARGE);
                        bytes.write(buffer, 0, count);
                    }
                }
                Charset charset = body.contentType().charset(StandardCharsets.UTF_8);
                String xml = bytes.toString(charset.name());
                List<Item> items;
                try {
                    items = parse(url.toString(), xml, now);
                } catch (RuntimeException malformed) {
                    return failed(input, Failure.NON_FEED);
                }
                if (items == null) return failed(input, Failure.NON_FEED);
                return new Result(url.toString(), items, null);
            } catch (UnknownHostException error) {
                return failed(input, error.getMessage() != null
                        && error.getMessage().startsWith("private host")
                        ? Failure.PRIVATE_HOST : Failure.NETWORK_ERROR);
            } catch (IOException error) {
                return failed(input, Failure.NETWORK_ERROR);
            }
        }
        return failed(input, Failure.REDIRECT_LIMIT);
    }

    /** Null means malformed or unsupported feed; an empty list is a valid feed with no usable link. */
    static List<Item> parse(String feedUrl, String xml, long now) {
        if (xml == null || xml.length() > MAX_BYTES || xml.toUpperCase(Locale.ROOT).contains("<!DOCTYPE")) {
            return null;
        }
        Document document = Jsoup.parse(xml, "", Parser.xmlParser());
        boolean rss = document.selectFirst("rss") != null;
        boolean atom = document.selectFirst("feed") != null;
        if (!rss && !atom) return null;
        List<Item> items = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Element entry : document.select(rss ? "item" : "entry")) {
            if (items.size() == 20) break;
            Element titleNode = entry.selectFirst("title");
            String title = titleNode == null ? "" : titleNode.text().trim();
            Element linkNode = entry.selectFirst(rss ? "link" : "link[href]");
            String link = linkNode == null ? "" : rss ? linkNode.text().trim()
                    : linkNode.attr("href").trim();
            if (link.isEmpty()) continue;
            HttpUrl base = HttpUrl.parse(feedUrl);
            HttpUrl resolved = base == null ? null : base.resolve(link);
            String url = resolved == null ? "" : resolved.toString();
            if (title.isEmpty() || !publicUrl(url) || !seen.add(url)) continue;
            Element dateNode = entry.selectFirst(rss ? "pubDate" : "published, updated");
            long published = dateNode == null ? 0 : parseDate(dateNode.text(), rss);
            items.add(new Item(title.length() > 300 ? title.substring(0, 300) : title,
                    url, feedUrl, published, now));
        }
        return items;
    }

    private static long parseDate(String value, boolean rss) {
        String[] formats = rss
                ? new String[] {"EEE, dd MMM yyyy HH:mm:ss Z", "dd MMM yyyy HH:mm:ss Z"}
                : new String[] {"yyyy-MM-dd'T'HH:mm:ssX", "yyyy-MM-dd'T'HH:mm:ss.SSSX"};
        for (String format : formats) {
            try {
                SimpleDateFormat parser = new SimpleDateFormat(format, Locale.US);
                parser.setLenient(false);
                Date date = parser.parse(value);
                if (date != null) return date.getTime();
            } catch (ParseException ignored) { }
        }
        return 0;
    }

    private static boolean xmlType(String subtype) {
        return "xml".equals(subtype) || subtype.endsWith("+xml");
    }

    private static boolean publicUrl(String value) {
        return value != null && value.equals(SharedUrlParser.firstPublicWebUrl(value));
    }

    private static Result failed(String url, Failure failure) {
        return new Result(url, new ArrayList<>(), failure);
    }
}
