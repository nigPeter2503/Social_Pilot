package com.socialpilot.oauth.api;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Candidate time source; deployment and clock trust must be established separately. */
@RestController
public final class RuntimeUtcController {
    private static final String CONTRACT = "reply-utc/1-proposal";
    private final Clock clock;
    private final boolean enabled;

    @Autowired
    public RuntimeUtcController(@Value("${socialpilot.runtime.utc-enabled:false}") boolean enabled) {
        this(Clock.systemUTC(), enabled);
    }

    RuntimeUtcController(Clock clock, boolean enabled) {
        this.clock = clock;
        this.enabled = enabled;
    }

    @GetMapping("/api/runtime/utc")
    public ResponseEntity<Map<String, String>> utc(@RequestParam MultiValueMap<String, String> params) {
        if (!enabled) {
            return response(HttpStatus.SERVICE_UNAVAILABLE, Map.of("code", "UTC_DISABLED"));
        }
        List<String> ids = params.get("requestId");
        if (params.size() != 1 || ids == null || ids.size() != 1 || !canonicalUuid(ids.get(0))) {
            return response(HttpStatus.BAD_REQUEST, Map.of("code", "INVALID_REQUEST"));
        }
        try {
            Instant now = clock.instant();
            if (now == null || now.isBefore(Instant.EPOCH)) {
                return response(HttpStatus.SERVICE_UNAVAILABLE, Map.of("code", "CLOCK_UNAVAILABLE"));
            }
            now.toEpochMilli();
            return response(HttpStatus.OK, Map.of("contract", CONTRACT, "requestId", ids.get(0),
                    "utc", now.toString()));
        } catch (RuntimeException unavailable) {
            return response(HttpStatus.SERVICE_UNAVAILABLE, Map.of("code", "CLOCK_UNAVAILABLE"));
        }
    }

    private static boolean canonicalUuid(String value) {
        if (value == null || value.length() != 36) return false;
        try {
            return UUID.fromString(value).toString().equals(value);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static ResponseEntity<Map<String, String>> response(HttpStatus status, Map<String, String> body) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache").header("X-Content-Type-Options", "nosniff")
                .body(body);
    }
}
