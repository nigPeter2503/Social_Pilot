package com.socialpilot.app.data.remote.social;

import android.os.SystemClock;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.StringReader;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.X509TrustManager;
import okhttp3.Authenticator;
import okhttp3.CacheControl;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Credential-free, one-shot HTTPS transport for #173. No redirect, cache, cookie or auth fallback. */
public final class BackendUtcTransport implements BackendReplyClock.Transport {
    public static final long DEADLINE_MILLIS = 10_000;
    private static final int MAX_BODY_BYTES = 4096;
    private final HttpUrl endpoint;
    private final OkHttpClient client;
    private final LongSupplier elapsed;

    public BackendUtcTransport(String origin) {
        this(origin, null, null, SystemClock::elapsedRealtimeNanos);
    }

    // Test-only trust anchor; production always uses platform TLS/hostname verification.
    BackendUtcTransport(String origin, SSLSocketFactory tls, X509TrustManager trust, LongSupplier elapsed) {
        HttpUrl base = HttpUrl.get(origin);
        if (!base.isHttps() || !base.encodedPath().equals("/") || base.query() != null
                || base.fragment() != null || !base.username().isEmpty() || !base.password().isEmpty()) {
            throw new IllegalArgumentException("An exact HTTPS origin is required");
        }
        endpoint = base.newBuilder().encodedPath("/api/runtime/utc").build();
        this.elapsed = Objects.requireNonNull(elapsed);
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                .authenticator(Authenticator.NONE).proxyAuthenticator(Authenticator.NONE)
                .callTimeout(DEADLINE_MILLIS, TimeUnit.MILLISECONDS)
                .connectTimeout(DEADLINE_MILLIS, TimeUnit.MILLISECONDS)
                .readTimeout(DEADLINE_MILLIS, TimeUnit.MILLISECONDS);
        // Prevent OkHttp status-based follow-ups (including 503 Retry-After: 0), not just IO retries.
        builder.addNetworkInterceptor(chain -> {
            Response response = chain.proceed(chain.request());
            if (response.code() != 200) {
                response.close();
                throw new IOException("UTC HTTP status rejected");
            }
            return response;
        });
        if (tls != null) builder.sslSocketFactory(tls, Objects.requireNonNull(trust));
        client = builder.build();
    }

    /** Both modules must share this instance and the owner's durable high-water/acceptance policy. */
    public BackendReplyClock clock(BackendReplyClock.HighWater water, BackendReplyClock.AcceptancePolicy policy) {
        return new BackendReplyClock(this, water, () -> UUID.randomUUID().toString(), elapsed, policy);
    }

    @Override public BackendReplyClock.Reading read(String requestId) throws IOException {
        if (requestId == null || !UUID.fromString(requestId).toString().equals(requestId)) {
            throw new IOException("Invalid request ID");
        }
        Request request = new Request.Builder().url(endpoint.newBuilder().addQueryParameter("requestId", requestId).build())
                .cacheControl(new CacheControl.Builder().noCache().noStore().build())
                .header("Accept", "application/json").build();
        long started = elapsed.getAsLong();
        try (Response response = client.newCall(request).execute()) {
            if (response.code() != 200 || response.cacheResponse() != null || response.priorResponse() != null
                    || !response.request().url().equals(request.url()) || !response.cacheControl().noStore()) {
                throw new IOException("Invalid UTC response");
            }
            ResponseBody body = response.body();
            if (body == null || body.contentType() == null
                    || !body.contentType().type().equals("application")
                    || !body.contentType().subtype().equals("json")
                    || body.contentLength() > MAX_BODY_BYTES) throw new IOException("Invalid UTC body");
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            InputStream input = body.byteStream();
            byte[] buffer = new byte[1024];
            while (output.size() <= MAX_BODY_BYTES) {
                int count = input.read(buffer, 0, Math.min(buffer.length, MAX_BODY_BYTES + 1 - output.size()));
                if (count == -1) break;
                output.write(buffer, 0, count);
            }
            byte[] bytes = output.toByteArray();
            long received = elapsed.getAsLong();
            if (bytes.length > MAX_BODY_BYTES || received - started < 0
                    || received - started >= TimeUnit.MILLISECONDS.toNanos(DEADLINE_MILLIS)) {
                throw new IOException("UTC deadline or body limit exceeded");
            }
            Map<String, String> values = parse(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
            try {
                if (!BackendReplyClock.PROPOSED_CONTRACT.equals(values.get("contract"))
                        || !requestId.equals(values.get("requestId")) || !values.get("utc").endsWith("Z")) {
                    throw new IOException("Invalid UTC contract/echo");
                }
                Instant utc = Instant.parse(values.get("utc"));
                if (utc.isBefore(Instant.EPOCH)) throw new IOException("Invalid UTC instant");
                utc.toEpochMilli();
                return new BackendReplyClock.Reading(values.get("contract"), requestId, utc, received);
            } catch (RuntimeException invalid) { throw new IOException("Invalid UTC instant", invalid); }
        }
    }

    private static Map<String, String> parse(String body) throws IOException {
        Map<String, String> fields = new HashMap<>();
        try (JsonReader reader = new JsonReader(new StringReader(body))) {
            reader.setLenient(false);
            reader.beginObject();
            while (reader.hasNext()) {
                String key = reader.nextName();
                if (!(key.equals("contract") || key.equals("requestId") || key.equals("utc"))
                        || fields.containsKey(key) || reader.peek() != JsonToken.STRING) {
                    throw new IOException("Invalid UTC JSON fields");
                }
                fields.put(key, reader.nextString());
            }
            reader.endObject();
            if (fields.size() != 3 || reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Invalid UTC JSON");
            return fields;
        } catch (IllegalStateException invalid) { throw new IOException("Invalid UTC JSON", invalid); }
    }
}
