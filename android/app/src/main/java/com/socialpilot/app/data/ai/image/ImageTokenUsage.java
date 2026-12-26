package com.socialpilot.app.data.ai.image;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.socialpilot.app.domain.contract.ai.AiUsage;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Image-only output. An incomplete breakdown must never be treated as a free generation. */
final class ImageTokenUsage {
    final long textIn;
    final long imageIn;
    final long imageOut;

    private ImageTokenUsage(long textIn, long imageIn, long imageOut) {
        this.textIn = textIn;
        this.imageIn = imageIn;
        this.imageOut = imageOut;
    }

    static ImageTokenUsage parse(JsonElement raw, AiUsage summary) {
        if (summary.state != AiUsage.State.REPORTED || raw == null || !raw.isJsonObject()) return null;
        JsonObject usage = raw.getAsJsonObject();
        JsonElement details = usage.get("input_tokens_details");
        if (details == null || !details.isJsonObject()) return null;
        JsonObject input = details.getAsJsonObject();
        Long text = OpenAiImageProvider.number(input, "text_tokens");
        Long images = OpenAiImageProvider.number(input, "image_tokens");
        if (input.size() != 2 || text == null || images == null
                || summary.inputTokens - text != images.longValue()
                || summary.totalTokens - summary.inputTokens != summary.outputTokens.longValue()
                || summary.outputTokens == 0L) return null;
        JsonElement output = usage.get("output_tokens_details");
        if (output != null) {
            if (!output.isJsonObject()) return null;
            JsonObject fields = output.getAsJsonObject();
            if (!summary.outputTokens.equals(OpenAiImageProvider.number(fields, "image_tokens"))) return null;
            if (fields.has("text_tokens")) {
                if (fields.size() != 2 || !Long.valueOf(0).equals(
                        OpenAiImageProvider.number(fields, "text_tokens"))) return null;
            } else if (fields.size() != 1) return null;
        }
        return new ImageTokenUsage(text, images, summary.outputTokens);
    }

    /** Offline reconciliation only. Rates in currency units per million tokens, rounded once. */
    Long estimateMicros(BigDecimal textRate, BigDecimal imageRate, BigDecimal outputRate) {
        if (textRate == null || imageRate == null || outputRate == null
                || textRate.signum() < 0 || imageRate.signum() < 0 || outputRate.signum() < 0) return null;
        try {
            return textRate.multiply(BigDecimal.valueOf(textIn))
                    .add(imageRate.multiply(BigDecimal.valueOf(imageIn)))
                    .add(outputRate.multiply(BigDecimal.valueOf(imageOut)))
                    .setScale(0, RoundingMode.CEILING).longValueExact();
        } catch (ArithmeticException overflow) {
            return null;
        }
    }
}
