package com.example.app_review_food;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;

import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.app_review_food.databinding.ActivityRestaurantVideosBinding;
import com.example.app_review_food.model.RestaurantVideo;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.List;

public class RestaurantVideosActivity extends HueFoodActivity {
    private static final String TAG = "RestaurantVideos";
    private static final String EXTRA_RESTAURANT_ID = "extra_restaurant_id";
    private static final String EXTRA_RESTAURANT_NAME = "extra_restaurant_name";
    private static final String EXTRA_TARGET_TYPE = "extra_target_type";

    private ActivityRestaurantVideosBinding binding;
    private final RestaurantVideoAdapter adapter =
            new RestaurantVideoAdapter(video -> VideoUrlLauncher.open(this, video), true);

    public static Intent createIntent(Context context, String restaurantId, String restaurantName,
                                      String targetType) {
        return new Intent(context, RestaurantVideosActivity.class)
                .putExtra(EXTRA_RESTAURANT_ID, restaurantId)
                .putExtra(EXTRA_RESTAURANT_NAME, restaurantName)
                .putExtra(EXTRA_TARGET_TYPE, targetType);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRestaurantVideosBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.toolbarRestaurantVideos.setNavigationOnClickListener(view -> finish());
        binding.rvRestaurantVideosAll.setLayoutManager(new LinearLayoutManager(this));
        binding.rvRestaurantVideosAll.setAdapter(adapter);

        String restaurantId = getIntent().getStringExtra(EXTRA_RESTAURANT_ID);
        String restaurantName = getIntent().getStringExtra(EXTRA_RESTAURANT_NAME);
        if (restaurantName != null && !restaurantName.trim().isEmpty()) {
            binding.tvRestaurantVideoSubtitle.setText(getString(
                    R.string.video_review_list_subtitle, restaurantName.trim()));
        } else {
            binding.tvRestaurantVideoSubtitle.setVisibility(View.GONE);
        }
        loadVideos(restaurantId, getIntent().getStringExtra(EXTRA_TARGET_TYPE));
    }

    private void loadVideos(String restaurantId, String targetType) {
        binding.progressRestaurantVideos.setVisibility(View.VISIBLE);
        binding.tvRestaurantVideosEmpty.setVisibility(View.GONE);
        binding.rvRestaurantVideosAll.setVisibility(View.GONE);
        if (restaurantId == null || restaurantId.trim().isEmpty()) {
            showEmpty();
            return;
        }
        boolean entertainment = "entertainment".equalsIgnoreCase(targetType);
        String collection = entertainment ? "entertainmentVideos" : "restaurantVideos";
        String idField = entertainment ? "entertainmentId" : "restaurantId";
        FirebaseFirestore.getInstance().collection(collection)
                .whereEqualTo(idField, restaurantId)
                .whereEqualTo("active", true)
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (binding == null) return;
                    List<RestaurantVideo> videos = new ArrayList<>();
                    snapshot.getDocuments().forEach(document -> {
                        RestaurantVideo video = document.toObject(RestaurantVideo.class);
                        if (video != null && VideoUrlLauncher.isSupportedUrl(video.getVideoUrl())) {
                            video.setId(document.getId());
                            videos.add(video);
                        }
                    });
                    videos.sort((first, second) -> {
                        if (first.getCreatedAt() == null && second.getCreatedAt() == null) return 0;
                        if (first.getCreatedAt() == null) return 1;
                        if (second.getCreatedAt() == null) return -1;
                        return second.getCreatedAt().compareTo(first.getCreatedAt());
                    });
                    Log.d(TAG, "VideoReview restaurantId=" + restaurantId
                            + " count=" + videos.size());
                    adapter.submitList(videos);
                    binding.progressRestaurantVideos.setVisibility(View.GONE);
                    binding.rvRestaurantVideosAll.setVisibility(
                            videos.isEmpty() ? View.GONE : View.VISIBLE);
                    binding.tvRestaurantVideosEmpty.setVisibility(
                            videos.isEmpty() ? View.VISIBLE : View.GONE);
                })
                .addOnFailureListener(error -> {
                    Log.e(TAG, "Unable to load active restaurant videos.", error);
                    if (binding != null) showEmpty();
                });
    }

    private void showEmpty() {
        binding.progressRestaurantVideos.setVisibility(View.GONE);
        binding.rvRestaurantVideosAll.setVisibility(View.GONE);
        binding.tvRestaurantVideosEmpty.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onDestroy() {
        binding = null;
        super.onDestroy();
    }
}
