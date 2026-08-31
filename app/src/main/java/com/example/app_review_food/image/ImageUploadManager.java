package com.example.app_review_food.image;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import com.example.app_review_food.BuildConfig;
import com.example.app_review_food.R;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shared image pipeline: content Uri -> validated/compressed JPEG -> Cloudinary
 * unsigned Upload API -> HTTPS secure_url. Callers remain responsible for
 * writing only the returned URL to Firestore.
 */
public final class ImageUploadManager implements AutoCloseable {
    private static final String TAG = "ImageUploadManager";
    private static final long MAX_SOURCE_BYTES = 20L * 1024L * 1024L;
    private static final long MAX_UPLOAD_BYTES = 8L * 1024L * 1024L;
    private static final int MAX_IMAGE_DIMENSION = 2048;
    private static final int JPEG_QUALITY = 88;
    private static final int CONNECT_TIMEOUT_MS = 20_000;
    private static final int READ_TIMEOUT_MS = 60_000;
    private static final int MAX_RESPONSE_BYTES = 64 * 1024;
    private static final String UNCONFIGURED = "UNCONFIGURED";
    private static final Set<String> SUPPORTED_MIME_TYPES = new HashSet<>(Arrays.asList(
            "image/jpeg", "image/jpg", "image/png", "image/webp"));

    private final Context appContext;
    private final ExecutorService imageExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Set<HttpURLConnection> activeConnections =
            Collections.synchronizedSet(new HashSet<>());
    private volatile boolean closed;

    public ImageUploadManager(@NonNull Context context) {
        appContext = context.getApplicationContext();
    }

    public void upload(@NonNull Uri sourceUri, @NonNull UploadRequest request,
                       @NonNull Callback callback) {
        if (closed) {
            callback.onError(R.string.image_upload_failed);
            return;
        }
        callback.onStarted();
        imageExecutor.execute(() -> {
            PreparedImage preparedImage = null;
            try {
                validateRequest(request);
                preparedImage = prepareImage(sourceUri);
                validateConfiguration();
                uploadToCloudinary(preparedImage, request, callback);
            } catch (ImageValidationException error) {
                deleteQuietly(preparedImage);
                logPreparationFailure(sourceUri, error);
                postError(callback, error.messageResId);
            } catch (Exception error) {
                deleteQuietly(preparedImage);
                logPreparationFailure(sourceUri, error);
                postError(callback, R.string.image_upload_failed);
            }
        });
    }

    private void validateConfiguration() throws ImageValidationException {
        String cloudName = BuildConfig.CLOUDINARY_CLOUD_NAME.trim();
        String uploadPreset = BuildConfig.CLOUDINARY_UPLOAD_PRESET.trim();
        if (cloudName.isEmpty() || uploadPreset.isEmpty()
                || UNCONFIGURED.equals(cloudName) || UNCONFIGURED.equals(uploadPreset)
                || !cloudName.matches("[A-Za-z0-9_-]+")) {
            if (BuildConfig.DEBUG) Log.e(TAG, "Cloudinary unsigned upload is not configured");
            throw new ImageValidationException(R.string.image_upload_failed);
        }
    }

    private void validateRequest(UploadRequest request) throws ImageValidationException {
        if (!request.ownerId.matches("[A-Za-z0-9_-]{1,128}")) {
            throw new ImageValidationException(R.string.image_upload_failed);
        }
    }

    private PreparedImage prepareImage(Uri uri) throws IOException, ImageValidationException {
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            throw new ImageValidationException(R.string.image_invalid_file);
        }
        ContentResolver resolver = appContext.getContentResolver();
        String mimeType = resolver.getType(uri);
        String normalizedMimeType = mimeType == null ? ""
                : mimeType.toLowerCase(Locale.ROOT).trim();
        long sourceSize = getContentSize(resolver, uri);
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "ImageUpload selected uri=" + uri + " mime="
                    + normalizedMimeType + " size=" + sourceSize);
        }
        if (!SUPPORTED_MIME_TYPES.contains(normalizedMimeType)) {
            throw new ImageValidationException(R.string.image_invalid_file);
        }
        if (sourceSize > MAX_SOURCE_BYTES) {
            throw new ImageValidationException(R.string.image_too_large);
        }

        ImageDecoder.Source source = ImageDecoder.createSource(resolver, uri);
        Bitmap bitmap = ImageDecoder.decodeBitmap(source, (decoder, info, ignored) -> {
            int width = info.getSize().getWidth();
            int height = info.getSize().getHeight();
            if (width > 0 && height > 0) {
                float scale = Math.min(1f,
                        (float) MAX_IMAGE_DIMENSION / Math.max(width, height));
                if (scale < 1f) {
                    decoder.setTargetSize(Math.max(1, Math.round(width * scale)),
                            Math.max(1, Math.round(height * scale)));
                }
            }
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            decoder.setOnPartialImageListener(error -> {
                if (BuildConfig.DEBUG) {
                    Log.w(TAG, "ImageUpload decoder accepted partial content uri=" + uri
                            + " exception=" + error.getClass().getName()
                            + " message=" + error.getMessage());
                }
                return true;
            });
        });

        File output = File.createTempFile("hue_food_upload_", ".jpg",
                appContext.getCacheDir());
        boolean compressed;
        try (FileOutputStream stream = new FileOutputStream(output)) {
            compressed = bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream);
        } finally {
            bitmap.recycle();
        }
        if (!compressed || output.length() == 0L) {
            deleteQuietly(output);
            throw new ImageValidationException(R.string.image_invalid_file);
        }
        if (output.length() > MAX_UPLOAD_BYTES) {
            deleteQuietly(output);
            throw new ImageValidationException(R.string.image_too_large);
        }
        PreparedImage prepared = new PreparedImage(output, "image/jpeg", uri.toString(),
                normalizedMimeType, sourceSize);
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "ImageUpload prepared uri=" + uri + " sourceMime="
                    + normalizedMimeType + " sourceBytes=" + sourceSize
                    + " uploadMime=" + prepared.mimeType + " uploadBytes=" + output.length());
        }
        return prepared;
    }

    private void uploadToCloudinary(PreparedImage image, UploadRequest request,
                                    Callback callback) {
        HttpURLConnection connection = null;
        int responseCode = -1;
        try {
            if (closed) throw new IOException("Uploader is closed");
            String endpoint = "https://api.cloudinary.com/v1_1/"
                    + BuildConfig.CLOUDINARY_CLOUD_NAME.trim() + "/image/upload";
            String boundary = "HueFood-" + UUID.randomUUID();
            byte[] presetPart = textPart(boundary, "upload_preset",
                    BuildConfig.CLOUDINARY_UPLOAD_PRESET.trim());
            byte[] folderPart = textPart(boundary, "folder",
                    request.purpose.folder + "/" + request.ownerId);
            byte[] fileHeader = fileHeader(boundary, image.mimeType);
            byte[] ending = ("\r\n--" + boundary + "--\r\n")
                    .getBytes(StandardCharsets.UTF_8);
            long contentLength = (long) presetPart.length + folderPart.length
                    + fileHeader.length + image.file.length() + ending.length;

            connection = (HttpURLConnection) new URL(endpoint).openConnection();
            activeConnections.add(connection);
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            connection.setFixedLengthStreamingMode(contentLength);

            try (DataOutputStream output = new DataOutputStream(connection.getOutputStream());
                 InputStream input = new BufferedInputStream(new FileInputStream(image.file))) {
                output.write(presetPart);
                output.write(folderPart);
                output.write(fileHeader);
                byte[] buffer = new byte[16 * 1024];
                long sent = 0L;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (closed) throw new IOException("Upload cancelled");
                    output.write(buffer, 0, read);
                    sent += read;
                    postProgress(callback, (int) Math.min(99L,
                            sent * 100L / Math.max(1L, image.file.length())));
                }
                output.write(ending);
                output.flush();
            }

            responseCode = connection.getResponseCode();
            String body = readResponse(responseCode >= 200 && responseCode < 300
                    ? connection.getInputStream() : connection.getErrorStream());
            if (responseCode < 200 || responseCode >= 300) {
                throw new CloudinaryUploadException(cloudinaryError(body));
            }
            String secureUrl = parseSecureUrl(body);
            if (!secureUrl.startsWith("https://")) {
                throw new CloudinaryUploadException("Cloudinary response is missing secure_url");
            }
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Cloudinary upload succeeded mime=" + image.sourceMimeType
                        + " uploadBytes=" + image.file.length() + " httpCode=" + responseCode);
            }
            postProgress(callback, 100);
            mainHandler.post(() -> callback.onSuccess(secureUrl));
        } catch (Exception error) {
            logUploadFailure(image, responseCode, error);
            postError(callback, R.string.image_upload_failed);
        } finally {
            if (connection != null) {
                activeConnections.remove(connection);
                connection.disconnect();
            }
            deleteQuietly(image);
        }
    }

    private static byte[] textPart(String boundary, String name, String value) {
        return ("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n").getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] fileHeader(String boundary, String mimeType) {
        return ("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\""
                + UUID.randomUUID() + ".jpg\"\r\n"
                + "Content-Type: " + mimeType + "\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8);
    }

    private static String readResponse(InputStream stream) throws IOException {
        if (stream == null) return "";
        try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                int accepted = Math.min(read, MAX_RESPONSE_BYTES - total);
                if (accepted > 0) output.write(buffer, 0, accepted);
                total += accepted;
                if (total >= MAX_RESPONSE_BYTES) break;
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static String parseSecureUrl(String body)
            throws JSONException, CloudinaryUploadException {
        String secureUrl = new JSONObject(body).optString("secure_url", "").trim();
        if (secureUrl.isEmpty()) {
            throw new CloudinaryUploadException("Cloudinary response is missing secure_url");
        }
        return secureUrl;
    }

    private static String cloudinaryError(String body) {
        try {
            JSONObject error = new JSONObject(body).optJSONObject("error");
            if (error != null) return error.optString("message", "Cloudinary upload rejected");
        } catch (JSONException ignored) {
            // Log only Cloudinary's error message, not arbitrary response bodies.
        }
        return "Cloudinary upload rejected";
    }

    private long getContentSize(ContentResolver resolver, Uri uri) {
        try (Cursor cursor = resolver.query(uri,
                new String[]{OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (index >= 0 && !cursor.isNull(index)) return cursor.getLong(index);
            }
        } catch (RuntimeException error) {
            Log.w(TAG, "Unable to read selected image size", error);
        }
        return -1L;
    }

    private void postProgress(Callback callback, int percent) {
        mainHandler.post(() -> callback.onProgress(percent));
    }

    private void postError(Callback callback, @StringRes int messageResId) {
        mainHandler.post(() -> callback.onError(messageResId));
    }

    private static void logPreparationFailure(Uri uri, Exception error) {
        if (BuildConfig.DEBUG) {
            Log.e(TAG, "ImageUpload preparation failed uri=" + uri
                    + " exception=" + error.getClass().getName()
                    + " message=" + error.getMessage(), error);
        } else {
            Log.e(TAG, "Image preparation failed: " + error.getClass().getSimpleName());
        }
    }

    private static void logUploadFailure(PreparedImage image, int responseCode,
                                         Exception error) {
        String cloudinaryMessage = error instanceof CloudinaryUploadException
                ? error.getMessage() : "";
        if (BuildConfig.DEBUG) {
            Log.e(TAG, "Cloudinary ImageUpload failed uri=" + image.sourceUri
                    + " mime=" + image.sourceMimeType
                    + " sourceBytes=" + image.sourceSize
                    + " uploadBytes=" + image.file.length()
                    + " httpCode=" + responseCode
                    + " cloudinaryMessage=" + cloudinaryMessage
                    + " exception=" + error.getClass().getName()
                    + " message=" + error.getMessage(), error);
        } else {
            Log.e(TAG, "Cloudinary upload failed: "
                    + error.getClass().getSimpleName() + " httpCode=" + responseCode);
        }
    }

    @Override public void close() {
        closed = true;
        synchronized (activeConnections) {
            for (HttpURLConnection connection : activeConnections) connection.disconnect();
            activeConnections.clear();
        }
        imageExecutor.shutdownNow();
    }

    private static void deleteQuietly(PreparedImage image) {
        if (image != null) deleteQuietly(image.file);
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists() && !file.delete()) {
            Log.w(TAG, "Unable to remove temporary image file");
        }
    }

    public enum Purpose {
        AVATAR("hue_food/avatars"),
        REVIEW("hue_food/reviews"),
        VIDEO_THUMBNAIL("hue_food/video-thumbnails"),
        CATEGORY("hue_food/categories"),
        PLACE_ITEM("hue_food/place-items"),
        RESTAURANT_GALLERY("hue_food/restaurants");

        private final String folder;
        Purpose(String folder) { this.folder = folder; }
    }

    public static final class UploadRequest {
        private final Purpose purpose;
        private final String ownerId;

        public UploadRequest(@NonNull Purpose purpose, @NonNull String ownerId) {
            this.purpose = purpose;
            this.ownerId = ownerId.trim();
        }
    }

    public interface Callback {
        void onStarted();
        void onProgress(int percent);
        void onSuccess(@NonNull String httpsUrl);
        void onError(@StringRes int messageResId);
    }

    private static final class PreparedImage {
        private final File file;
        private final String mimeType;
        private final String sourceUri;
        private final String sourceMimeType;
        private final long sourceSize;

        private PreparedImage(File file, String mimeType, String sourceUri,
                              String sourceMimeType, long sourceSize) {
            this.file = file;
            this.mimeType = mimeType;
            this.sourceUri = sourceUri;
            this.sourceMimeType = sourceMimeType;
            this.sourceSize = sourceSize;
        }
    }

    private static final class ImageValidationException extends Exception {
        private final int messageResId;
        private ImageValidationException(@StringRes int messageResId) {
            this.messageResId = messageResId;
        }
    }

    private static final class CloudinaryUploadException extends Exception {
        private CloudinaryUploadException(String message) { super(message); }
    }
}
