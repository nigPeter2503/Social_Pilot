package com.socialpilot.app.data.repository;

import com.socialpilot.app.domain.editor.SharedUrlParser;
import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.UnknownHostException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.ParsePosition;
import java.io.StringReader;
import java.net.URI;
import javax.xml.parsers.DocumentBuilderFactory;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;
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
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;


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
                byte[] xml = bytes.toByteArray();
                Charset charset = body.contentType().charset();
                List<Item> items;
                try {
                    InputSource source = new InputSource(new ByteArrayInputStream(xml));
                    if (charset != null) source.setEncoding(charset.name());
                    // Reject DTDs before parsing, including UTF-16/32 ASCII code units.
                    String markup = new String(xml, StandardCharsets.ISO_8859_1).replace("\u0000", "");
                    items = markup.toUpperCase(Locale.ROOT).contains("<!DOCTYPE") ? null
                            : parse(url.toString(), source, now);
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
        return parse(feedUrl, new InputSource(new StringReader(xml)), now);
    }

    private static List<Item> parse(String feedUrl, InputSource source, long now) {
        Document document;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setExpandEntityReferences(false);
            javax.xml.parsers.DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver((publicId, systemId) -> { throw new SAXException("External entity rejected"); });
            builder.setErrorHandler(new DefaultHandler() {
                @Override public void error(SAXParseException error) throws SAXException { throw error; }
                @Override public void fatalError(SAXParseException error) throws SAXException { throw error; }
            });
            document = builder.parse(source);
        } catch (Exception malformed) { return null; }
        if (document.getDoctype() != null) return null;
        Element root = document.getDocumentElement();
        boolean rss = "rss".equals(local(root));
        boolean atom = "feed".equals(local(root)) && (namespace(root).isEmpty()
                || "http://www.w3.org/2005/Atom".equals(namespace(root)));
        if (!rss && !atom) return null;
        Element container = rss ? first(root, "channel") : root;
        if (container == null) return null;
        List<Item> items = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Element entry : children(container, rss ? "item" : "entry")) {
            if (items.size() == 20) break;
            Element titleNode = first(entry, "title");
            // Atom text constructs are already XML-decoded. Literal <beta> is text,
            // while type=html explicitly requests a second markup interpretation.
            String title = titleNode == null ? "" : titleNode.getTextContent().trim();
            if (titleNode != null && (rss || "html".equals(titleNode.getAttribute("type")))) {
                title = Jsoup.parse(title).text().trim();
            }
            Element linkNode = rss ? first(entry, "link") : alternateLink(entry);
            String link = linkNode == null ? "" : (rss ? linkNode.getTextContent()
                    : linkNode.getAttribute("href")).trim();
            if (link.isEmpty()) continue;
            String url = resolve(feedUrl, linkNode, link);
            if (title.isEmpty() || !publicUrl(url) || !seen.add(url)) continue;
            Element dateNode = first(entry, rss ? "pubDate" : "published");
            if (dateNode == null && !rss) dateNode = first(entry, "updated");
            long published = dateNode == null ? 0 : parseDate(dateNode.getTextContent().trim(), rss);
            items.add(new Item(title.length() > 300 ? title.substring(0, 300) : title,
                    url, feedUrl, published, now));
        }
        return items;
    }

    private static String local(Element element) {
        return element.getLocalName() == null ? element.getTagName() : element.getLocalName();
    }

    private static String namespace(Element element) {
        return element.getNamespaceURI() == null ? "" : element.getNamespaceURI();
    }

    private static List<Element> children(Element parent, String name) {
        List<Element> result = new ArrayList<>();
        for (Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element && name.equals(local((Element) child))
                    && namespace(parent).equals(namespace((Element) child))) result.add((Element) child);
        }
        return result;
    }

    private static Element first(Element parent, String name) {
        List<Element> matches = children(parent, name);
        return matches.isEmpty() ? null : matches.get(0);
    }

    private static Element alternateLink(Element entry) {
        Element unspecified = null;
        for (Element link : children(entry, "link")) {
            String rel = link.getAttribute("rel").trim();
            if ((!rel.isEmpty() && !"alternate".equals(rel)) || link.getAttribute("href").trim().isEmpty()) continue;
            String type = link.getAttribute("type").trim().toLowerCase(Locale.ROOT);
            if ("text/html".equals(type) || "application/xhtml+xml".equals(type)) return link;
            if (type.isEmpty() && unspecified == null) unspecified = link;
        }
        return unspecified;
    }

    private static String resolve(String feedUrl, Element link, String value) {
        try {
            URI base = URI.create(feedUrl);
            List<Element> ancestors = new ArrayList<>();
            for (Node node = link; node instanceof Element; node = node.getParentNode()) ancestors.add((Element) node);
            java.util.Collections.reverse(ancestors);
            for (Element ancestor : ancestors) {
                String xmlBase = ancestor.getAttributeNS("http://www.w3.org/XML/1998/namespace", "base");
                if (!xmlBase.isEmpty()) base = base.resolve(xmlBase);
            }
            return base.resolve(value).toString();
        } catch (IllegalArgumentException malformed) { return null; }
    }

    private static long parseDate(String value, boolean rss) {
        String input = value;
        String[] formats;
        if (rss) formats = new String[]{"EEE, dd MMM yyyy HH:mm:ss Z", "dd MMM yyyy HH:mm:ss Z"};
        else {
            java.util.regex.Matcher parts = java.util.regex.Pattern.compile(
                    "^(\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2})(?:\\.(\\d+))?(Z|[+-]\\d{2}:\\d{2})$").matcher(value);
            if (!parts.matches()) return 0;
            String fraction = parts.group(2) == null ? "000" : (parts.group(2) + "000").substring(0, 3);
            String offset = "Z".equals(parts.group(3)) ? "+0000" : parts.group(3).replace(":", "");
            input = parts.group(1) + "." + fraction + offset;
            formats = new String[]{"yyyy-MM-dd'T'HH:mm:ss.SSSZ"};
        }
        for (String format : formats) {
            SimpleDateFormat parser = new SimpleDateFormat(format, Locale.US);
            parser.setLenient(false);
            ParsePosition position = new ParsePosition(0);
            Date date = parser.parse(input, position);
            if (date != null && position.getIndex() == input.length()) return date.getTime();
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
