package com.example.app_review_food.image;

import android.net.Uri;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.example.app_review_food.R;

import java.util.List;

/**
 * Lifecycle-safe Android Photo Picker plus the shared image uploader. Features
 * may preview selected content Uris before deciding when to start the upload.
 */
public final class DeviceImageUploadCoordinator implements DefaultLifecycleObserver {
    public static final int MAX_MULTI_SELECT = 5;

    private final ImageUploadManager uploadManager;
    private final ActivityResultLauncher<PickVisualMediaRequest> singlePicker;
    private final ActivityResultLauncher<PickVisualMediaRequest> multiplePicker;
    private SelectionCallback selectionCallback;
    private MultipleSelectionCallback multipleSelectionCallback;
    private boolean closed;

    public DeviceImageUploadCoordinator(@NonNull ComponentActivity activity) {
        uploadManager = new ImageUploadManager(activity);
        singlePicker = activity.registerForActivityResult(
                new ActivityResultContracts.PickVisualMedia(), uri -> {
                    SelectionCallback callback = selectionCallback;
                    selectionCallback = null;
                    if (callback == null) return;
                    if (uri == null) callback.onCancelled();
                    else callback.onSelected(uri);
                });
        multiplePicker = activity.registerForActivityResult(
                new ActivityResultContracts.PickMultipleVisualMedia(MAX_MULTI_SELECT), uris -> {
                    MultipleSelectionCallback callback = multipleSelectionCallback;
                    multipleSelectionCallback = null;
                    if (callback == null) return;
                    if (uris == null || uris.isEmpty()) callback.onCancelled();
                    else callback.onSelected(uris);
                });
        activity.getLifecycle().addObserver(this);
    }

    public void selectSingleImage(@NonNull SelectionCallback callback) {
        if (!canLaunch(callback::onError)) return;
        selectionCallback = callback;
        singlePicker.launch(imageOnlyRequest());
    }

    public void selectMultipleImages(@NonNull MultipleSelectionCallback callback) {
        if (!canLaunch(callback::onError)) return;
        multipleSelectionCallback = callback;
        multiplePicker.launch(imageOnlyRequest());
    }

    public void upload(@NonNull Uri uri,
                       @NonNull ImageUploadManager.UploadRequest request,
                       @NonNull ImageUploadManager.Callback callback) {
        if (closed) {
            callback.onError(R.string.image_upload_failed);
            return;
        }
        uploadManager.upload(uri, request, callback);
    }

    /** Convenience API for features that do not need a pre-upload preview. */
    public void pickAndUpload(@NonNull ImageUploadManager.UploadRequest request,
                              @NonNull Callback callback) {
        selectSingleImage(new SelectionCallback() {
            @Override public void onSelected(@NonNull Uri uri) {
                callback.onImageSelected(uri);
                upload(uri, request, callback);
            }
            @Override public void onCancelled() { callback.onCancelled(); }
            @Override public void onError(int messageResId) { callback.onError(messageResId); }
        });
    }

    private boolean canLaunch(ErrorCallback callback) {
        if (closed) {
            callback.onError(R.string.image_upload_failed);
            return false;
        }
        if (selectionCallback != null || multipleSelectionCallback != null) {
            callback.onError(R.string.image_picker_in_progress);
            return false;
        }
        return true;
    }

    private static PickVisualMediaRequest imageOnlyRequest() {
        return new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                .build();
    }

    @Override
    public void onDestroy(@NonNull LifecycleOwner owner) {
        close();
    }

    public void close() {
        if (closed) return;
        closed = true;
        selectionCallback = null;
        multipleSelectionCallback = null;
        uploadManager.close();
        singlePicker.unregister();
        multiplePicker.unregister();
    }

    private interface ErrorCallback {
        void onError(@StringRes int messageResId);
    }

    public interface SelectionCallback {
        void onSelected(@NonNull Uri uri);
        void onCancelled();
        void onError(@StringRes int messageResId);
    }

    public interface MultipleSelectionCallback {
        void onSelected(@NonNull List<Uri> uris);
        void onCancelled();
        void onError(@StringRes int messageResId);
    }

    public interface Callback extends ImageUploadManager.Callback {
        default void onImageSelected(@NonNull Uri uri) { }
        void onCancelled();
    }
}
