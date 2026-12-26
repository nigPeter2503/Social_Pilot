package com.socialpilot.app.data.ai;

import static com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.SUPPORTED;
import static com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.UNSUPPORTED;

import com.socialpilot.app.domain.contract.AiProvider;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.ModelCapabilities;
import java.util.Collections;
import okhttp3.HttpUrl;

/** Opens the real HTTP adapter on a loopback server for tests outside this package. */
public final class HttpFixtures {
    private HttpFixtures() { }

    public static AiProvider gemini(HttpUrl endpoint, String model) {
        return new GeminiAiProvider(endpoint, () -> "mock-credential", Collections.singletonList(
                new ModelCapabilities(AiRequest.Provider.GEMINI, model, SUPPORTED, SUPPORTED,
                        UNSUPPORTED, SUPPORTED, 4096)), 5_000);
    }
}
