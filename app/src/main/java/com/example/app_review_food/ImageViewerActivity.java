package com.example.app_review_food;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.core.view.WindowCompat;
import androidx.viewpager2.widget.ViewPager2;

import com.example.app_review_food.databinding.ActivityImageViewerBinding;

import java.util.ArrayList;

public final class ImageViewerActivity extends HueFoodActivity {
    private static final String EXTRA_URLS = "image_urls";
    private static final String EXTRA_POSITION = "image_position";

    public static Intent createIntent(Context context, ArrayList<String> urls, int position) {
        return new Intent(context, ImageViewerActivity.class)
                .putStringArrayListExtra(EXTRA_URLS, urls)
                .putExtra(EXTRA_POSITION, position);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityImageViewerBinding binding = ActivityImageViewerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        WindowCompat.getInsetsController(getWindow(), binding.getRoot())
                .setAppearanceLightStatusBars(false);
        WindowCompat.getInsetsController(getWindow(), binding.getRoot())
                .setAppearanceLightNavigationBars(false);

        ArrayList<String> urls = getIntent().getStringArrayListExtra(EXTRA_URLS);
        if (urls == null || urls.isEmpty()) {
            finish();
            return;
        }
        int startPosition = Math.max(0, Math.min(
                getIntent().getIntExtra(EXTRA_POSITION, 0), urls.size() - 1));
        RestaurantGalleryAdapter adapter = new RestaurantGalleryAdapter(null, true);
        binding.vpImages.setAdapter(adapter);
        adapter.submitList(urls);
        binding.vpImages.setCurrentItem(startPosition, false);
        updateIndicator(binding, startPosition, urls.size());
        binding.vpImages.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override public void onPageSelected(int position) {
                updateIndicator(binding, position, urls.size());
            }
        });
        binding.btnClose.setOnClickListener(v -> finish());
    }

    private void updateIndicator(ActivityImageViewerBinding binding, int position, int count) {
        binding.tvImageIndicator.setText(getString(
                R.string.restaurant_gallery_indicator, position + 1, count));
    }
}
