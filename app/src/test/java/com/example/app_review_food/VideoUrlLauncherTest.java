package com.example.app_review_food;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class VideoUrlLauncherTest {

    @Test
    public void foodName_addsHueReviewSuffix() {
        assertEquals("Bún Bò O Thu Huế review",
                VideoUrlLauncher.buildTikTokReviewKeyword("Bún Bò O Thu"));
    }

    @Test
    public void entertainmentNameContainingHue_doesNotDuplicateHue() {
        assertEquals("Cinestar Huế review",
                VideoUrlLauncher.buildTikTokReviewKeyword("Cinestar Huế"));
        assertEquals("Kinh thành Huế review",
                VideoUrlLauncher.buildTikTokReviewKeyword("Kinh thành Huế"));
    }

    @Test
    public void entertainmentNameWithoutHue_addsHueReviewSuffix() {
        assertEquals("Karaoke VERTU Huế review",
                VideoUrlLauncher.buildTikTokReviewKeyword("Karaoke VERTU"));
    }

    @Test
    public void blankName_returnsEmptyKeyword() {
        assertEquals("", VideoUrlLauncher.buildTikTokReviewKeyword("   "));
    }
}
