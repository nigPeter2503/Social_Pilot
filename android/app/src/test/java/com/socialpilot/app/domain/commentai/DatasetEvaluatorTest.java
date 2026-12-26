package com.socialpilot.app.domain.commentai;
import static org.junit.Assert.*;
import com.google.gson.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
public class DatasetEvaluatorTest {
    @Test public void sixtyRowsKnownMistakesAndErrorsRemainAccountedFor() throws Exception {
        Path root = Paths.get("../../docs/evidence/sp-043");
        JsonObject data = JsonParser.parseString(new String(Files.readAllBytes(root.resolve("dataset60.json")), StandardCharsets.UTF_8)).getAsJsonObject();
        Map<String, CommentResponse.Label> gold = new LinkedHashMap<>();
        for (JsonElement e : data.getAsJsonArray("samples")) {
            JsonObject row = e.getAsJsonObject();
            assertNull(gold.put(row.get("sampleId").getAsString(), CommentResponse.Label.valueOf(row.get("expectedLabel").getAsString())));
        }
        String digest = okio.ByteString.of(java.security.MessageDigest.getInstance("SHA-256")
                .digest(Files.readAllBytes(root.resolve("dataset60.json")))).hex();
        assertEquals(JsonParser.parseString(new String(Files.readAllBytes(root.resolve("dataset-lock.json")), StandardCharsets.UTF_8)).getAsJsonObject().get("sha256").getAsString(), digest);
        Map<String, String> predictions = new LinkedHashMap<>();
        JsonObject canned = JsonParser.parseString(new String(Files.readAllBytes(root.resolve("canned-predictions.json")), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("predictions");
        for (String id : canned.keySet()) predictions.put(id, canned.get(id).getAsString());
        ClassificationEvaluator.Result r = ClassificationEvaluator.evaluate(gold, predictions);
        assertEquals(60, gold.size()); assertEquals(60, r.valid); assertEquals(0, r.errors); assertEquals(3, r.wrong);
        int total = 0, offDiagonal = 0;
        for (int i = 0; i < 5; i++) for (int j = 0; j < 5; j++) { total += r.matrix[i][j]; if (i != j) offDiagonal += r.matrix[i][j]; }
        assertEquals(60, total); assertEquals(3, offDiagonal);
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("kind", "MO_PHONG_BOOKKEEPING_ONLY"); evidence.put("datasetSha256", digest);
        evidence.put("valid", r.valid); evidence.put("errors", r.errors); evidence.put("wrong", r.wrong);
        evidence.put("matrix", r.matrix); evidence.put("results", r.rows);
        Files.write(Paths.get("build/sp043-evaluation.json"), new GsonBuilder().setPrettyPrinting().create().toJson(evidence).getBytes(StandardCharsets.UTF_8));
        predictions.put("SP043-001", "PROVIDER_ERROR"); predictions.remove("SP043-002");
        r = ClassificationEvaluator.evaluate(gold, predictions); assertEquals(58, r.valid); assertEquals(2, r.errors);
        total = 0; for (int[] row : r.matrix) for (int value : row) total += value;
        assertEquals(58, total); assertEquals(60, r.valid + r.errors);
    }
}
