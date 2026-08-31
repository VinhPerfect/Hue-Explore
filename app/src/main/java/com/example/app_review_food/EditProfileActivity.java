package com.example.app_review_food;

import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;

import androidx.annotation.NonNull;

import com.bumptech.glide.Glide;
import com.example.app_review_food.databinding.ActivityEditProfileBinding;
import com.example.app_review_food.image.DeviceImageUploadCoordinator;
import com.example.app_review_food.image.ImageUploadManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.android.material.snackbar.Snackbar;

import java.util.HashMap;
import java.util.Map;

public class EditProfileActivity extends HueFoodActivity {
    private static final String TAG = "EditProfileActivity";
    private ActivityEditProfileBinding binding;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private FirebaseUser user;
    private DeviceImageUploadCoordinator imageCoordinator;
    private Uri selectedAvatarUri;
    private String currentAvatarUrl;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityEditProfileBinding.inflate(getLayoutInflater()); setContentView(binding.getRoot());
        user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { finish(); return; }
        imageCoordinator = new DeviceImageUploadCoordinator(this);
        binding.toolbarEditProfile.setNavigationOnClickListener(v -> finish());
        binding.btnSaveProfile.setOnClickListener(v -> saveProfile());
        binding.btnAvatarEdit.setOnClickListener(v -> selectAvatar());
        binding.ivAvatarPreview.setOnClickListener(v -> selectAvatar());
        loadProfile();
    }

    private void loadProfile() {
        setLoading(true);
        db.collection("users").document(user.getUid()).get().addOnSuccessListener(document -> {
            setLoading(false);
            if (!document.exists()) { showMessage(R.string.profile_missing); return; }
            binding.etDisplayName.setText(document.getString("displayName"));
            currentAvatarUrl = document.getString("avatarUrl");
            binding.etEmail.setText(nonEmpty(document.getString("email"), user.getEmail()));
            binding.etRole.setText("admin".equals(document.getString("role"))
                    ? R.string.drawer_admin : R.string.profile_member);
            showAvatar(currentAvatarUrl);
        }).addOnFailureListener(error -> {
            Log.e(TAG, "Không thể tải hồ sơ", error);
            setLoading(false);
            showMessage(R.string.profile_load_error);
        });
    }

    private void saveProfile() {
        String name = text(binding.etDisplayName);
        binding.tilDisplayName.setError(null);
        if (name.isEmpty()) { binding.tilDisplayName.setError(getString(R.string.edit_profile_name_required)); return; }
        if (selectedAvatarUri != null) {
            uploadAvatarAndSave(name);
            return;
        }
        updateProfile(name, null);
    }

    private void selectAvatar() {
        imageCoordinator.selectSingleImage(new DeviceImageUploadCoordinator.SelectionCallback() {
            @Override public void onSelected(@NonNull Uri uri) {
                selectedAvatarUri = uri;
                Glide.with(EditProfileActivity.this).load(uri)
                        .placeholder(R.drawable.ic_person_placeholder)
                        .error(R.drawable.ic_person_placeholder)
                        .circleCrop().into(binding.ivAvatarPreview);
            }
            @Override public void onCancelled() { }
            @Override public void onError(int messageResId) { showMessage(messageResId); }
        });
    }

    private void uploadAvatarAndSave(String name) {
        setLoading(true);
        imageCoordinator.upload(selectedAvatarUri,
                new ImageUploadManager.UploadRequest(
                        ImageUploadManager.Purpose.AVATAR, user.getUid()),
                new ImageUploadManager.Callback() {
                    @Override public void onStarted() { setLoading(true); }
                    @Override public void onProgress(int percent) { }
                    @Override public void onSuccess(@NonNull String httpsUrl) {
                        updateProfile(name, httpsUrl);
                    }
                    @Override public void onError(int messageResId) {
                        setLoading(false);
                        showMessage(messageResId);
                    }
                });
    }

    private void updateProfile(String name, String uploadedAvatarUrl) {
        setLoading(true);
        Map<String, Object> updates = new HashMap<>();
        updates.put("displayName", name);
        if (uploadedAvatarUrl != null) updates.put("avatarUrl", uploadedAvatarUrl);
        updates.put("updatedAt", FieldValue.serverTimestamp());
        db.collection("users").document(user.getUid()).set(updates, SetOptions.merge())
                .continueWithTask(task -> {
                    if (!task.isSuccessful() && task.getException() != null) throw task.getException();
                    UserProfileChangeRequest.Builder profile =
                            new UserProfileChangeRequest.Builder().setDisplayName(name);
                    if (uploadedAvatarUrl != null) profile.setPhotoUri(Uri.parse(uploadedAvatarUrl));
                    return user.updateProfile(profile.build());
                }).addOnSuccessListener(unused -> {
                    if (uploadedAvatarUrl != null) currentAvatarUrl = uploadedAvatarUrl;
                    setLoading(false);
                    Snackbar.make(binding.getRoot(), R.string.edit_profile_success, Snackbar.LENGTH_SHORT)
                            .addCallback(new Snackbar.Callback() {
                                @Override public void onDismissed(Snackbar transientBottomBar, int event) { finish(); }
                            }).show();
                }).addOnFailureListener(error -> {
                    Log.e(TAG, "Không thể cập nhật hồ sơ", error);
                    setLoading(false);
                    showMessage(R.string.edit_profile_error);
                });
    }

    private void showAvatar(String url) { Glide.with(this).load(url).placeholder(R.drawable.ic_person_placeholder).error(R.drawable.ic_person_placeholder).circleCrop().into(binding.ivAvatarPreview); }
    private void setLoading(boolean loading) {
        binding.progressEditProfile.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnSaveProfile.setEnabled(!loading);
        binding.btnAvatarEdit.setEnabled(!loading);
        binding.etDisplayName.setEnabled(!loading);
    }
    private void showMessage(int stringId) { Snackbar.make(binding.getRoot(), stringId, Snackbar.LENGTH_LONG).show(); }
    private static String nonEmpty(String value, String fallback) { return value == null || value.trim().isEmpty() ? (fallback == null ? "" : fallback) : value; }
    private static String text(android.widget.EditText input) { return input.getText() == null ? "" : input.getText().toString().trim(); }
}
