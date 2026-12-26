package com.socialpilot.app.domain.commentai;

import static org.junit.Assert.*;
import com.google.gson.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

public class CommentCoreTest {
    public static CommentContext context(String channel, long revision, CommentContext.Parent parent) {
        return new CommentContext("FACEBOOK", "PAGE", "account-" + channel, channel, revision,
                "local-post", "native-post", "same-native-comment", "query-v1", "POST", null, parent,
                parent == CommentContext.Parent.REPLY ? "parent-1" : null, "MO_PHONG", "v1", "c1", "t1",
                "Workshop", "When?", "friendly", "en");
    }
    public static String response(CommentContext c, boolean reply) {
        JsonObject o = new JsonObject(); o.addProperty("label", "QUESTION");
        o.addProperty("contextKey", c.key()); o.addProperty("language", c.language);
        if (reply) o.addProperty("suggestion", "Thanks, please see the workshop schedule.");
        return o.toString();
    }
    @Test public void identityIncludesScopeRevisionAndParent() {
        assertNotEquals(context("a", 1, CommentContext.Parent.ROOT).key(), context("b", 1, CommentContext.Parent.ROOT).key());
        assertNotEquals(context("a", 1, CommentContext.Parent.ROOT).key(), context("a", 2, CommentContext.Parent.ROOT).key());
        assertNotEquals(context("a", 1, CommentContext.Parent.ROOT).key(), context("a", 1, CommentContext.Parent.UNKNOWN).key());
    }
    @Test public void malformedTypesUnknownFieldsTargetAndLanguageAreRejected() {
        CommentContext c = context("a", 1, CommentContext.Parent.ROOT);
        String valid = response(c, true);
        assertNotNull(CommentResponse.parse(valid, c, true));
        for (String bad : Arrays.asList("[]", "{", valid.replace("QUESTION", "OTHER"),
                valid.replace("QUESTION", ""), valid.replace("\"QUESTION\"", "7"),
                valid.replace("\"en\"", "\"vi\""), valid.replace("\"suggestion\"", "\"target\""),
                response(context("b", 1, CommentContext.Parent.ROOT), true))) {
            try { CommentResponse.parse(bad, c, true); fail(bad); } catch (IllegalArgumentException expected) { }
        }
    }
    @Test public void reversedSuggestionsEditCancelAndCloseNeverRestoreOldText() {
        ManualReplyDraft d = new ManualReplyDraft(context("a", 1, CommentContext.Parent.ROOT));
        long a = d.generate(), b = d.generate();
        assertTrue(d.suggest(b, d.context.key(), "new")); assertFalse(d.suggest(a, d.context.key(), "old"));
        d.approve("new"); d.edit("edited"); assertFalse(d.send(c -> true, (c, t) -> { fail(); return null; }));
        d.approve("edited"); List<String> sent = new ArrayList<>();
        assertTrue(d.send(c -> true, (c, t) -> { sent.add(t); return ManualReplyDraft.Outcome.SUCCESS; }));
        assertEquals(Collections.singletonList("edited"), sent);
        assertFalse(d.send(c -> true, (c, t) -> { fail(); return null; }));
        ManualReplyDraft cancelled = new ManualReplyDraft(d.context); long op = cancelled.generate(); cancelled.cancel();
        assertFalse(cancelled.suggest(op, d.context.key(), "late"));
    }
    @Test public void permissionLossUnknownParentAndTimeoutKeepTextAndBlockRetry() {
        for (CommentContext.Parent parent : CommentContext.Parent.values()) {
            ManualReplyDraft d = new ManualReplyDraft(context("a", 1, parent)); d.edit("keep"); d.approve("keep");
            assertFalse(d.send(c -> false, (c, t) -> { fail(); return null; })); assertEquals("keep", d.text());
        }
        ManualReplyDraft d = new ManualReplyDraft(context("a", 1, CommentContext.Parent.ROOT)); d.edit("keep"); d.approve("keep");
        assertTrue(d.send(c -> true, (c, t) -> { throw new IllegalStateException("timeout after possible send"); }));
        assertEquals(ManualReplyDraft.State.UNKNOWN, d.state()); assertEquals("keep", d.text());
        assertFalse(d.send(c -> true, (c, t) -> { fail(); return null; }));
    }
    @Test public void concurrentDoubleTapClaimsOnlyOnce() throws Exception {
        ManualReplyDraft d = new ManualReplyDraft(context("a", 1, CommentContext.Parent.ROOT)); d.edit("approved"); d.approve("approved");
        AtomicInteger writes = new AtomicInteger(); ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> send = () -> d.send(c -> true, (c, t) -> { writes.incrementAndGet(); return ManualReplyDraft.Outcome.SUCCESS; });
            List<Future<Boolean>> tasks = pool.invokeAll(Arrays.asList(send, send));
            assertNotEquals(tasks.get(0).get(), tasks.get(1).get()); assertEquals(1, writes.get());
        } finally { pool.shutdownNow(); }
    }
    @Test public void evaluatorCountsErrorsAndOffDiagonalWithoutDroppingRows() {
        Map<String, CommentResponse.Label> gold = new LinkedHashMap<>(); Map<String, String> predictions = new HashMap<>();
        gold.put("a", CommentResponse.Label.PRAISE); gold.put("b", CommentResponse.Label.SPAM); gold.put("c", CommentResponse.Label.QUESTION);
        predictions.put("a", "PRAISE"); predictions.put("b", "NEGATIVE"); predictions.put("c", "broken");
        ClassificationEvaluator.Result r = ClassificationEvaluator.evaluate(gold, predictions);
        assertEquals(2, r.valid); assertEquals(1, r.errors); assertEquals(1, r.wrong);
        assertEquals(1, r.matrix[4][3]); assertEquals(3, r.rows.size());
        predictions.put("unknown", "SPAM");
        try { ClassificationEvaluator.evaluate(gold, predictions); fail(); } catch (IllegalArgumentException expected) { }
    }

    private final CommentContext root = context("a", 1, CommentContext.Parent.ROOT);

    private void rejectLabels(String first, String second) {
        String input = response(root, true).replace("\"QUESTION\"", "\"" + first + "\",\"label\":\"" + second + "\"");
        assertThrows(IllegalArgumentException.class, () -> CommentResponse.parse(input, root, true));
    }

    @Test public void negativeThenPraiseIsAmbiguous() { rejectLabels("NEGATIVE", "PRAISE"); }
    @Test public void praiseThenNegativeIsAmbiguous() { rejectLabels("PRAISE", "NEGATIVE"); }

    @Test public void decodedNamesMustBeUniqueAndValuesMustBeStrings() {
        String valid = response(root, true);
        for (String field : Arrays.asList("label", "la\\u0062el", "contextKey", "language", "suggestion")) {
            String duplicate = "{\"" + field + "\":\"QUESTION\"," + valid.substring(1);
            assertThrows(IllegalArgumentException.class, () -> CommentResponse.parse(duplicate, root, true));
        }
        for (String value : Arrays.asList("null", "false", "9", "[]", "{}", "\" \"")) {
            String bad = valid.replace("\"Thanks, please see the workshop schedule.\"", value);
            assertThrows(IllegalArgumentException.class, () -> CommentResponse.parse(bad, root, true));
        }
    }

    @Test public void oneCompleteObjectInEitherOrderAndMode() {
        for (boolean reply : new boolean[]{true, false}) {
            String valid = response(root, reply);
            String reordered = valid.replace("\"label\":\"QUESTION\",", "").replaceFirst("\\}$", ",\"label\":\"QUESTION\"} \n\t");
            CommentResponse parsed = CommentResponse.parse(reordered, root, reply);
            assertEquals(CommentResponse.Label.QUESTION, parsed.label);
            assertEquals(reply ? "Thanks, please see the workshop schedule." : null, parsed.suggestion);
            assertThrows(IllegalArgumentException.class, () -> CommentResponse.parse(valid, root, !reply));
            for (String suffix : Arrays.asList(valid, " trailing", " null", " //comment")) {
                assertThrows(IllegalArgumentException.class, () -> CommentResponse.parse(valid + suffix, root, reply));
            }
        }
    }
}
