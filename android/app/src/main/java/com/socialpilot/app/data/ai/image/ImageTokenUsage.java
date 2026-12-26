package com.socialpilot.app.data.ai.image;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.socialpilot.app.domain.contract.ai.AiUsage;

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
}
