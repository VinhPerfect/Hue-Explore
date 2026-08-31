package com.example.app_review_food;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.bumptech.glide.Glide;
import com.example.app_review_food.databinding.ActivityAdminEditVideoBinding;
import com.example.app_review_food.image.DeviceImageUploadCoordinator;
import com.example.app_review_food.image.ImageUploadManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Admin-only editor for restaurantVideos metadata. Video files are never uploaded. */
public final class AdminEditVideoActivity extends HueFoodActivity {
    private static final String EXTRA_VIDEO_ID = "videoId";
    private static final String EXTRA_ENTERTAINMENT = "entertainmentVideo";

    private ActivityAdminEditVideoBinding binding;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final List<String> restaurantIds = new ArrayList<>();
    private final List<String> restaurantNames = new ArrayList<>();
    private DeviceImageUploadCoordinator imageCoordinator;
    private String videoId;
    private String existingThumbnailUrl = "";
    private Uri selectedThumbnail;
    private boolean saving;

    public static Intent intent(Context context, String videoId) {
        return intent(context, videoId, false);
    }

    public static Intent intent(Context context, String videoId, boolean entertainment) {
        Intent intent = new Intent(context, AdminEditVideoActivity.class);
        if (videoId != null) intent.putExtra(EXTRA_VIDEO_ID, videoId);
        intent.putExtra(EXTRA_ENTERTAINMENT, entertainment);
        return intent;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityAdminEditVideoBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        videoId = getIntent().getStringExtra(EXTRA_VIDEO_ID);
        imageCoordinator = new DeviceImageUploadCoordinator(this);
        binding.toolbarAdminVideo.setTitle(videoId == null
                ? R.string.admin_video_add_title : R.string.admin_video_edit_title);
        binding.toolbarAdminVideo.setNavigationOnClickListener(view -> finish());
        binding.switchVideoActive.setChecked(videoId == null);
        binding.btnChooseVideoThumbnail.setOnClickListener(view -> chooseThumbnail());
        binding.btnSaveVideo.setOnClickListener(view -> save());
        binding.etVideoUrl.addTextChangedListener(new SimpleTextWatcher() {
            @Override public void afterTextChanged(Editable editable) {
                String source = detectSource(editable == null ? "" : editable.toString());
                binding.etVideoSource.setText(source);
            }
        });
        verifyAdmin();
    }

    private void verifyAdmin() {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) { finish(); return; }
        setSaving(true);
        db.collection("users").document(uid).get().addOnSuccessListener(document -> {
            if (!document.exists() || !"admin".equals(document.getString("role"))
                    || "disabled".equals(document.getString("accountStatus"))) {
                finish();
                return;
            }
            loadRestaurants();
        }).addOnFailureListener(error -> finish());
    }

    private void loadRestaurants() {
        db.collection(isEntertainment() ? "entertainments" : "Restaurants").get().addOnSuccessListener(snapshot -> {
            restaurantIds.clear();
            restaurantNames.clear();
            List<DocumentSnapshot> documents = new ArrayList<>(snapshot.getDocuments());
            documents.sort((a, b) -> value(a.getString("name"), a.getId())
                    .compareToIgnoreCase(value(b.getString("name"), b.getId())));
            for (DocumentSnapshot document : documents) {
                restaurantIds.add(document.getId());
                restaurantNames.add(value(document.getString("name"), document.getId()));
            }
            binding.spinnerVideoRestaurant.setAdapter(new ArrayAdapter<>(this,
                    android.R.layout.simple_spinner_dropdown_item, restaurantNames));
            if (restaurantIds.isEmpty()) {
                setSaving(false);
                Toast.makeText(this, R.string.admin_video_no_restaurants, Toast.LENGTH_LONG).show();
            } else if (videoId == null) {
                setSaving(false);
            } else {
                loadVideo();
            }
        }).addOnFailureListener(error -> failed());
    }

    private void loadVideo() {
        db.collection(videoCollection()).document(videoId).get()
                .addOnSuccessListener(document -> {
                    if (!document.exists()) { finish(); return; }
                    String restaurantId = document.getString(idField());
                    int position = restaurantIds.indexOf(restaurantId);
                    if (position >= 0) binding.spinnerVideoRestaurant.setSelection(position);
                    binding.etVideoTitle.setText(document.getString("title"));
                    binding.etVideoUrl.setText(document.getString("videoUrl"));
                    binding.etVideoCreator.setText(document.getString("creatorName"));
                    existingThumbnailUrl = value(document.getString("thumbnailUrl"), "");
                    binding.etVideoThumbnailUrl.setText(existingThumbnailUrl);
                    binding.switchVideoActive.setChecked(Boolean.TRUE.equals(document.getBoolean("active")));
                    showThumbnail(existingThumbnailUrl);
                    setSaving(false);
                }).addOnFailureListener(error -> failed());
    }

    private void chooseThumbnail() {
        if (saving) return;
        imageCoordinator.selectSingleImage(new DeviceImageUploadCoordinator.SelectionCallback() {
            @Override public void onSelected(@NonNull Uri uri) {
                selectedThumbnail = uri;
                binding.etVideoThumbnailUrl.setText("");
                Glide.with(AdminEditVideoActivity.this).load(uri)
                        .placeholder(R.drawable.ic_food_placeholder)
                        .error(R.drawable.ic_food_placeholder)
                        .centerCrop().into(binding.ivVideoThumbnailPreview);
            }
            @Override public void onCancelled() { }
            @Override public void onError(int messageResId) {
                Toast.makeText(AdminEditVideoActivity.this, messageResId, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void save() {
        if (saving) return;
        int restaurantPosition = binding.spinnerVideoRestaurant.getSelectedItemPosition();
        String title = text(binding.etVideoTitle);
        String videoUrl = text(binding.etVideoUrl);
        String creator = text(binding.etVideoCreator);
        String thumbnailUrl = text(binding.etVideoThumbnailUrl);
        String source = detectSource(videoUrl);

        binding.tilVideoTitle.setError(title.isEmpty()
                ? getString(R.string.admin_video_title_required) : null);
        binding.tilVideoUrl.setError(source.isEmpty()
                ? getString(R.string.admin_video_url_invalid) : null);
        binding.tilVideoThumbnailUrl.setError(!thumbnailUrl.isEmpty() && !isHttpsUrl(thumbnailUrl)
                ? getString(R.string.admin_video_thumbnail_invalid) : null);
        if (restaurantPosition < 0 || restaurantPosition >= restaurantIds.size()
                || title.isEmpty() || source.isEmpty()
                || (!thumbnailUrl.isEmpty() && !isHttpsUrl(thumbnailUrl))) return;

        setSaving(true);
        if (selectedThumbnail == null) {
            writeVideo(restaurantIds.get(restaurantPosition), title, videoUrl, source,
                    creator, thumbnailUrl);
            return;
        }
        String ownerId = videoId == null
                ? db.collection(videoCollection()).document().getId() : videoId;
        if (videoId == null) videoId = ownerId;
        imageCoordinator.upload(selectedThumbnail,
                new ImageUploadManager.UploadRequest(
                        ImageUploadManager.Purpose.VIDEO_THUMBNAIL, ownerId),
                new ImageUploadManager.Callback() {
                    @Override public void onStarted() { progress(0); }
                    @Override public void onProgress(int percent) { progress(percent); }
                    @Override public void onSuccess(@NonNull String httpsUrl) {
                        writeVideo(restaurantIds.get(restaurantPosition), title, videoUrl,
                                source, creator, httpsUrl);
                    }
                    @Override public void onError(int messageResId) {
                        setSaving(false);
                        Toast.makeText(AdminEditVideoActivity.this,
                                messageResId, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void writeVideo(String restaurantId, String title, String videoUrl,
                            String source, String creator, String thumbnailUrl) {
        boolean creating = getIntent().getStringExtra(EXTRA_VIDEO_ID) == null;
        if (videoId == null) videoId = db.collection(videoCollection()).document().getId();
        Map<String, Object> data = new HashMap<>();
        data.put(idField(), restaurantId);
        data.put("title", title);
        data.put("videoUrl", videoUrl);
        data.put("source", source);
        data.put("creatorName", creator);
        data.put("thumbnailUrl", thumbnailUrl);
        data.put("active", binding.switchVideoActive.isChecked());
        data.put("updatedAt", FieldValue.serverTimestamp());
        if (creating) data.put("createdAt", FieldValue.serverTimestamp());

        if (creating) {
            db.collection(videoCollection()).document(videoId).set(data)
                    .addOnSuccessListener(unused -> saved())
                    .addOnFailureListener(error -> failed());
        } else {
            db.collection(videoCollection()).document(videoId).update(data)
                    .addOnSuccessListener(unused -> saved())
                    .addOnFailureListener(error -> failed());
        }
    }

    private void saved() {
        Toast.makeText(this, R.string.admin_video_saved, Toast.LENGTH_SHORT).show();
        finish();
    }

    private void showThumbnail(String url) {
        Glide.with(this).load(url).placeholder(R.drawable.ic_food_placeholder)
                .error(R.drawable.ic_food_placeholder).centerCrop()
                .into(binding.ivVideoThumbnailPreview);
    }

    private void progress(int percent) {
        binding.tvVideoSaveProgress.setText(getString(R.string.admin_upload_progress, percent));
    }

    private void setSaving(boolean value) {
        saving = value;
        binding.tvVideoSaveProgress.setVisibility(value ? View.VISIBLE : View.GONE);
        binding.btnSaveVideo.setEnabled(!value);
        binding.btnChooseVideoThumbnail.setEnabled(!value);
        binding.spinnerVideoRestaurant.setEnabled(!value);
        binding.etVideoTitle.setEnabled(!value);
        binding.etVideoUrl.setEnabled(!value);
        binding.etVideoCreator.setEnabled(!value);
        binding.etVideoThumbnailUrl.setEnabled(!value);
        binding.switchVideoActive.setEnabled(!value);
    }

    private void failed() {
        setSaving(false);
        Toast.makeText(this, R.string.admin_video_save_failed, Toast.LENGTH_LONG).show();
    }

    private static String detectSource(String rawUrl) {
        if (rawUrl == null) return "";
        Uri uri = Uri.parse(rawUrl.trim());
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) return "";
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getPath();
        if (path == null || path.length() < 2) return "";
        if (host.equals("tiktok.com") || host.endsWith(".tiktok.com")) return "tiktok";
        if (host.equals("youtu.be") || host.equals("youtube.com")
                || host.endsWith(".youtube.com")) return "youtube";
        return "";
    }

    private static boolean isHttpsUrl(String rawUrl) {
        Uri uri = Uri.parse(rawUrl.trim());
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
    }

    private static String text(android.widget.EditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    private static String value(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private boolean isEntertainment() {
        return getIntent().getBooleanExtra(EXTRA_ENTERTAINMENT, false);
    }

    private String videoCollection() {
        return isEntertainment() ? "entertainmentVideos" : "restaurantVideos";
    }

    private String idField() {
        return isEntertainment() ? "entertainmentId" : "restaurantId";
    }

    private abstract static class SimpleTextWatcher implements TextWatcher {
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
    }
}
