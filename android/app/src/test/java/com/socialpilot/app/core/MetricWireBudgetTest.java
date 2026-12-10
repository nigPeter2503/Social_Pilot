package com.socialpilot.app.core;

import java.io.IOException;
import okhttp3.*;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Test;
import static org.junit.Assert.*;

public class MetricWireBudgetTest {
    @Test public void ownerImportHasOneExactGetAndNoInsightOrSecondOwnerRequest() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            HttpUrl owner = server.url("/v27.0/18111630677338097").newBuilder()
                    .addQueryParameter("fields", "id,owner{id}").build();
            MetricWireBudget budget = new MetricWireBudget(1, owner);
            Request insights = new Request.Builder().url(server.url(
                    "/v27.0/18111630677338097/insights?metric=reach")).build();
            assertThrows(IOException.class, () -> budget.client().newCall(insights).execute());
            server.enqueue(new MockResponse().setBody("{\"id\":\"18111630677338097\"}"));
            Request exact = new Request.Builder().url(owner).build();
            try (Response response = budget.client().newCall(exact).execute()) {
                assertEquals(200, response.code());
            }
            assertThrows(IOException.class, () -> budget.client().newCall(exact).execute());
            assertEquals(1, server.getRequestCount());
            assertEquals(1, budget.sentRequests.get());
        }
    }

    @Test public void zeroBudgetAndDifferentEndpointFailClosed() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            HttpUrl approved = server.url("/v27.0/999000000000101/insights?metric=reach");
            assertThrows(IllegalArgumentException.class, () -> new MetricWireBudget(0, approved));
            MetricWireBudget budget = new MetricWireBudget(1, approved);
            Request wrong = new Request.Builder().url(server.url("/v27.0/999000000000102/insights?metric=reach")).build();
            assertThrows(IOException.class, () -> budget.client().newCall(wrong).execute());
            assertEquals(0, budget.admittedOperations.get());
            assertEquals(0, budget.networkAttempts.get());
            assertEquals(0, server.getRequestCount());
        }
    }

    @Test public void redirectAndRetryCannotSpendOutsideOneApprovedRequest() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            HttpUrl approved = server.url("/v27.0/999000000000101/insights?metric=reach");
            server.enqueue(new MockResponse().setResponseCode(302).addHeader("Location", "/other"));
            MetricWireBudget budget = new MetricWireBudget(1, approved);
            Request request = new Request.Builder().url(approved).build();
            try (Response response = budget.client().newCall(request).execute()) { assertEquals(302, response.code()); }
            assertThrows(IOException.class, () -> budget.client().newCall(request).execute());
            assertEquals(1, server.getRequestCount());
            assertEquals(1, budget.admittedOperations.get());
            assertEquals(1, budget.networkAttempts.get());
            assertEquals(1, budget.sentRequests.get());
        }
    }
}
