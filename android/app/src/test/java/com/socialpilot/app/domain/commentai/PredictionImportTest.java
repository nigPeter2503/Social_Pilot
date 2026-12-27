package com.socialpilot.app.domain.commentai;

import com.google.gson.*;
import com.google.gson.stream.*;
import java.io.StringReader;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** File-only entry to the existing evaluator. It never executes a model. */
public class PredictionImportTest {
    private final Path root = Paths.get("../../docs/evidence/sp-043");
    private String read(Path p) throws Exception { return new String(Files.readAllBytes(p), StandardCharsets.UTF_8); }
    private Map<String, String> predictions(String text) throws Exception {
        Map<String, String> values = new LinkedHashMap<>();
        JsonReader reader = new JsonReader(new StringReader(text)); reader.setLenient(false);
        reader.beginObject();
        if (!reader.hasNext() || !reader.nextName().equals("predictions")) throw new IllegalArgumentException("predictions object required");
        reader.beginObject();
        while (reader.hasNext()) {
            String id = reader.nextName();
            if (values.containsKey(id)) throw new IllegalArgumentException("duplicate sample ID " + id);
            if (reader.peek() == JsonToken.STRING) values.put(id, reader.nextString());
            else { reader.skipValue(); values.put(id, "INVALID_TYPE"); }
        }
        reader.endObject(); reader.endObject();
        if (reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("trailing data");
        return values;
    }
    private JsonObject evaluate(Map<String, String> predictions) throws Exception {
        byte[] bytes = Files.readAllBytes(root.resolve("dataset60.json"));
        String digest = okio.ByteString.of(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)).hex();
        assertEquals(JsonParser.parseString(read(root.resolve("dataset-lock.json"))).getAsJsonObject().get("sha256").getAsString(), digest);
        Map<String, CommentResponse.Label> gold = new LinkedHashMap<>();
        for (JsonElement item : JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("samples")) {
            JsonObject row = item.getAsJsonObject();
            assertNull(gold.put(row.get("sampleId").getAsString(), CommentResponse.Label.valueOf(row.get("expectedLabel").getAsString())));
        }
        ClassificationEvaluator.Result result = ClassificationEvaluator.evaluate(gold, predictions);
        int sum = 0, off = 0;
        for (int i = 0; i < 5; i++) for (int j = 0; j < 5; j++) { sum += result.matrix[i][j]; if (i != j) off += result.matrix[i][j]; }
        assertEquals(60, gold.size()); assertEquals(60, sum + result.errors); assertEquals(result.valid, sum); assertEquals(result.wrong, off);
        JsonObject output = new JsonObject(); Gson gson = new GsonBuilder().serializeNulls().create();
        output.addProperty("kind", "FILE_EVALUATION_NOT_MODEL_QUALITY"); output.addProperty("datasetSha256", digest);
        output.add("labels", gson.toJsonTree(CommentResponse.Label.values()));
        output.add("evaluation", gson.toJsonTree(result)); output.addProperty("total", 60);
        output.addProperty("matrixSum", sum); output.addProperty("offDiagonal", off);
        JsonArray rows = new JsonArray();
        for (String id : gold.keySet()) {
            JsonObject row = new JsonObject(); String predicted = predictions.get(id);
            row.addProperty("sampleId", id); row.addProperty("expected", gold.get(id).name());
            row.add("predicted", gson.toJsonTree(predicted)); row.addProperty("status", result.rows.get(id));
            row.add("error", gson.toJsonTree(!predictions.containsKey(id) ? "MISSING_PREDICTION" :
                    result.rows.get(id).equals("ERROR") ? "INVALID_PREDICTION" : null)); rows.add(row);
        }
        output.add("samples", rows); return output;
    }
    @Test public void cannedImportAndOptionalExternalFileUseExistingEvaluator() throws Exception {
        JsonObject cannedFile = JsonParser.parseString(read(root.resolve("canned-predictions.json"))).getAsJsonObject();
        JsonObject cannedInput = new JsonObject(); cannedInput.add("predictions", cannedFile.get("predictions"));
        Map<String, String> canned = predictions(cannedInput.toString());
        JsonObject result = evaluate(canned);
        assertEquals(3, result.get("offDiagonal").getAsInt());
        Files.write(Paths.get("build/sp043-import-canned.json"), new GsonBuilder().serializeNulls().setPrettyPrinting().create().toJson(result).getBytes(StandardCharsets.UTF_8));
        String external = System.getenv("SP043_PREDICTIONS");
        if (external != null && !external.trim().isEmpty()) {
            JsonObject actual = evaluate(predictions(read(Paths.get(external))));
            Files.write(Paths.get("build/sp043-import-result.json"), new GsonBuilder().serializeNulls().setPrettyPrinting().create().toJson(actual).getBytes(StandardCharsets.UTF_8));
        }
        canned.remove("SP043-001"); canned.put("SP043-002", "bad-label");
        JsonObject errors = evaluate(canned);
        assertEquals(2, errors.getAsJsonObject("evaluation").get("errors").getAsInt());
        assertEquals(60, errors.getAsJsonArray("samples").size());
    }
    @Test public void malformedDuplicateAndUnknownInputsAreRejected() throws Exception {
        for (String text : List.of("{\"predictions\":{\"x\":\"PRAISE\",\"x\":\"SPAM\"}}",
                "{\"predictions\":{}} {}", "{\"predictions\":{},\"extra\":1}")) {
            try { predictions(text); fail(text); } catch (IllegalArgumentException | IllegalStateException | java.io.IOException expected) { }
        }
        assertThrows(IllegalArgumentException.class, () -> evaluate(Map.of("unknown", "SPAM")));
        JsonObject wrongType = evaluate(predictions("{\"predictions\":{\"SP043-001\":7}}"));
        assertEquals(60, wrongType.getAsJsonObject("evaluation").get("errors").getAsInt());
    }
}
