package com.socialpilot.app.domain.editor;

import static org.junit.Assert.*;
import org.junit.Test;

public final class TextRevisionTest {
    @Test public void acceptsOnlyACompleteJsonFenceAroundThreeValidHooks() {
        for (String newline : new String[]{"\n", "\r\n"}) {
            assertEquals(java.util.Arrays.asList("A", "B", "C"),
                    TextRevision.hooks(" ```json" + newline + "[\"A\",\"B\",\"C\"]"
                            + newline + "``` "));
        }
        for (String invalid : new String[]{"Intro\n```json\n[\"A\",\"B\",\"C\"]\n```",
                "```json\n[\"A\",\"B\",\"C\"]", "```json\n[\"A\",\"A\",\"C\"]\n```",
                "```json\n[\"A\",\"B\",\"C\"]\n```\nExtra"}) {
            assertThrows(RuntimeException.class, () -> TextRevision.hooks(invalid));
        }
    }

    @Test public void hookKeepsNonBreakingUnicodeSeparatorsAndBody() {
        for (String separator : new String[]{"\u00a0", "\u202f", "\u2007"}) {
            String caption = "New coffee." + separator + "Save 10% until Sunday.";
            assertEquals("New coffee.".length(), TextRevision.openingEnd(caption));
            assertEquals("Hook B" + separator + "Save 10% until Sunday.",
                    TextRevision.replace(caption, 0, TextRevision.openingEnd(caption), "Hook B"));
        }
    }

    @Test public void hookKeepsTrailingUnicodeSpacesAndTheFollowingLine() {
        for (String separator : new String[]{"\u00a0", "\u202f", "\u2007"}) {
            String caption = "Old opening" + separator + "\nBody unchanged";
            assertEquals("Old opening".length(), TextRevision.openingEnd(caption));
            assertEquals("Hook B" + separator + "\nBody unchanged",
                    TextRevision.replace(caption, 0, TextRevision.openingEnd(caption), "Hook B"));
        }
    }

    @Test public void rewritePreservesEveryCharacterOutsideSelection() {
        String before = "Mở đầu 😀\nĐoạn cần sửa\n\nThân bài  giữ nguyên. ";
        int start = before.indexOf("Đoạn");
        int end = before.indexOf("\n\n");
        assertEquals(before.substring(0, start) + "Đoạn mới" + before.substring(end),
                TextRevision.replace(before, start, end, "Đoạn mới"));
        assertThrows(IllegalArgumentException.class, () -> TextRevision.replace("😀", 0, 1, "X"));
    }

    @Test public void hookOnlyChangesOpeningAndKeepsBodyIncludingNewlines() {
        String before = "Mở đầu cũ\n\nThân bài 😀\nKết bài";
        assertEquals("Mở đầu mới\n\nThân bài 😀\nKết bài",
                TextRevision.replace(before, 0, TextRevision.openingEnd(before), "Mở đầu mới"));
    }

    @Test public void singleLineHookKeepsFollowingSentencesAndTheirSeparators() {
        for (String caption : new String[]{"New coffee is here. Save 10% until Sunday.",
                "New coffee is here. save 10% until Sunday.",
                "New coffee is here!  Save 10% until Sunday.\nDetails 😀", "Cà phê mới! Ưu đãi 10%."}) {
            int end = caption.indexOf(caption.startsWith("New coffee is here.") ? '.' : '!') + 1;
            assertEquals(end, TextRevision.openingEnd(caption));
            assertEquals("Try our coffee!" + caption.substring(end),
                    TextRevision.replace(caption, 0, TextRevision.openingEnd(caption), "Try our coffee!"));
        }
    }

    @Test public void exactlyThreeDistinctSingleLineHooksAreRequired() {
        assertEquals(3, TextRevision.hooks("[\"A\",\"B\",\"C\"]").size());
        for (String json : new String[] {"[]", "[\"A\",\"B\"]", "[\"A\",\"A\",\"C\"]",
                "[1,2,3]", "[\"A\\nB\",\"C\",\"D\"]"}) {
            assertThrows(RuntimeException.class, () -> TextRevision.hooks(json));
        }
    }

    @Test public void hookPreservesOfferAfterEllipsisOrAdjacentEmoji() {
        for (String suffix : new String[]{" Giảm 10% đến Chủ nhật.", "🔥 Giảm 10% đến Chủ nhật."}) {
            String opening = suffix.startsWith(" ") ? "Cà phê mới đây…" : "Sắp mở bán!";
            String caption = opening + suffix;
            assertEquals("Hook B" + suffix,
                    TextRevision.replace(caption, 0, TextRevision.openingEnd(caption), "Hook B"));
        }
    }

    @Test public void hookPreservesEmojiAfterPeriodAndKeepsDecimalInOpening() {
        String caption = "Ca phe moi da ve.🔥 Giam 10% den Chu nhat.";
        assertEquals("Hook B🔥 Giam 10% den Chu nhat.",
                TextRevision.replace(caption, 0, TextRevision.openingEnd(caption), "Hook B"));
        assertEquals("Giá 3.5 đô.".length(), TextRevision.openingEnd("Giá 3.5 đô. Giảm hôm nay."));
    }
}
