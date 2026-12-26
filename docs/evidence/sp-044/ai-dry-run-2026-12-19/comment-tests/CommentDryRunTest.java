package com.socialpilot.app.testing;

import com.google.gson.*;
import com.socialpilot.app.data.commentai.CommentAiService;
import com.socialpilot.app.domain.commentai.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static com.socialpilot.app.testing.DryRunSupport.*;
import static org.junit.Assert.*;

public final class CommentDryRunTest {
    @Test public void classifyAndKeepLocalizedRepliesAsUnapprovedDrafts() throws Exception {
        var selection = read("prepared-inputs.json");
        var cases = new JsonArray();
        var gold = new LinkedHashMap<String, CommentResponse.Label>();
        var predictions = new LinkedHashMap<String, String>();
        var fake = new DryRunSupport();
        try (var service = new CommentAiService(fake.gateway(), value -> true)) {
            for (var entry : selection.getAsJsonArray("cases")) {
                var row = entry.getAsJsonObject();
                boolean reply = str(row, "group").equals("reply");
                if (!reply && !str(row, "group").equals("classification")) continue;
                String id = str(row, "id"), lang = str(row, "language");
                var context = new CommentContext("FACEBOOK", "PAGE", "fixture-account", "fixture-channel",
                        1, "fixture-post", "qa-post", id, "fixture-query", "POST", null, CommentContext.Parent.ROOT, null,
                        "MO_PHONG", "v1", "c1", "t1", "Workshop", str(row, "text"), "friendly", lang);
                var output = JsonParser.parseString(CommentCoreTest.response(context, reply)).getAsJsonObject();
                boolean missing = !reply && row.get("prediction").isJsonNull();
                if (reply) output.addProperty("suggestion", lang.equals("vi")
                        ? "Cảm ơn bạn, vui lòng xem lịch hội thảo." : "Thanks, please see the workshop schedule.");
                else if (!missing) output.addProperty("label", str(row, "prediction"));
                fake.next(missing ? null : output.toString(), reply ? 800 : 500, reply ? 70 : 42, reply ? 10 : 8);
                var received = new AtomicReference<CommentResponse>();
                var error = new AtomicReference<String>();
                service.start(context, reply, (result, failure) -> { received.set(result); error.set(failure); });
                JsonObject actual = fake.finish();
                actual.addProperty("id", id);
                actual.addProperty("language", lang);
                actual.addProperty("error", error.get());
                cases.add(actual);
                if (reply) {
                    assertNull(error.get());
                    assertNotNull(received.get());
                    var draft = new ManualReplyDraft(context);
                    assertTrue(draft.suggest(draft.generate(), context.key(), received.get().suggestion));
                    assertFalse(draft.send(value -> true, (value, text) -> { fail("unexpected send"); return null; }));
                    actual.addProperty("actual", draft.state().name());
                    actual.addProperty("replySends", 0);
                    actual.addProperty("verdict", "PASS");
                } else {
                    gold.put(id, CommentResponse.Label.valueOf(str(row, "expected")));
                    if (received.get() == null) {
                        assertNotNull(error.get());
                        actual.add("actual", JsonNull.INSTANCE);
                        actual.addProperty("verdict", missing ? "MISSING" : "INVALID");
                        if (!missing) predictions.put(id, str(row, "prediction"));
                    } else {
                        assertNull(error.get());
                        String label = received.get().label.name();
                        predictions.put(id, label);
                        actual.addProperty("actual", label);
                        actual.addProperty("verdict", str(row, "expected").equals(label) ? "CORRECT" : "WRONG");
                    }
                }
                assertEquals(str(row, "expectedVerdict"), str(actual, "verdict"));
            }
        }
        var score = ClassificationEvaluator.evaluate(gold, predictions);
        assertEquals(4, gold.size());
        assertEquals(2, score.valid);
        assertEquals(1, score.wrong);
        assertEquals(2, score.errors);
        assertEquals(6, fake.fakeCalls());
        var result = new JsonObject();
        result.add("cases", cases);
        result.add("score", GSON.toJsonTree(score));
        result.add("labels", GSON.toJsonTree(CommentResponse.Label.values()));
        result.addProperty("fakeCalls", fake.fakeCalls());
        write("comments-observed.json", result);
    }
}
