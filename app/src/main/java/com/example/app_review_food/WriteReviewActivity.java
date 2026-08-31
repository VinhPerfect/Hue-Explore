package com.example.app_review_food;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.RatingBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.app_review_food.auth.LoginActivity;
import com.example.app_review_food.auth.VerifyEmailActivity;
import com.example.app_review_food.databinding.ActivityWriteReviewBinding;
import com.example.app_review_food.image.DeviceImageUploadCoordinator;
import com.example.app_review_food.image.ImageUploadManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

public class WriteReviewActivity extends HueFoodActivity {
    public static final String EXTRA_PLACE_TYPE = "extra_place_type";
    private static final String TAG = "WriteReview";
    private ActivityWriteReviewBinding binding;
    private DeviceImageUploadCoordinator imageCoordinator;
    private PhotoAttachmentAdapter photoAdapter;
    private final ArrayList<Uri> selectedImages = new ArrayList<>();
    private final ArrayList<String> uploadedImageUrls = new ArrayList<>();
    private boolean submitting;
    private float foodRating;
    private float spaceRating;
    private float serviceRating;
    private float priceRating;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityWriteReviewBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        if (getVerifiedUserOrRedirect() == null) return;

        imageCoordinator = new DeviceImageUploadCoordinator(this);
        photoAdapter = new PhotoAttachmentAdapter(position -> {
            if (submitting || position < 0 || position >= selectedImages.size()) return;
            selectedImages.remove(position);
            photoAdapter.submitList(selectedImages);
        });
        binding.rvPhotoAttachments.setLayoutManager(new LinearLayoutManager(
                this, LinearLayoutManager.HORIZONTAL, false));
        binding.rvPhotoAttachments.setAdapter(photoAdapter);
        binding.btnAddReviewPhotos.setOnClickListener(v -> selectPhotos());
        binding.tvBtnCancel.setOnClickListener(v -> { if (!submitting) finish(); });
        binding.tvBtnPost.setOnClickListener(v -> submitReview());
        boolean entertainment = "entertainment".equals(
                getIntent().getStringExtra(EXTRA_PLACE_TYPE));
        binding.tvLabelRatingFood.setText(entertainment
                ? R.string.review_criteria_experience : R.string.review_criteria_food);
        binding.tvLabelRatingService.setText(entertainment
                ? R.string.review_criteria_entertainment_service
                : R.string.review_criteria_service);
        setupRatingInteraction();
    }

    private void setupRatingInteraction() {
        configureRatingBar(binding.ratingBarFood, value -> foodRating = value);
        configureRatingBar(binding.ratingBarSpace, value -> spaceRating = value);
        configureRatingBar(binding.ratingBarService, value -> serviceRating = value);
        configureRatingBar(binding.ratingBarPrice, value -> priceRating = value);
        syncSelectedRatingsFromViews();
    }

    private void configureRatingBar(RatingBar ratingBar, RatingSelection selection) {
        ratingBar.setIsIndicator(false);
        ratingBar.setEnabled(true);
        ratingBar.setClickable(true);
        ratingBar.setFocusable(true);
        ratingBar.setNumStars(5);
        ratingBar.setStepSize(1f);
        ratingBar.setOnRatingBarChangeListener((bar, rating, fromUser) -> {
            selection.onSelected(rating);
            if (fromUser) Log.d(TAG, "Review rating selected=" + Math.round(rating));
        });
    }

    private void syncSelectedRatingsFromViews() {
        foodRating = binding.ratingBarFood.getRating();
        spaceRating = binding.ratingBarSpace.getRating();
        serviceRating = binding.ratingBarService.getRating();
        priceRating = binding.ratingBarPrice.getRating();
    }

    private void selectPhotos() {
        if (submitting) return;
        if (selectedImages.size() >= DeviceImageUploadCoordinator.MAX_MULTI_SELECT) {
            Toast.makeText(this, R.string.review_photo_limit, Toast.LENGTH_SHORT).show();
            return;
        }
        imageCoordinator.selectMultipleImages(
                new DeviceImageUploadCoordinator.MultipleSelectionCallback() {
                    @Override public void onSelected(@NonNull List<Uri> uris) {
                        LinkedHashSet<Uri> combined = new LinkedHashSet<>(selectedImages);
                        combined.addAll(uris);
                        selectedImages.clear();
                        selectedImages.addAll(combined);
                        if (selectedImages.size() > DeviceImageUploadCoordinator.MAX_MULTI_SELECT) {
                            selectedImages.subList(DeviceImageUploadCoordinator.MAX_MULTI_SELECT,
                                    selectedImages.size()).clear();
                            Toast.makeText(WriteReviewActivity.this,
                                    R.string.review_photo_limit, Toast.LENGTH_SHORT).show();
                        }
                        photoAdapter.submitList(selectedImages);
                    }
                    @Override public void onCancelled() { }
                    @Override public void onError(int messageResId) {
                        Toast.makeText(WriteReviewActivity.this,
                                messageResId, Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void submitReview() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (submitting || user == null || !user.isEmailVerified()) {
            if (!submitting) getVerifiedUserOrRedirect();
            return;
        }
        String content = binding.etReviewContent.getText() == null ? ""
                : binding.etReviewContent.getText().toString().trim();
        if (content.isEmpty()) {
            binding.tilReviewContent.setError(getString(R.string.review_content_required));
            return;
        }
        binding.tilReviewContent.setError(null);
        syncSelectedRatingsFromViews();
        if (!hasCompleteRating()) {
            Toast.makeText(this, R.string.review_rating_required, Toast.LENGTH_SHORT).show();
            return;
        }
        String restaurantId = getIntent().getStringExtra("restaurantId");
        if (restaurantId == null || restaurantId.trim().isEmpty()) {
            Toast.makeText(this, R.string.review_restaurant_missing, Toast.LENGTH_SHORT).show();
            return;
        }

        setSubmitting(true);
        uploadedImageUrls.clear();
        if (selectedImages.isEmpty()) createPendingReview(user, restaurantId, content);
        else uploadNextImage(0, user, restaurantId, content);
    }

    private boolean hasCompleteRating() {
        return foodRating >= 1f && spaceRating >= 1f
                && serviceRating >= 1f && priceRating >= 1f;
    }

    private void uploadNextImage(int index, FirebaseUser user,
                                 String restaurantId, String content) {
        if (index >= selectedImages.size()) {
            binding.tvReviewUploadStatus.setText(R.string.review_sending);
            createPendingReview(user, restaurantId, content);
            return;
        }
        imageCoordinator.upload(selectedImages.get(index),
                new ImageUploadManager.UploadRequest(
                        ImageUploadManager.Purpose.REVIEW, user.getUid()),
                new ImageUploadManager.Callback() {
                    @Override public void onStarted() { updateUploadProgress(index, 0); }
                    @Override public void onProgress(int percent) {
                        updateUploadProgress(index, percent);
                    }
                    @Override public void onSuccess(@NonNull String httpsUrl) {
                        uploadedImageUrls.add(httpsUrl);
                        uploadNextImage(index + 1, user, restaurantId, content);
                    }
                    @Override public void onError(int messageResId) {
                        setSubmitting(false);
                        cleanupUploadedImages();
                        Toast.makeText(WriteReviewActivity.this,
                                messageResId, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void updateUploadProgress(int index, int percent) {
        binding.tvReviewUploadStatus.setText(getString(R.string.review_upload_progress,
                index + 1, selectedImages.size(), percent));
    }

    private void createPendingReview(FirebaseUser user, String restaurantId, String content) {
        syncSelectedRatingsFromViews();
        double rating = (foodRating + spaceRating + serviceRating + priceRating) / 4.0;

        Map<String, Object> review = new HashMap<>();
        boolean entertainment = "entertainment".equalsIgnoreCase(
                getIntent().getStringExtra(EXTRA_PLACE_TYPE));
        review.put("targetType", entertainment ? "entertainment" : "food");
        review.put("targetId", restaurantId);
        if (entertainment) {
            review.put("entertainmentId", restaurantId);
        } else {
            review.put("restaurantId", restaurantId);
        }
        review.put("userId", user.getUid());
        review.put("content", content);
        review.put("rating", rating);
        review.put("foodRating", foodRating);
        review.put("spaceRating", spaceRating);
        review.put("serviceRating", serviceRating);
        review.put("priceRating", priceRating);
        review.put("imageUrls", new ArrayList<>(uploadedImageUrls));
        review.put("likeCount", 0L);
        review.put("status", "pending");
        review.put("createdAt", FieldValue.serverTimestamp());
        review.put("updatedAt", FieldValue.serverTimestamp());

        FirebaseFirestore.getInstance().collection("reviews").add(review)
                .addOnSuccessListener(document -> {
                    Toast.makeText(this, R.string.review_submit_success, Toast.LENGTH_LONG).show();
                    finish();
                })
                .addOnFailureListener(error -> {
                    setSubmitting(false);
                    cleanupUploadedImages();
                    Log.e(TAG, "Review Firestore create failed after image upload", error);
                    Toast.makeText(this, R.string.review_submit_error, Toast.LENGTH_SHORT).show();
                });
    }

    private void cleanupUploadedImages() {
        // Unsigned client uploads cannot securely delete Cloudinary assets.
        // Clearing the list guarantees that a failed batch is never persisted.
        uploadedImageUrls.clear();
    }

    private void setSubmitting(boolean value) {
        submitting = value;
        binding.layoutReviewUploadProgress.setVisibility(value ? View.VISIBLE : View.GONE);
        binding.tvBtnPost.setEnabled(!value);
        binding.tvBtnCancel.setEnabled(!value);
        binding.btnAddReviewPhotos.setEnabled(!value);
        binding.etReviewContent.setEnabled(!value);
        binding.ratingBarFood.setEnabled(!value);
        binding.ratingBarSpace.setEnabled(!value);
        binding.ratingBarService.setEnabled(!value);
        binding.ratingBarPrice.setEnabled(!value);
    }

    private FirebaseUser getVerifiedUserOrRedirect() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null && user.isEmailVerified()) return user;
        Toast.makeText(this, R.string.review_login_required, Toast.LENGTH_SHORT).show();
        Intent intent = new Intent(this,
                user == null ? LoginActivity.class : VerifyEmailActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
        return null;
    }

    private interface RatingSelection {
        void onSelected(float rating);
    }
}
