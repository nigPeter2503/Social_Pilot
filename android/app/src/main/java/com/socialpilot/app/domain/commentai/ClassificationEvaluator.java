package com.socialpilot.app.domain.commentai;

import java.util.*;

/** Counts predictions by sample ID; absent/invalid rows remain errors, never a sixth label. */
public final class ClassificationEvaluator {
    public static final class Result {
        public final int[][] matrix = new int[5][5];
        public final Map<String, String> rows = new LinkedHashMap<>();
        public int valid, errors, wrong;
    }
    private ClassificationEvaluator() {}
    public static Result evaluate(Map<String, CommentResponse.Label> gold, Map<String, String> predictions) {
        if (!gold.keySet().containsAll(predictions.keySet())) throw new IllegalArgumentException("unknown prediction ID");
        Result result = new Result();
        for (Map.Entry<String, CommentResponse.Label> row : gold.entrySet()) {
            CommentResponse.Label predicted;
            try { predicted = CommentResponse.Label.valueOf(predictions.get(row.getKey())); }
            catch (RuntimeException invalid) { result.errors++; result.rows.put(row.getKey(), "ERROR"); continue; }
            result.valid++; result.matrix[row.getValue().ordinal()][predicted.ordinal()]++;
            boolean correct = row.getValue() == predicted;
            if (!correct) result.wrong++;
            result.rows.put(row.getKey(), correct ? "CORRECT" : "WRONG");
        }
        return result;
    }
}
