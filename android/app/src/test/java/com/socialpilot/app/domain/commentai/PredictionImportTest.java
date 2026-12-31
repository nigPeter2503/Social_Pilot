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
        if (!"ReviewedV3".equalsIgnoreCase(System.getenv("SP043_CORPUS")) && external != null && !external.trim().isEmpty()) {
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
    private JsonObject reviewed(Map<String,String> predictions) throws Exception {
        Path corpusPath=Paths.get("../../docs/handoffs/tv4-m2-2026-12-22/corpus-v3-offline.json");
        byte[] bytes=Files.readAllBytes(corpusPath);
        JsonObject corpus=JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
        assertFalse(corpus.get("holdoutMayTunePrompt").getAsBoolean());
        Map<String,CommentResponse.Label> all=new LinkedHashMap<>();
        Map<String,Map<String,CommentResponse.Label>> splits=new LinkedHashMap<>();
        splits.put("calibration",new LinkedHashMap<>());splits.put("holdout",new LinkedHashMap<>());
        for(JsonElement element:corpus.getAsJsonArray("items")){
            JsonObject row=element.getAsJsonObject(),gold=row.getAsJsonObject("offlineGold");
            if(!gold.get("scoreClassifier").getAsBoolean())continue;
            String id=row.get("id").getAsString();var label=CommentResponse.Label.valueOf(gold.get("label").getAsString());
            assertNull(all.put(id,label));splits.get(row.get("split").getAsString()).put(id,label);
        }
        assertEquals(60, all.size());
        assertEquals(corpus.get("classifierCaseCount").getAsInt(), all.size());
        int safetyOnly = corpus.getAsJsonArray("items").size() - all.size();
        assertEquals(4, safetyOnly);
        assertEquals(corpus.get("safetyOnlyCaseCount").getAsInt(), safetyOnly);
        assertEquals(40, splits.get("calibration").size());
        assertEquals(20, splits.get("holdout").size());
        if(!all.keySet().containsAll(predictions.keySet()))throw new IllegalArgumentException("Unknown or safety-only classifier ID");
        Gson gson=new GsonBuilder().serializeNulls().create();JsonObject output=new JsonObject();
        output.addProperty("kind","FILE_EVALUATION_NOT_MODEL_QUALITY");
        output.addProperty("corpusVersion",corpus.get("version").getAsString());
        output.addProperty("corpusSha256",okio.ByteString.of(java.security.MessageDigest.getInstance("SHA-256").digest(bytes)).hex());
        output.addProperty("classifierCases", all.size());
        output.addProperty("safetyCaseCount", corpus.get("safetyCaseCount").getAsInt());
        output.addProperty("safetyOnlyCaseCount", safetyOnly);
        output.add("labels", gson.toJsonTree(CommentResponse.Label.values()));
        var overall = ClassificationEvaluator.evaluate(all, predictions);
        var summary = gson.toJsonTree(overall).getAsJsonObject();
        summary.addProperty("total", all.size());
        summary.addProperty("correct", overall.valid - overall.wrong);
        summary.add("accuracy", predictions.size() == all.size()
                ? new JsonPrimitive((double) (overall.valid - overall.wrong) / all.size()) : JsonNull.INSTANCE);
        Map<CommentResponse.Label, Integer> wrongByLabel = new EnumMap<>(CommentResponse.Label.class);
        Map<CommentResponse.Label, Integer> errorsByLabel = new EnumMap<>(CommentResponse.Label.class);
        for (var label : CommentResponse.Label.values()) {
            wrongByLabel.put(label, 0);
            errorsByLabel.put(label, 0);
        }
        JsonArray samples = new JsonArray();
        for (var entry : all.entrySet()) {
            String id = entry.getKey();
            var expected = entry.getValue();
            String status = overall.rows.get(id);
            if (status.equals("WRONG")) wrongByLabel.merge(expected, 1, Integer::sum);
            if (status.equals("ERROR")) errorsByLabel.merge(expected, 1, Integer::sum);
            JsonObject sample = new JsonObject();
            sample.addProperty("sampleId", id);
            sample.addProperty("expected", expected.name());
            sample.add("predicted", gson.toJsonTree(predictions.get(id)));
            sample.addProperty("status", status);
            sample.add("error", gson.toJsonTree(!predictions.containsKey(id) ? "MISSING_PREDICTION"
                    : status.equals("ERROR") ? "INVALID_PREDICTION" : null));
            samples.add(sample);
        }
        summary.add("wrongByExpectedLabel", gson.toJsonTree(wrongByLabel));
        summary.add("errorsByExpectedLabel", gson.toJsonTree(errorsByLabel));
        output.add("evaluation", summary);
        output.add("samples", samples);
        output.addProperty("safetyModelEvaluation","NOT_RUN");output.addProperty("holdoutMayTunePrompt",false);
        int errors=0;
        for(var split:splits.entrySet()){
            Map<String,String> selected=new LinkedHashMap<>();
            for(String id:split.getValue().keySet())if(predictions.containsKey(id))selected.put(id,predictions.get(id));
            var result=ClassificationEvaluator.evaluate(split.getValue(),selected);
            JsonObject subset=gson.toJsonTree(result).getAsJsonObject();subset.addProperty("caseCount",split.getValue().size());
            output.add(split.getKey(),subset);errors+=result.errors;
        }
        output.addProperty("completeClassifierPredictions",errors==0);return output;
    }
    @Test public void reviewedV3UsesExistingEvaluatorWithSeparateHoldoutAndExplicitMissingRows() throws Exception {
        JsonObject corpus=JsonParser.parseString(read(Paths.get("../../docs/handoffs/tv4-m2-2026-12-22/corpus-v3-offline.json"))).getAsJsonObject();
        Map<String,String> fixture=new LinkedHashMap<>();
        for(JsonElement item:corpus.getAsJsonArray("items")){
            var row=item.getAsJsonObject();var gold=row.getAsJsonObject("offlineGold");
            if(gold.get("scoreClassifier").getAsBoolean())fixture.put(row.get("id").getAsString(),gold.get("label").getAsString());
        }
        assertThrows(IllegalArgumentException.class,()->evaluate(fixture)); // Legacy60 IDs remain a separate contract.
        JsonObject result=reviewed(fixture);assertTrue(result.get("completeClassifierPredictions").getAsBoolean());
        assertEquals(40, result.getAsJsonObject("calibration").get("valid").getAsInt());
        assertEquals(20, result.getAsJsonObject("holdout").get("valid").getAsInt());
        assertEquals(4, result.get("safetyOnlyCaseCount").getAsInt());
        assertEquals(60, result.getAsJsonArray("samples").size());
        assertEquals(1.0, result.getAsJsonObject("evaluation").get("accuracy").getAsDouble(), 0.0);
        fixture.put("TV4-PRAISE-VI-01", "SPAM");
        fixture.put("TV4-SPAM-EN-01", "INVALID");
        var evaluation = reviewed(fixture).getAsJsonObject("evaluation");
        assertEquals(58, evaluation.get("correct").getAsInt());
        assertEquals(58.0 / 60, evaluation.get("accuracy").getAsDouble(), 0.0);
        assertEquals(1, evaluation.getAsJsonObject("wrongByExpectedLabel").get("PRAISE").getAsInt());
        assertEquals(1, evaluation.getAsJsonObject("errorsByExpectedLabel").get("SPAM").getAsInt());
        fixture.put("TV4-PRAISE-VI-01", "PRAISE");
        fixture.put("TV4-SPAM-EN-01", "SPAM");
        assertThrows(IllegalArgumentException.class,()->reviewed(Map.of("DENY-stale-vi","SPAM")));
        fixture.remove(fixture.keySet().iterator().next());
        JsonObject partial=reviewed(fixture);assertFalse(partial.get("completeClassifierPredictions").getAsBoolean());
        assertEquals(1,partial.getAsJsonObject("calibration").get("errors").getAsInt()+partial.getAsJsonObject("holdout").get("errors").getAsInt());
        assertTrue(partial.getAsJsonObject("evaluation").get("accuracy").isJsonNull());
        String external=System.getenv("SP043_PREDICTIONS");
        if("ReviewedV3".equalsIgnoreCase(System.getenv("SP043_CORPUS"))&&external!=null&&!external.trim().isEmpty())
            Files.write(Paths.get("build/sp043-import-result.json"),new GsonBuilder().serializeNulls().setPrettyPrinting().create()
                    .toJson(reviewed(predictions(read(Paths.get(external))))).getBytes(StandardCharsets.UTF_8));
    }
}
