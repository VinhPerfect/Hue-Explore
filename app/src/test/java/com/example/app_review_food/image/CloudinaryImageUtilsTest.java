package com.example.app_review_food.image;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CloudinaryImageUtilsTest {
    private static final String SOURCE =
            "https://res.cloudinary.com/hikccxx3/image/upload/v1/hue-food/photo.jpg";

    @Test public void cardUrl_insertsOptimizedTransformation() {
        String result = CloudinaryImageUtils.cardUrl(SOURCE);
        assertTrue(result.contains("/image/upload/f_auto,q_auto,c_limit,w_600/"));
        assertTrue(result.endsWith("v1/hue-food/photo.jpg"));
    }

    @Test public void detailUrl_usesLargerDeliveryWidth() {
        assertTrue(CloudinaryImageUtils.detailUrl(SOURCE)
                .contains("f_auto,q_auto,c_limit,w_1600"));
    }

    @Test public void nonCloudinaryUrl_isUnchanged() {
        String external = "https://example.com/photo.jpg";
        assertEquals(external, CloudinaryImageUtils.thumbnailUrl(external));
    }
}
