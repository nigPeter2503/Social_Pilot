package com.socialpilot.app.data.ai.image;

import static com.socialpilot.app.domain.contract.ai.ModelCapabilities.Support.*;
import static org.junit.Assert.*;

import com.socialpilot.app.data.ai.ModelRegistryParser;
import com.socialpilot.app.data.ai.ModelSelectionStore;
import com.socialpilot.app.domain.agent.ChannelPlatform;
import com.socialpilot.app.domain.agent.ChannelTarget;
import com.socialpilot.app.domain.agent.ImageAsset;
import com.socialpilot.app.domain.agent.ImageSpec;
import com.socialpilot.app.domain.contract.ai.AiCostEstimate;
import com.socialpilot.app.domain.contract.ai.AiRequest;
import com.socialpilot.app.domain.contract.ai.AiTaskType;
import com.socialpilot.app.domain.contract.ai.ImageTokenPrice;
import com.socialpilot.app.domain.contract.ai.ModelCapabilities;
import com.socialpilot.app.domain.contract.ai.ModelEntry;
import com.socialpilot.app.domain.contract.ai.ModelRegistry;
import com.socialpilot.app.domain.contract.ai.PriceSheet;
import com.socialpilot.app.domain.contract.ai.UsageRecord;
import com.socialpilot.app.testing.MemoryPreferences;
import com.socialpilot.app.testing.RecordingBudget;
import java.io.File;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Currency;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okio.ByteString;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Real HTTP adapter against labelled responses; rates and output caps are fixtures. */
public final class ImageTokenSettlementTest {
    private static final BigDecimal TEXT = BigDecimal.valueOf(5), IMAGE = BigDecimal.valueOf(8),
            OUTPUT = BigDecimal.valueOf(30);
    private final MockWebServer server = new MockWebServer();
    private final RecordingBudget budget = new RecordingBudget();
    private File dir;

    @Before public void setUp() throws Exception {
        dir = Files.createTempDirectory("image-tokens").toFile();
        server.start();
    }

    @After public void tearDown() throws Exception {
        server.close();
        for (File file : dir.listFiles()) file.delete();
        dir.delete();
    }

    private static PriceSheet price(int outputCap) {
        return new PriceSheet(Currency.getInstance("USD"), TEXT, TEXT, OUTPUT, null,
                new ImageTokenPrice(IMAGE, "low", Collections.singletonMap("1024x1024", outputCap)),
                "fixture", "fixture", "2026-12-26T00:00:00Z");
    }

    private ImageService.Result run(PriceSheet price, String size, ImageProvider provider) throws Exception {
        ModelEntry entry = new ModelEntry(new ModelCapabilities(AiRequest.Provider.OPENAI, "fixture-image",
                UNSUPPORTED, UNSUPPORTED, SUPPORTED, SUPPORTED, 1), EnumSet.of(AiTaskType.IMAGE),
                ModelEntry.Verification.VERIFIED, price, "fixture");
        ModelSelectionStore selections = new ModelSelectionStore(new MemoryPreferences(),
                new ModelRegistry("fixture", Collections.singletonList(entry)));
        selections.select(AiTaskType.IMAGE, entry);
        Map<AiRequest.Provider, ImageProvider> providers = new EnumMap<>(AiRequest.Provider.class);
        providers.put(AiRequest.Provider.OPENAI, provider);
        ImageService service = new ImageService(selections, providers, p -> true, budget, new ImageStore(dir),
                (spec, headline, footer) -> ImageServiceTest.png(spec.widthPx, spec.heightPx),
                ImageServiceTest.RESIZER,
                (channel, revision) -> true, Runnable::run, () -> 1_000L);
        AtomicReference<ImageService.Result> result = new AtomicReference<>();
        service.generate(new ImageService.Request("s", new ChannelTarget("page-1", ChannelPlatform.FACEBOOK, 3),
                "image", ImageSpec.defaults(ChannelPlatform.FACEBOOK).withProviderSize(size),
                "Quán cà phê", "Khai trương", ""), result::set);
        return result.get();
    }

    private ImageProvider http() {
        return new OpenAiImageProvider(server.url("/v1/images/generations"), () -> "fake-key", 5_000);
    }

    private void respond(String usage) {
        server.enqueue(new MockResponse().setBody("{\"data\":[{\"b64_json\":\""
                + ByteString.of(ImageServiceTest.png(1024, 1024)).base64() + "\"}]" + usage + "}"));
    }

    private static String usage(long text, long output) {
        return ",\"usage\":{\"input_tokens\":" + text + ",\"output_tokens\":" + output + ",\"total_tokens\":"
                + (text + output) + ",\"input_tokens_details\":{\"text_tokens\":" + text + ",\"image_tokens\":0}}";
    }

    @Test public void reservesTheSizeCapAndSettlesTheReportedTokens() throws Exception {
        respond(usage(20, 824));
        ImageService.Result result = run(price(1_000), "1024x1024", http());
        assertEquals(ImageAsset.Kind.GENERATED, result.asset.kind);
        String body = server.takeRequest().getBody().readUtf8();
        assertTrue(body, body.contains("\"quality\":\"low\""));
        String prompt = "Quán cà phê\nStyle: " + ImageSpec.defaults(ChannelPlatform.FACEBOOK).style;
        assertEquals(5L * prompt.getBytes(StandardCharsets.UTF_8).length + 30_000, budget.lastReservedMicros);
        assertEquals(5L * 20 + 30L * 824, budget.lastSettledMicros);
        assertEquals(UsageRecord.Settlement.SETTLED, result.settlement);
        assertEquals(Long.valueOf(24_820), result.estimateMicros);
    }

    @Test public void imageWithoutACompleteBreakdownIsKeptButItsCostStaysHeld() throws Exception {
        for (String missing : new String[]{"", ",\"usage\":{\"input_tokens\":20,\"output_tokens\":824,\"total_tokens\":844}"}) {
            respond(missing);
            ImageService.Result result = run(price(1_000), "1024x1024", http());
            assertEquals(ImageService.Result.Status.READY, result.status);
            assertEquals(ImageAsset.Kind.GENERATED, result.asset.kind);
            assertEquals(UsageRecord.Settlement.UNCERTAIN, result.settlement);
            assertNull(result.estimateMicros);
        }
        assertEquals(2, budget.count("uncertain:"));
        assertEquals(0, budget.count("settle:"));
    }

    @Test public void costAboveTheReservationIsSettledInFull() throws Exception {
        respond(usage(20, 5_000));
        ImageService.Result result = run(price(100), "1024x1024", http());
        assertEquals(UsageRecord.Settlement.SETTLED, result.settlement);
        assertEquals(150_100, budget.lastSettledMicros);
        assertTrue(budget.lastSettledMicros > budget.lastReservedMicros);
    }

    @Test public void sizeWithoutASourcedCapUsesTheTemplateAndSendsNothing() throws Exception {
        ImageService.Result result = run(price(1_000), "1024x1280", http());
        assertEquals(ImageAsset.Kind.TEMPLATE, result.asset.kind);
        assertEquals("IMAGE_SIZE_UNPRICED", result.asset.fallbackReason);
        assertEquals(0, budget.count("reserve:"));
        assertEquals(0, server.getRequestCount());
    }

    @Test public void providerThatCannotPinQualityNeverSendsAndReleases() throws Exception {
        ImageService.Result result = run(price(1_000), "1024x1024", (request, size) -> {
            throw new AssertionError("quality was dropped");
        });
        assertEquals(ImageAsset.Kind.TEMPLATE, result.asset.kind);
        assertEquals("PROVIDER_PRE_DISPATCH_FAILED", result.asset.fallbackReason);
        assertEquals(UsageRecord.Settlement.RELEASED, result.settlement);
    }

    @Test public void ambiguousOrUnboundedPricesAreRejected() {
        Map<String, Integer> caps = Collections.singletonMap("1024x1024", 1_000);
        for (String quality : new String[]{null, " ", "auto", "AUTO"}) {
            assertThrows(IllegalArgumentException.class, () -> new ImageTokenPrice(IMAGE, quality, caps));
        }
        assertThrows(IllegalArgumentException.class, () -> new ImageTokenPrice(IMAGE, "low", Collections.emptyMap()));
        assertThrows(IllegalArgumentException.class,
                () -> new ImageTokenPrice(IMAGE, "low", Collections.singletonMap("1024x1024", 0)));
        assertThrows(IllegalArgumentException.class, () -> new ImageTokenPrice(IMAGE.negate(), "low", caps));
        assertThrows(IllegalArgumentException.class, () -> new PriceSheet(Currency.getInstance("USD"), TEXT, TEXT,
                OUTPUT, BigDecimal.ONE, new ImageTokenPrice(IMAGE, "low", caps), "r", "s", "t"));
    }

    /** Both presets are priced within the approved 0.05 USD per image, but the model stays blocked. */
    @Test public void shippedImageCandidatePricesBothPresetsAndStaysBlocked() throws Exception {
        ModelRegistry asset = ModelRegistryParser.parseOrEmpty(new String(Files.readAllBytes(
                Paths.get("src/main/assets/ai_model_registry.json")), StandardCharsets.UTF_8));
        ModelEntry flare = asset.find(AiRequest.Provider.OPENAI, "gpt-image-2.5-flare");
        assertEquals(ModelEntry.Block.UNVERIFIED, flare.blockFor(AiTaskType.IMAGE, 1));
        assertEquals("low", flare.price.imageTokens.quality);
        for (ChannelPlatform platform : ChannelPlatform.values()) {
            ImageSpec spec = ImageSpec.defaults(platform);
            String[] size = spec.providerSize.split("x");
            long width = Long.parseLong(size[0]);
            long height = Long.parseLong(size[1]);
            assertEquals("Same ratio, so nothing is cropped", spec.widthPx * height, spec.heightPx * width);
            assertEquals(0, width % 16 + height % 16);
            assertTrue(width * height >= 655_360 && width * height <= 8_294_400);
            AiRequest request = new AiRequest("s", "c", 1L, "image", "r", AiRequest.Provider.OPENAI,
                    flare.model(), AiRequest.Task.IMAGE, "x".repeat(4_000), 1);
            AiCostEstimate bound = flare.price.imageUpperBound(request, spec.providerSize);
            assertEquals(4_000 * 5 + 400 * 30, bound.micros);
            assertTrue(bound.micros <= 50_000);
        }
    }

    @Test public void registryReadsTokenPricesAndFailsClosedOnAFractionalCap() {
        String json = "{\"registryRevision\":\"fixture\",\"models\":[{\"provider\":\"OPENAI\",\"model\":\"m\","
                + "\"verification\":\"VERIFIED\",\"image\":\"SUPPORTED\",\"maxOutputTokens\":1,\"tasks\":[\"IMAGE\"],"
                + "\"source\":\"fixture\",\"price\":{\"currency\":\"USD\",\"uncachedInputPerMillion\":\"5\","
                + "\"cachedInputPerMillion\":\"5\",\"outputPerMillion\":\"30\",\"imageTokens\":{"
                + "\"imageInputPerMillion\":\"8\",\"quality\":\"low\",\"maxOutputTokensBySize\":{\"1024x1024\":1000}},"
                + "\"priceRevision\":\"r\",\"source\":\"s\",\"capturedAt\":\"t\"}}]}";
        ModelEntry entry = ModelRegistryParser.parseOrEmpty(json).find(AiRequest.Provider.OPENAI, "m");
        assertEquals(ModelEntry.Block.NONE, entry.blockFor(AiTaskType.IMAGE, 1));
        assertEquals(Integer.valueOf(1_000), entry.price.imageTokens.maxOutputTokens("1024x1024"));
        assertTrue(ModelRegistryParser.parseOrEmpty(json.replace(":1000}", ":1000.5}")).entries.isEmpty());
    }
}
