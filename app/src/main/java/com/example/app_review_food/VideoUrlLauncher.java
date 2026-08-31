package com.example.app_review_food;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.util.Log;
import android.widget.Toast;

import com.example.app_review_food.model.RestaurantVideo;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.regex.Pattern;

/** Opens supported review URLs in their source app, then falls back to a browser. */
public final class VideoUrlLauncher {
    private static final String TAG = "VideoReview";
    private static final String TIKTOK_SEARCH_URL = "https://www.tiktok.com/search?q=";
    private static final List<String> TIKTOK_PACKAGES = Arrays.asList(
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill");
    private static final Pattern HUE_WORD = Pattern.compile(
            "(^|[^\\p{L}\\p{N}])hue([^\\p{L}\\p{N}]|$)");

    private VideoUrlLauncher() { }

    public static boolean isSupportedUrl(String rawUrl) {
        return validVideoUri(rawUrl) != null;
    }

    public static void open(Context context, RestaurantVideo video) {
        Uri uri = validVideoUri(video == null ? null : video.getVideoUrl());
        if (uri == null) {
            Log.w(TAG, "Invalid or missing video URL for document "
                    + (video == null ? "unknown" : video.getId()));
            Toast.makeText(context, R.string.video_review_unavailable, Toast.LENGTH_SHORT).show();
            return;
        }

        String source = sourceFromUri(uri);
        if (openInPreferredApp(context, uri, preferredPackages(source))) return;
        openFallback(context, uri, R.string.video_review_open_failed,
                "video document " + (video == null ? "unknown" : video.getId()));
    }

    /** Opens a dynamic TikTok search for any named place (food or entertainment). */
    public static void openTikTokSearch(Context context, String placeName) {
        String keyword = buildTikTokReviewKeyword(placeName);
        if (keyword.isEmpty()) {
            Toast.makeText(context, R.string.video_review_search_name_missing,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        copyReviewKeyword(context, keyword);
        String encodedKeyword = URLEncoder.encode(
                keyword, StandardCharsets.UTF_8);
        Uri searchUri = Uri.parse(TIKTOK_SEARCH_URL + encodedKeyword);
        String installedPackage = findInstalledPackage(context, TIKTOK_PACKAGES);

        if (installedPackage != null) {
            if (openInPreferredApp(context, searchUri,
                    Collections.singletonList(installedPackage))) {
                Log.d(TAG, "Opened TikTok native search package=" + installedPackage
                        + " keyword=" + keyword);
                return;
            }
            if (openInstalledAppHome(context,
                    Collections.singletonList(installedPackage))) return;
            Toast.makeText(context, R.string.video_review_tiktok_open_failed,
                    Toast.LENGTH_SHORT).show();
            return;
        }

        openFallback(context, searchUri, R.string.video_review_tiktok_open_failed,
                "TikTok search");
    }

    /** Builds one stable search keyword for both food and entertainment places. */
    public static String buildTikTokReviewKeyword(String placeName) {
        if (placeName == null) return "";
        String cleanName = placeName.trim().replaceAll("\\s+", " ");
        if (cleanName.isEmpty()) return "";

        String foldedName = Normalizer.normalize(cleanName, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
        return HUE_WORD.matcher(foldedName).find()
                ? cleanName + " review"
                : cleanName + " Huế review";
    }

    private static void copyReviewKeyword(Context context, String keyword) {
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(
                Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            Log.w(TAG, "Clipboard service unavailable; continuing to TikTok.");
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("TikTok review", keyword));
        Toast.makeText(context, R.string.video_review_keyword_copied,
                Toast.LENGTH_SHORT).show();
    }

    private static String findInstalledPackage(Context context, List<String> packageNames) {
        PackageManager packageManager = context.getPackageManager();
        for (String packageName : packageNames) {
            try {
                packageManager.getPackageInfo(packageName, 0);
                Log.d(TAG, "Detected installed TikTok package=" + packageName);
                return packageName;
            } catch (PackageManager.NameNotFoundException ignored) {
                // Continue with the next official TikTok package variant.
            }
        }
        Log.d(TAG, "TikTok package not installed; opening browser search.");
        return null;
    }

    private static boolean openInstalledAppHome(
            Context context, List<String> packageNames) {
        for (String packageName : packageNames) {
            Intent launchIntent = context.getPackageManager()
                    .getLaunchIntentForPackage(packageName);
            if (launchIntent == null) continue;
            try {
                context.startActivity(launchIntent);
                Log.d(TAG, "TikTok search deep link unsupported; opened native app package="
                        + packageName);
                return true;
            } catch (ActivityNotFoundException error) {
                Log.d(TAG, "Installed video app could not be launched package="
                        + packageName, error);
            } catch (SecurityException error) {
                Log.w(TAG, "Installed video app launch blocked package="
                        + packageName, error);
            }
        }
        return false;
    }

    private static boolean openInPreferredApp(
            Context context, Uri uri, List<String> packageNames) {
        for (String packageName : packageNames) {
            Intent appIntent = new Intent(Intent.ACTION_VIEW, uri).setPackage(packageName);
            if (appIntent.resolveActivity(context.getPackageManager()) != null) {
                try {
                    context.startActivity(appIntent);
                    return true;
                } catch (ActivityNotFoundException | SecurityException error) {
                    Log.d(TAG, "Preferred video app could not open URI package="
                            + packageName, error);
                }
            }
        }
        return false;
    }

    private static void openFallback(
            Context context, Uri uri, int errorMessageResId, String targetDescription) {
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException | SecurityException error) {
            Log.e(TAG, "No app can open " + targetDescription, error);
            Toast.makeText(context, errorMessageResId, Toast.LENGTH_SHORT).show();
        }
    }

    private static Uri validVideoUri(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return null;
        Uri uri = Uri.parse(rawUrl.trim());
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (!("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                || host == null) return null;
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        boolean tiktok = normalizedHost.equals("tiktok.com")
                || normalizedHost.endsWith(".tiktok.com");
        boolean youtube = normalizedHost.equals("youtu.be")
                || normalizedHost.equals("youtube.com")
                || normalizedHost.endsWith(".youtube.com");
        return tiktok || youtube ? uri : null;
    }

    private static String sourceFromUri(Uri uri) {
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        return host.equals("youtu.be") || host.equals("youtube.com")
                || host.endsWith(".youtube.com") ? "youtube" : "tiktok";
    }

    private static List<String> preferredPackages(String source) {
        if ("tiktok".equals(source)) {
            return TIKTOK_PACKAGES;
        }
        if ("youtube".equals(source)) {
            return Collections.singletonList("com.google.android.youtube");
        }
        return Collections.emptyList();
    }
}
