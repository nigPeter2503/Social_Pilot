package com.socialpilot.app.domain.commentai;

import com.google.gson.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;

public class ContextTraceFixtureTest {
    private String text(JsonObject o, String key) { return o.get(key).isJsonNull() ? null : o.get(key).getAsString(); }
    private CommentContext context(JsonObject c) {
        return new CommentContext(text(c,"platform"),text(c,"accountType"),text(c,"accountId"),text(c,"channelId"),
                c.get("connectionRevision").getAsLong(),text(c,"localPostId"),text(c,"nativePostId"),text(c,"nativeCommentId"),
                text(c,"query"),text(c,"target"),text(c,"thread"),CommentContext.Parent.valueOf(text(c,"parent")),
                text(c,"parentId"),text(c,"source"),text(c,"sourceVersion"),text(c,"contentVersion"),text(c,"toneVersion"),
                text(c,"postText"),text(c,"commentText"),text(c,"tone"),text(c,"language"));
    }
    @Test public void sparseAndRetainedSourcesNeedStampsAndUnknownParentCannotSend() throws Exception {
        JsonObject fixture = JsonParser.parseString(new String(Files.readAllBytes(Paths.get(
                "../../docs/evidence/sp-043/handoff-2026-12-17/context-traces.json")), StandardCharsets.UTF_8)).getAsJsonObject();
        for (JsonElement item : fixture.getAsJsonArray("cases")) {
            JsonObject row = item.getAsJsonObject(), input = row.getAsJsonObject("context");
            if (!row.get("expectedConstruct").getAsBoolean()) {
                assertThrows(IllegalArgumentException.class, () -> context(input)); continue;
            }
            CommentContext c = context(input); ManualReplyDraft draft = new ManualReplyDraft(c);
            String exact = fixture.getAsJsonObject("approval").get("text").getAsString();
            draft.edit(exact); assertThrows(IllegalStateException.class, () -> draft.approve(exact + " "));
            draft.approve(exact);
            assertEquals(row.get("expectedFakeSend").getAsBoolean(), draft.send(current -> true,
                    (current, approved) -> { assertEquals(exact, approved); return ManualReplyDraft.Outcome.SUCCESS; }));
            for (String field : new String[]{"toneVersion", "language", "nativeCommentId"}) {
                JsonObject changed = input.deepCopy(); changed.addProperty(field, field.equals("language") ? "en" : "synthetic-changed");
                CommentContext next = context(changed); assertNotEquals(c.key(), next.key());
                ManualReplyDraft pending = new ManualReplyDraft(c); long operation = pending.generate();
                pending.cancel(); assertFalse(pending.suggest(operation, c.key(), "late"));
                ManualReplyDraft replacement = new ManualReplyDraft(next); long nextOperation = replacement.generate();
                assertFalse(replacement.suggest(nextOperation, c.key(), "wrong context"));
            }
        }
    }
}
