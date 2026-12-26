package com.socialpilot.oauth.api;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RuntimeUtcControllerTest {
    private static final String PATH = "/api/runtime/utc";
    private static final String ID = "f4fa218f-36ce-4bb2-8796-546872101a68";
    private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");

    private MockMvc mvc(Clock clock) {
        return MockMvcBuilders.standaloneSetup(new RuntimeUtcController(clock, true)).build();
    }

    @Test void disabledEndpointDoesNotExposeReading() throws Exception {
        MockMvcBuilders.standaloneSetup(new RuntimeUtcController(Clock.fixed(NOW, ZoneOffset.UTC), false)).build()
                .perform(get(PATH).param("requestId", ID)).andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.code").value("UTC_DISABLED"));
    }

    @Test void returnsClockReadingBoundToRequestAndDisablesCaching() throws Exception {
        mvc(Clock.fixed(NOW, ZoneOffset.UTC)).perform(get(PATH).param("requestId", ID))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("Pragma", "no-cache"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(jsonPath("$.contract").value("reply-utc/1-proposal"))
                .andExpect(jsonPath("$.requestId").value(ID))
                .andExpect(jsonPath("$.utc").value(NOW.toString()))
                .andExpect(jsonPath("$.*", org.hamcrest.Matchers.hasSize(3)));
    }

    @Test void rejectsMissingMalformedDuplicateAndUnexpectedParameters() throws Exception {
        MockMvc mvc = mvc(Clock.fixed(NOW, ZoneOffset.UTC));
        for (var request : new org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder[] {
                get(PATH), get(PATH).param("requestId", "not-a-uuid"),
                get(PATH).param("requestId", ID, ID), get(PATH).param("requestId", ID).param("utc", NOW.toString()),
                get(PATH).param("requestId", ID.toUpperCase()) }) {
            mvc.perform(request).andExpect(status().isBadRequest())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                    .andExpect(content().string(not(org.hamcrest.Matchers.containsString(ID))));
        }
    }

    @Test void rejectsUnrepresentableAndPreEpochClockReadings() throws Exception {
        for (Instant invalid : new Instant[] {Instant.ofEpochMilli(-1), Instant.MAX}) {
            mvc(Clock.fixed(invalid, ZoneOffset.UTC)).perform(get(PATH).param("requestId", ID))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.code").value("CLOCK_UNAVAILABLE"));
        }
    }

    @Test void producesFreshReadingForEachRequest() throws Exception {
        var moving = new Clock() {
            private long count;
            public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            public Clock withZone(java.time.ZoneId zone) { return this; }
            public Instant instant() { return NOW.plusSeconds(count++); }
        };
        MockMvc mvc = mvc(moving);
        mvc.perform(get(PATH).param("requestId", ID)).andExpect(jsonPath("$.utc").value(NOW.toString()));
        mvc.perform(get(PATH).param("requestId", ID)).andExpect(jsonPath("$.utc").value(NOW.plusSeconds(1).toString()));
    }
}
