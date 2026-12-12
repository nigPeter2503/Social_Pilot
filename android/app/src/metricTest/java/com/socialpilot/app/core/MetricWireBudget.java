package com.socialpilot.app.core;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.*;

/** Test harness only. Counters distinguish admission, network attempts and headers actually sent. */
public final class MetricWireBudget {
    private final int limit;
    private final HttpUrl approved;
    public final AtomicInteger admittedOperations = new AtomicInteger();
    public final AtomicInteger networkAttempts = new AtomicInteger();
    public final AtomicInteger sentRequests = new AtomicInteger();

    public MetricWireBudget(int limit, HttpUrl approved) {
        if (limit <= 0) throw new IllegalArgumentException("Positive approved budget required");
        this.limit = limit;
        this.approved = approved;
    }

    private void target(Request request) throws IOException {
        if (!"GET".equals(request.method()) || !approved.equals(request.url()))
            throw new IOException("SP-045 request target rejected");
    }

    private void reserve(AtomicInteger count) throws IOException {
        int before;
        do {
            before = count.get();
            if (before >= limit) throw new IOException("SP-045 request budget exhausted");
        } while (!count.compareAndSet(before, before + 1));
    }

    public OkHttpClient client() {
        return new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                .addInterceptor(chain -> { target(chain.request()); reserve(admittedOperations); return chain.proceed(chain.request()); })
                .addNetworkInterceptor(chain -> { target(chain.request()); reserve(networkAttempts); return chain.proceed(chain.request()); })
                .eventListener(new EventListener() {
                    @Override public void requestHeadersEnd(Call call, Request request) { sentRequests.incrementAndGet(); }
                }).build();
    }
}
