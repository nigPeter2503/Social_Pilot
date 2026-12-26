package com.socialpilot.oauth.api;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import com.fasterxml.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "socialpilot.runtime.utc-enabled=true",
        "socialpilot.facebook.app-id=1650819950076669",
        "socialpilot.facebook.app-secret=test-only-placeholder",
        "socialpilot.facebook.redirect-uri=https://test-tunnel.example/api/oauth/facebook/callback",
        "socialpilot.facebook.target-page-id=1234567890"
})
@AutoConfigureMockMvc
class RuntimeUtcEnabledIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @Test void applicationExposesEnabledContract() throws Exception {
        String id = "f4fa218f-36ce-4bb2-8796-546872101a68";
        var result = mvc.perform(get("/api/runtime/utc").param("requestId", id))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.contract").value("reply-utc/1-proposal"))
                .andExpect(jsonPath("$.requestId").value(id)).andReturn();
        Instant utc = Instant.parse(json.readTree(result.getResponse().getContentAsString()).get("utc").asText());
        assertFalse(utc.isBefore(Instant.EPOCH));
    }
}
