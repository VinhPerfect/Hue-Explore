package com.example.app_review_food.image;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Creates optimized Cloudinary delivery URLs without changing stored public IDs. */
public final class CloudinaryImageUtils {
    private static final String UPLOAD_MARKER = "/image/upload/";

    private CloudinaryImageUtils() { }

    public static String thumbnailUrl(String originalUrl) {
        return transform(originalUrl, "f_auto,q_auto,c_fill,g_auto,w_240,h_240");
    }

    public static String cardUrl(String originalUrl) {
        return transform(originalUrl, "f_auto,q_auto,c_limit,w_600");
    }

    public static String detailUrl(String originalUrl) {
        return transform(originalUrl, "f_auto,q_auto,c_limit,w_1600");
    }

    private static String transform(String originalUrl, String transformation) {
        if (originalUrl == null || originalUrl.trim().isEmpty()) return originalUrl;
        String cleanUrl = originalUrl.trim();
        try {
            URI uri = new URI(cleanUrl);
            String host = uri.getHost();
            if (host == null || !"res.cloudinary.com".equals(host.toLowerCase(Locale.ROOT))) {
                return cleanUrl;
            }
            int markerIndex = cleanUrl.indexOf(UPLOAD_MARKER);
            if (markerIndex < 0) return cleanUrl;
            int insertAt = markerIndex + UPLOAD_MARKER.length();
            return cleanUrl.substring(0, insertAt) + transformation + "/"
                    + cleanUrl.substring(insertAt);
        } catch (URISyntaxException ignored) {
            return cleanUrl;
        }
    }
}
