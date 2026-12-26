package com.socialpilot.app.data.ai.image;

import org.junit.Test;

import com.socialpilot.app.domain.contract.ai.ImageTokenPrice;
import com.socialpilot.app.domain.contract.ai.PriceSheet;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Currency;

import static org.junit.Assert.*;

public class ImageTokenUsageTest {
    private static final String SAMPLE = "{\"input_tokens\":100,\"output_tokens\":1000,"
            + "\"total_tokens\":1100,\"input_tokens_details\":{\"text_tokens\":100,\"image_tokens\":0}";

    private ImageTokenUsage read(String fields) {
        ImageProvider.Response result = OpenAiImageProvider.parse(
                "{\"data\":[{\"b64_json\":\"AQ==\"}],\"usage\":" + fields + "}}");
        assertEquals(ImageProvider.Response.Outcome.SUCCEEDED, result.outcome);
        return result.breakdown;
    }

    private static Long micros(ImageTokenUsage tokens, BigDecimal text, BigDecimal image, BigDecimal output) {
        var cost = new PriceSheet(Currency.getInstance("USD"), text, text, output, null,
                new ImageTokenPrice(image, "low", Collections.singletonMap("1024x1024", 1)), "r", "s", "t")
                .imageTokenCost(tokens.textIn, tokens.imageIn, tokens.imageOut);
        return cost == null ? null : cost.micros;
    }

    @Test public void imageOnlyAndExplicitOutputReconcile() {
        assertEquals(Long.valueOf(30500), micros(read(SAMPLE),
                BigDecimal.valueOf(5), BigDecimal.valueOf(8), BigDecimal.valueOf(30)));
        ImageTokenUsage mixed = read(SAMPLE.replace("100,\"image_tokens\":0", "90,\"image_tokens\":10")
                + ",\"output_tokens_details\":{\"image_tokens\":1000,\"text_tokens\":0}");
        assertEquals(Long.valueOf(30530), micros(mixed,
                BigDecimal.valueOf(5), BigDecimal.valueOf(8), BigDecimal.valueOf(30)));
        BigDecimal rate = new BigDecimal("0.0001");
        assertEquals(Long.valueOf(1), micros(mixed, rate, rate, rate));
        assertNull(micros(mixed, rate, rate, BigDecimal.valueOf(Long.MAX_VALUE)));
    }

    @Test public void rejectAmbiguousUsageWithoutLosingImage() {
        assertNull(read(SAMPLE.replace("1100", "1099")));
        assertNull(read(SAMPLE.replace("total_tokens", "unknown")));
        assertNull(read(SAMPLE.replace("image_tokens", "cached_tokens")));
        assertNull(read(SAMPLE.replace(":0}", ":1}")));
        assertNull(read(SAMPLE.replace(":0}", ":0.1}")));
        assertNull(read(SAMPLE.replace(":0}", ":\"0\"}")));
        assertNull(read(SAMPLE.replace(":0}", ":0,\"cached_tokens\":5}")));
        assertNull(read(SAMPLE + ",\"output_tokens_details\":null"));
        assertNull(read(SAMPLE + ",\"output_tokens_details\":{\"image_tokens\":999}"));
        assertNull(read(SAMPLE + ",\"output_tokens_details\":{\"image_tokens\":1000,\"text_tokens\":1}"));
    }
}
