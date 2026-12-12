package com.socialpilot.app.domain.editor;

import static org.junit.Assert.*;
import org.junit.Test;

public final class PublicationProfileTest {
    @Test public void captionsRespectCodePointsAndChannelWhitespace() {
        for (String platform : new String[]{"FACEBOOK", "INSTAGRAM"}) {
            for (int size : new int[]{1, 2199, 2200, 2201}) {
                String text = "📸".repeat(size);
                assertEquals(size <= 2200, PublicationProfile.captionAllowed(platform, text));
            }
            assertFalse(PublicationProfile.captionAllowed(platform, ""));
            assertFalse(PublicationProfile.captionAllowed(platform, " \n\t "));
            assertTrue(PublicationProfile.captionAllowed(platform, "e\u0301".repeat(1100)));
            assertFalse(PublicationProfile.captionAllowed(platform, "e\u0301".repeat(1101)));
        }
        String caption = "  Caption 📸\nLine 2 & +  ";
        assertEquals(caption, PublicationProfile.caption("FACEBOOK", caption));
        assertEquals(caption.trim(), PublicationProfile.caption("INSTAGRAM", caption));
        assertEquals(caption, new ContentVersion("v", "b", "c", null, caption, null, 1).text());
        assertTrue(PublicationProfile.captionAllowed("INSTAGRAM", " " + "a".repeat(2200) + " "));
        assertFalse(PublicationProfile.captionAllowed("FACEBOOK", " " + "a".repeat(2200) + " "));
    }

    @Test public void facebookByteLimitsAndMimeAreExplicit() {
        for (String mime : new String[]{"image/jpeg", "image/png"}) {
            for (long bytes : new long[]{9_999_999, 10_000_000, 10_000_001}) {
                assertEquals(bytes <= 10_000_000, PublicationProfile.imageAllowed("FACEBOOK", mime, bytes, 512, 512));
            }
        }
        assertFalse(PublicationProfile.imageAllowed("FACEBOOK", "image/gif", 100, 512, 512));
        assertFalse(PublicationProfile.imageAllowed("FACEBOOK", "image/png", 0, 512, 512));
    }

    @Test public void instagramByteWidthAndAspectBoundariesAreInclusive() {
        for (long bytes : new long[]{7_999_999, 8_000_000, 8_000_001}) {
            assertEquals(bytes <= 8_000_000, PublicationProfile.imageAllowed("INSTAGRAM", "image/jpeg", bytes, 512, 512));
        }
        for (int width : new int[]{319, 320, 1440, 1441}) {
            assertEquals(width >= 320 && width <= 1440,
                    PublicationProfile.imageAllowed("INSTAGRAM", "image/jpeg", 100, width, width));
        }
        assertFalse(PublicationProfile.imageAllowed("INSTAGRAM", "image/jpeg", 100, 799, 1000));
        assertTrue(PublicationProfile.imageAllowed("INSTAGRAM", "image/jpeg", 100, 800, 1000));
        assertTrue(PublicationProfile.imageAllowed("INSTAGRAM", "image/jpeg", 100, 955, 500));
        assertFalse(PublicationProfile.imageAllowed("INSTAGRAM", "image/jpeg", 100, 956, 500));
        assertFalse(PublicationProfile.imageAllowed("INSTAGRAM", "image/png", 100, 512, 512));
    }
}
