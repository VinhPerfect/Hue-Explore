package com.example.app_review_food;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.viewpager2.widget.ViewPager2;

import com.example.app_review_food.databinding.ActivityRestaurantDetailBinding;
import com.example.app_review_food.model.Restaurant;
import com.example.app_review_food.model.RestaurantMenuItem;
import com.example.app_review_food.model.RestaurantVideo;
import com.example.app_review_food.model.Review;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.example.app_review_food.auth.LoginActivity;
import com.example.app_review_food.auth.VerifyEmailActivity;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import java.util.Locale;

public class RestaurantDetailActivity extends HueFoodActivity {

    public static final String EXTRA_RESTAURANT = "extra_restaurant";
    public static final String EXTRA_DISTANCE_METERS = "extra_distance_meters";
    private static final String TAG = "RestaurantDetail";

    private ActivityRestaurantDetailBinding binding;
    private Restaurant currentRestaurant;
    private GoogleMap miniMap;
    private boolean mapLifecycleInitialized;
    private boolean mapInitializationFailed;
    private boolean favorite;
    private String favoriteDocumentId;
    private final MenuItemAdapter menuItemAdapter = new MenuItemAdapter();
    private final RestaurantVideoAdapter videoAdapter =
            new RestaurantVideoAdapter(this::openOriginalVideo);
    private final ArrayList<String> galleryImages = new ArrayList<>();
    private final RestaurantGalleryAdapter galleryAdapter =
            new RestaurantGalleryAdapter(this::openGalleryImage, true);
    private final RestaurantReviewAdapter reviewAdapter =
            new RestaurantReviewAdapter(this::openReviewImages,
                    review -> UserReportDialog.show(this, review.getId(), "review"));
    private ListenerRegistration reviewsRegistration;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRestaurantDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        Restaurant restaurant = (Restaurant) getIntent().getSerializableExtra(EXTRA_RESTAURANT);
        if (restaurant == null) {
            Toast.makeText(this, R.string.restaurant_not_found, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        currentRestaurant = restaurant;
        binding.vpRestaurantGallery.setAdapter(galleryAdapter);
        binding.vpRestaurantGallery.registerOnPageChangeCallback(
                new ViewPager2.OnPageChangeCallback() {
                    @Override public void onPageSelected(int position) {
                        updateGalleryIndicator(position);
                    }
                });
        moveReviewsBeforeMap();
        binding.rvMenuItems.setLayoutManager(new LinearLayoutManager(
                this, LinearLayoutManager.HORIZONTAL, false));
        binding.rvMenuItems.setAdapter(menuItemAdapter);
        loadMenuItems(restaurant.getId());
        binding.rvReviews.setLayoutManager(new LinearLayoutManager(this));
        binding.rvReviews.setAdapter(reviewAdapter);
        loadApprovedReviews(restaurant.getId());
        binding.rvRestaurantVideos.setLayoutManager(new LinearLayoutManager(
                this, LinearLayoutManager.HORIZONTAL, false));
        binding.rvRestaurantVideos.setAdapter(videoAdapter);
        binding.btnViewAllVideos.setOnClickListener(view -> startActivity(
                RestaurantVideosActivity.createIntent(
                        this, restaurant.getId(), restaurant.getName(),
                        restaurant.isEntertainment() ? "entertainment" : "food")));
        binding.btnTikTokVideoSearch.setOnClickListener(view -> openTikTokSearch());
        loadRestaurantVideos(restaurant.getId());
        initializeMiniMap(savedInstanceState);
        showRestaurant(restaurant);
        observeRestaurant(restaurant.getId());
        recordViewHistory(restaurant.getId());
        loadFavoriteState(restaurant.getId());

        // Nút quay lại
        binding.btnBack.setOnClickListener(v -> finish());
        binding.layoutDirections.setOnClickListener(v -> openDirections());
        binding.cardMap.setOnClickListener(v -> openDirections());
        binding.btnDirectionsAction.setOnClickListener(v -> openDirections());

        // Nút viết đánh giá (FAB)
        binding.fabWriteReview.setOnClickListener(v -> {
            if (getVerifiedUserOrRedirect() == null) {
                return;
            }
            Intent intent = new Intent(RestaurantDetailActivity.this, WriteReviewActivity.class);
            intent.putExtra("restaurantId", restaurant.getId());
            intent.putExtra(WriteReviewActivity.EXTRA_PLACE_TYPE,
                    currentRestaurant == null
                            ? Restaurant.TYPE_FOOD : currentRestaurant.getPlaceType());
            startActivity(intent);
        });

        // Nút yêu thích
        binding.btnFavoriteHero.setOnClickListener(v -> toggleFavorite());
        binding.btnFavoriteAction.setOnClickListener(v -> toggleFavorite());
        binding.btnReportHero.setOnClickListener(v -> UserReportDialog.show(this,
                restaurant.getId(), restaurant.isEntertainment() ? "entertainment" : "food"));
    }

    private FirebaseUser getVerifiedUserOrRedirect() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null && user.isEmailVerified()) return user;
        Toast.makeText(this, R.string.authentication_required, Toast.LENGTH_SHORT).show();
        Intent intent = new Intent(this,
                user == null ? LoginActivity.class : VerifyEmailActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
        return null;
    }

    private void showRestaurant(Restaurant restaurant) {
        binding.tvRestaurantName.setText(valueOrFallback(restaurant.getName(), getString(R.string.restaurant_name_missing)));
        binding.tvRestaurantAddress.setText(valueOrFallback(restaurant.getAddress(), getString(R.string.restaurant_address_placeholder)));
        String description = restaurant.getDescription();
        binding.tvRestaurantDescription.setVisibility(
                description == null || description.trim().isEmpty() ? View.GONE : View.VISIBLE);
        if (description != null && !description.trim().isEmpty()) {
            binding.tvRestaurantDescription.setText(description.trim());
        }
        binding.tvMapAddress.setText(valueOrFallback(restaurant.getAddress(), getString(R.string.restaurant_address_placeholder)));
        binding.tvOpenHours.setText(valueOrFallback(restaurant.getOpenTime(), getString(R.string.restaurant_not_updated)));
        binding.tvPriceRange.setText(valueOrFallback(restaurant.getPriceRange(), getString(R.string.restaurant_not_updated)));
        boolean hasReviews = restaurant.getReviewCount() > 0;
        binding.chipRating.setVisibility(hasReviews ? View.VISIBLE : View.GONE);
        binding.tvOverallRating.setText(hasReviews
                ? String.format(Locale.getDefault(), "%.1f", restaurant.getRating()) : "");
        binding.chipTagViet.setText(valueOrFallback(restaurant.getCategory(), getString(R.string.restaurant_category_other)));
        binding.tvSectionMenu.setText(restaurant.isEntertainment()
                ? R.string.restaurant_services_title : R.string.restaurant_menu_title);
        binding.tvCriteriaFoodLabel.setText(restaurant.isEntertainment()
                ? R.string.restaurant_criteria_experience : R.string.restaurant_criteria_food);
        binding.tvCriteriaServiceLabel.setText(restaurant.isEntertainment()
                ? R.string.restaurant_criteria_entertainment_service
                : R.string.restaurant_criteria_service);
        binding.tvSectionReviews.setText(getString(R.string.restaurant_reviews_format, restaurant.getReviewCount()));
        String meta = hasReviews
                ? getString(R.string.restaurant_review_count, restaurant.getReviewCount())
                : getString(R.string.restaurant_no_reviews);
        double distanceMeters = getIntent().getDoubleExtra(EXTRA_DISTANCE_METERS, -1d);
        if (distanceMeters >= 0d && Double.isFinite(distanceMeters)) {
            meta += " " + getString(R.string.restaurant_meta_separator) + " "
                    + getString(R.string.restaurant_distance_km, distanceMeters / 1000d);
        }
        binding.tvRestaurantMeta.setText(meta);
        renderMiniMap();
        updateVideoReviewSection();

        renderGallery(restaurant);
    }

    private void renderGallery(Restaurant restaurant) {
        galleryAdapter.setFallbackDrawable(PlaceVisuals.restaurantFallback(restaurant));
        LinkedHashSet<String> urls = new LinkedHashSet<>();
        for (String url : restaurant.getImageUrls()) {
            if (url != null && !url.trim().isEmpty()) urls.add(url.trim());
        }
        if (urls.isEmpty() && restaurant.getImageUrl() != null
                && !restaurant.getImageUrl().trim().isEmpty()) {
            urls.add(restaurant.getImageUrl().trim());
        }
        if (urls.isEmpty()) urls.add("");
        galleryImages.clear();
        galleryImages.addAll(urls);
        galleryAdapter.submitList(galleryImages);
        int position = Math.min(binding.vpRestaurantGallery.getCurrentItem(),
                Math.max(0, galleryImages.size() - 1));
        binding.vpRestaurantGallery.setCurrentItem(position, false);
        updateGalleryIndicator(position);
    }

    private void updateGalleryIndicator(int position) {
        if (binding == null) return;
        int count = galleryImages.size();
        binding.tvGalleryIndicator.setVisibility(count > 1 ? View.VISIBLE : View.GONE);
        if (count > 0) {
            binding.tvGalleryIndicator.setText(getString(
                    R.string.restaurant_gallery_indicator, position + 1, count));
        }
    }

    private void openGalleryImage(int position) {
        if (galleryImages.isEmpty()) return;
        if (position < 0 || position >= galleryImages.size()
                || galleryImages.get(position) == null
                || galleryImages.get(position).trim().isEmpty()) return;
        startActivity(ImageViewerActivity.createIntent(
                this, new ArrayList<>(galleryImages), position));
    }

    private void moveReviewsBeforeMap() {
        ViewGroup parent = (ViewGroup) binding.layoutReviewsSection.getParent();
        if (parent == null || binding.layoutMapSection.getParent() != parent) return;
        int mapIndex = parent.indexOfChild(binding.layoutMapSection);
        int reviewIndex = parent.indexOfChild(binding.layoutReviewsSection);
        if (reviewIndex > mapIndex) {
            parent.removeView(binding.layoutReviewsSection);
            parent.addView(binding.layoutReviewsSection, mapIndex);
        }
    }

    private void loadFavoriteState(String restaurantId) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || restaurantId == null || restaurantId.trim().isEmpty()) {
            renderFavoriteState(false);
            return;
        }
        String collection = isEntertainmentTarget() ? "entertainmentFavorites" : "favorites";
        String idField = isEntertainmentTarget() ? "entertainmentId" : "restaurantId";
        FirebaseFirestore.getInstance().collection(collection)
                .whereEqualTo("userId", user.getUid())
                .whereEqualTo(idField, restaurantId)
                .get()
                .addOnSuccessListener(snapshot -> {
                    favoriteDocumentId = snapshot.isEmpty()
                            ? null : snapshot.getDocuments().get(0).getId();
                    renderFavoriteState(favoriteDocumentId != null);
                })
                .addOnFailureListener(error -> {
                    Log.e(TAG, "Unable to load favorite state.", error);
                    renderFavoriteState(false);
                });
    }

    private void toggleFavorite() {
        FirebaseUser user = getVerifiedUserOrRedirect();
        Restaurant restaurant = currentRestaurant;
        if (user == null || restaurant == null) return;

        binding.btnFavoriteHero.setEnabled(false);
        binding.btnFavoriteAction.setEnabled(false);
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        if (favorite) {
            String documentId = favoriteDocumentId != null
                    ? favoriteDocumentId : user.getUid() + "_" + restaurant.getId();
            db.collection(isEntertainmentTarget() ? "entertainmentFavorites" : "favorites")
                    .document(documentId).delete()
                    .addOnSuccessListener(unused -> {
                        favoriteDocumentId = null;
                        renderFavoriteState(false);
                    })
                    .addOnFailureListener(this::handleFavoriteFailure);
            return;
        }

        String documentId = user.getUid() + "_" + restaurant.getId();
        Map<String, Object> data = new HashMap<>();
        data.put("userId", user.getUid());
        data.put(isEntertainmentTarget() ? "entertainmentId" : "restaurantId", restaurant.getId());
        data.put("createdAt", FieldValue.serverTimestamp());
        data.put("updatedAt", FieldValue.serverTimestamp());
        db.collection(isEntertainmentTarget() ? "entertainmentFavorites" : "favorites")
                .document(documentId)
                .set(data, SetOptions.merge())
                .addOnSuccessListener(unused -> {
                    favoriteDocumentId = documentId;
                    renderFavoriteState(true);
                })
                .addOnFailureListener(this::handleFavoriteFailure);
    }

    private void renderFavoriteState(boolean value) {
        favorite = value;
        binding.btnFavoriteHero.setEnabled(true);
        binding.btnFavoriteAction.setEnabled(true);
        binding.btnFavoriteHero.setIconResource(value
                ? R.drawable.ic_favorite : R.drawable.ic_favorite_border);
        binding.btnFavoriteAction.setIconResource(value
                ? R.drawable.ic_favorite : R.drawable.ic_favorite_border);
        binding.btnFavoriteAction.setText(value
                ? R.string.restaurant_unfavorite_action : R.string.restaurant_favorite_action);
        binding.btnFavoriteHero.setContentDescription(getString(value
                ? R.string.home_remove_favorite : R.string.home_add_favorite));
    }

    private void handleFavoriteFailure(Exception error) {
        Log.e(TAG, "Unable to update favorite state.", error);
        renderFavoriteState(favorite);
        Toast.makeText(this, R.string.home_favorite_error, Toast.LENGTH_SHORT).show();
    }

    private void observeRestaurant(String restaurantId) {
        if (restaurantId == null || restaurantId.trim().isEmpty()) return;
        final boolean entertainment = isEntertainmentTarget();

        FirebaseFirestore.getInstance()
                .collection(entertainment ? "entertainments" : "Restaurants")
                .document(restaurantId)
                .addSnapshotListener(this, (snapshot, error) -> {
                    if (error != null || snapshot == null || !snapshot.exists()) return;
                    Restaurant updatedRestaurant = snapshot.toObject(Restaurant.class);
                    if (updatedRestaurant != null) {
                        updatedRestaurant.setId(snapshot.getId());
                        updatedRestaurant.setPlaceType(entertainment
                                ? Restaurant.TYPE_ENTERTAINMENT : Restaurant.TYPE_FOOD);
                        currentRestaurant = updatedRestaurant;
                        showRestaurant(updatedRestaurant);
                    }
                });
    }

    private void loadMenuItems(String restaurantId) {
        boolean entertainment = currentRestaurant != null && currentRestaurant.isEntertainment();
        binding.tvSectionMenu.setText(entertainment
                ? R.string.restaurant_services_title : R.string.restaurant_menu_title);
        binding.tvSectionMenu.setVisibility(View.VISIBLE);
        binding.layoutMenuItemsContainer.setVisibility(View.VISIBLE);
        if (restaurantId == null || restaurantId.trim().isEmpty()) {
            if (entertainment) hideMenuSection();
            else showMenuMessage(R.string.menu_items_empty);
            return;
        }

        binding.progressMenuItems.setVisibility(View.VISIBLE);
        binding.tvMenuItemsEmpty.setVisibility(View.GONE);
        FirebaseFirestore.getInstance()
                .collection(isEntertainmentTarget() ? "entertainmentServices" : "menuItems")
                .whereEqualTo(isEntertainmentTarget() ? "entertainmentId" : "restaurantId", restaurantId)
                .get()
                .addOnSuccessListener(snapshot -> {
                    if (binding == null) return;
                    List<RestaurantMenuItem> items = new ArrayList<>();
                    snapshot.getDocuments().forEach(document -> {
                        RestaurantMenuItem item = document.toObject(RestaurantMenuItem.class);
                        if (item != null) {
                            item.setId(document.getId());
                            if (isEntertainmentTarget()) {
                                item.setRestaurantId(document.getString("entertainmentId"));
                                item.setItemType(valueOrFallback(
                                        document.getString("serviceType"), "service"));
                            }
                            items.add(item);
                        }
                    });
                    items.sort((first, second) -> valueOrFallback(first.getName(), "")
                            .compareToIgnoreCase(valueOrFallback(second.getName(), "")));
                    menuItemAdapter.submitList(items);
                    binding.progressMenuItems.setVisibility(View.GONE);
                    if (items.isEmpty() && currentRestaurant != null
                            && currentRestaurant.isEntertainment()) {
                        hideMenuSection();
                        return;
                    }
                    binding.tvSectionMenu.setVisibility(View.VISIBLE);
                    binding.layoutMenuItemsContainer.setVisibility(View.VISIBLE);
                    binding.rvMenuItems.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
                    binding.tvMenuItemsEmpty.setText(R.string.menu_items_empty);
                    binding.tvMenuItemsEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
                })
                .addOnFailureListener(error -> {
                    Log.e(TAG, "Unable to load restaurant menu.", error);
                    if (binding != null) showMenuMessage(R.string.menu_items_error);
                });
    }

    private void showMenuMessage(int messageResId) {
        binding.tvSectionMenu.setVisibility(View.VISIBLE);
        binding.layoutMenuItemsContainer.setVisibility(View.VISIBLE);
        binding.progressMenuItems.setVisibility(View.GONE);
        binding.rvMenuItems.setVisibility(View.GONE);
        binding.tvMenuItemsEmpty.setText(messageResId);
        binding.tvMenuItemsEmpty.setVisibility(View.VISIBLE);
    }

    private void hideMenuSection() {
        menuItemAdapter.submitList(new ArrayList<>());
        binding.progressMenuItems.setVisibility(View.GONE);
        binding.rvMenuItems.setVisibility(View.GONE);
        binding.tvMenuItemsEmpty.setVisibility(View.GONE);
        binding.tvSectionMenu.setVisibility(View.GONE);
        binding.layoutMenuItemsContainer.setVisibility(View.GONE);
    }

    private void loadRestaurantVideos(String restaurantId) {
        videoAdapter.submitList(new ArrayList<>());
        binding.rvRestaurantVideos.setVisibility(View.GONE);
        binding.layoutFeaturedVideosHeader.setVisibility(View.GONE);
        binding.btnViewAllVideos.setVisibility(View.GONE);
        updateVideoReviewSection();
        if (restaurantId == null || restaurantId.trim().isEmpty()) return;

        FirebaseFirestore.getInstance()
                .collection(isEntertainmentTarget() ? "entertainmentVideos" : "restaurantVideos")
                .whereEqualTo(isEntertainmentTarget() ? "entertainmentId" : "restaurantId", restaurantId)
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
                    Log.d(TAG, "VideoReview restaurantId=" + restaurantId
                            + " count=" + videos.size());
                    videos.sort((first, second) -> {
                        if (first.getCreatedAt() == null && second.getCreatedAt() == null) return 0;
                        if (first.getCreatedAt() == null) return 1;
                        if (second.getCreatedAt() == null) return -1;
                        return second.getCreatedAt().compareTo(first.getCreatedAt());
                    });
                    videoAdapter.submitList(videos);
                    binding.rvRestaurantVideos.setVisibility(
                            videos.isEmpty() ? View.GONE : View.VISIBLE);
                    binding.layoutFeaturedVideosHeader.setVisibility(
                            videos.isEmpty() ? View.GONE : View.VISIBLE);
                    binding.btnViewAllVideos.setVisibility(
                            videos.size() >= 2 ? View.VISIBLE : View.GONE);
                    updateVideoReviewSection();
                })
                .addOnFailureListener(error -> {
                    Log.e(TAG, "Unable to load restaurant video metadata.", error);
                    if (binding != null) updateVideoReviewSection();
                });
    }

    private void updateVideoReviewSection() {
        if (binding == null) return;
        String placeName = currentRestaurant == null ? null : currentRestaurant.getName();
        boolean canSearch = placeName != null && !placeName.trim().isEmpty();
        boolean hasFeaturedVideos = videoAdapter.getItemCount() > 0;

        binding.tvVideoSearchPlace.setVisibility(canSearch ? View.VISIBLE : View.GONE);
        binding.tvVideoSearchDescription.setVisibility(canSearch ? View.VISIBLE : View.GONE);
        binding.btnTikTokVideoSearch.setVisibility(canSearch ? View.VISIBLE : View.GONE);
        if (canSearch) {
            binding.tvVideoSearchPlace.setText(getString(
                    R.string.video_review_search_place, placeName.trim()));
        }
        binding.layoutVideoReviews.setVisibility(
                canSearch || hasFeaturedVideos ? View.VISIBLE : View.GONE);
    }

    private void openTikTokSearch() {
        VideoUrlLauncher.openTikTokSearch(
                this, currentRestaurant == null ? null : currentRestaurant.getName());
    }

    private void loadApprovedReviews(String restaurantId) {
        binding.rvReviews.setVisibility(View.GONE);
        binding.tvReviewsEmpty.setVisibility(View.GONE);
        if (restaurantId == null || restaurantId.trim().isEmpty()) {
            binding.tvReviewsEmpty.setVisibility(View.VISIBLE);
            return;
        }
        com.google.firebase.firestore.Query reviewsQuery = FirebaseFirestore.getInstance()
                .collection("reviews");
        if (isEntertainmentTarget()) {
            reviewsQuery = reviewsQuery
                    .whereEqualTo("targetType", "entertainment")
                    .whereEqualTo("targetId", restaurantId);
        } else {
            reviewsQuery = reviewsQuery.whereEqualTo("restaurantId", restaurantId);
        }
        if (reviewsRegistration != null) reviewsRegistration.remove();
        reviewsRegistration = reviewsQuery.whereEqualTo("status", "approved")
                .addSnapshotListener((snapshot, error) -> {
                    if (binding == null) return;
                    if (error != null || snapshot == null) {
                        Log.e(TAG, "Unable to load approved reviews.", error);
                        binding.tvReviewsEmpty.setVisibility(View.VISIBLE);
                        return;
                    }
                    List<Review> reviews = new ArrayList<>();
                    double sumOverall = 0, sumFood = 0, sumSpace = 0, sumService = 0, sumPrice = 0;
                    int foodCount = 0, spaceCount = 0, serviceCount = 0, priceCount = 0;
                    for (com.google.firebase.firestore.DocumentSnapshot document : snapshot.getDocuments()) {
                        Review review = document.toObject(Review.class);
                        if (review != null) {
                            review.setId(document.getId());
                            reviews.add(review);
                            Double overall = document.getDouble("rating");
                            if (overall != null) sumOverall += overall;
                            Double food = document.getDouble("foodRating");
                            if (food != null) { sumFood += food; foodCount++; }
                            Double space = document.getDouble("spaceRating");
                            if (space != null) { sumSpace += space; spaceCount++; }
                            Double service = document.getDouble("serviceRating");
                            if (service != null) { sumService += service; serviceCount++; }
                            Double price = document.getDouble("priceRating");
                            if (price != null) { sumPrice += price; priceCount++; }
                        }
                    }
                    reviews.sort((first, second) -> {
                        if (first.getCreatedAt() == null && second.getCreatedAt() == null) return 0;
                        if (first.getCreatedAt() == null) return 1;
                        if (second.getCreatedAt() == null) return -1;
                        return second.getCreatedAt().compareTo(first.getCreatedAt());
                    });
                    reviewAdapter.submitList(reviews);
                    binding.tvSectionReviews.setText(getString(
                            R.string.restaurant_reviews_format, reviews.size()));
                    binding.rvReviews.setVisibility(reviews.isEmpty() ? View.GONE : View.VISIBLE);
                    binding.tvReviewsEmpty.setVisibility(reviews.isEmpty() ? View.VISIBLE : View.GONE);
                    int approvedCount = reviews.size();
                    double overallAverage = approvedCount == 0 ? 0d : sumOverall / approvedCount;
                    currentRestaurant.setRating(overallAverage);
                    currentRestaurant.setReviewCount(approvedCount);
                    binding.chipRating.setVisibility(approvedCount > 0 ? View.VISIBLE : View.GONE);
                    binding.tvOverallRating.setText(approvedCount > 0
                            ? String.format(Locale.getDefault(), "%.1f", overallAverage) : "");

                    if (foodCount + spaceCount + serviceCount + priceCount > 0) {
                        binding.tvSectionDetailedRating.setVisibility(View.VISIBLE);
                        binding.dividerDetailedRating.setVisibility(View.VISIBLE);
                        binding.layoutCriteriaFood.setVisibility(foodCount > 0 ? View.VISIBLE : View.GONE);
                        if (foodCount > 0) setCriterion(binding.pbCriteriaFood,
                                binding.tvCriteriaFoodScore, sumFood / foodCount);
                        binding.layoutCriteriaSpace.setVisibility(spaceCount > 0 ? View.VISIBLE : View.GONE);
                        if (spaceCount > 0) setCriterion(binding.pbCriteriaSpace,
                                binding.tvCriteriaSpaceScore, sumSpace / spaceCount);
                        binding.layoutCriteriaService.setVisibility(serviceCount > 0 ? View.VISIBLE : View.GONE);
                        if (serviceCount > 0) setCriterion(binding.pbCriteriaService,
                                binding.tvCriteriaServiceScore, sumService / serviceCount);
                        binding.layoutCriteriaPrice.setVisibility(priceCount > 0 ? View.VISIBLE : View.GONE);
                        if (priceCount > 0) setCriterion(binding.pbCriteriaPrice,
                                binding.tvCriteriaPriceScore, sumPrice / priceCount);
                    } else {
                        binding.tvSectionDetailedRating.setVisibility(View.GONE);
                        binding.dividerDetailedRating.setVisibility(View.GONE);
                        binding.layoutCriteriaFood.setVisibility(View.GONE);
                        binding.layoutCriteriaSpace.setVisibility(View.GONE);
                        binding.layoutCriteriaService.setVisibility(View.GONE);
                        binding.layoutCriteriaPrice.setVisibility(View.GONE);
                    }
                });
    }

    private void setCriterion(android.widget.ProgressBar progressBar,
                              android.widget.TextView scoreView, double average) {
        progressBar.setProgress((int) Math.round(average * 20d));
        scoreView.setText(String.format(Locale.getDefault(), "%.1f", average));
    }

    private void openReviewImages(int position, List<String> urls) {
        if (urls == null || urls.isEmpty()) return;
        startActivity(ImageViewerActivity.createIntent(
                this, new ArrayList<>(urls), position));
    }

    private void openOriginalVideo(RestaurantVideo video) {
        VideoUrlLauncher.open(this, video);
    }

    private void openDirections() {
        Restaurant restaurant = currentRestaurant;
        if (restaurant == null || !restaurant.hasValidLocation()) {
            Toast.makeText(this, R.string.restaurant_location_missing, Toast.LENGTH_SHORT).show();
            return;
        }

        String destination = restaurant.getLocationLatitude() + ","
                + restaurant.getLocationLongitude();
        Intent googleMapsIntent = new Intent(
                Intent.ACTION_VIEW,
                Uri.parse("google.navigation:q=" + destination));
        googleMapsIntent.setPackage("com.google.android.apps.maps");

        try {
            startActivity(googleMapsIntent);
        } catch (ActivityNotFoundException mapsError) {
            Log.e(TAG, "Google Maps is not available; opening web directions.", mapsError);
            Uri webDirections = new Uri.Builder()
                    .scheme("https")
                    .authority("www.google.com")
                    .appendPath("maps")
                    .appendPath("dir")
                    .appendPath("")
                    .appendQueryParameter("api", "1")
                    .appendQueryParameter("destination", destination)
                    .build();
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, webDirections));
            } catch (ActivityNotFoundException browserError) {
                Log.e(TAG, "No compatible map or browser app is available.", browserError);
                Toast.makeText(this,
                        R.string.map_app_unavailable,
                        Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void initializeMiniMap(Bundle savedInstanceState) {
        if (BuildConfig.MAPS_API_KEY == null
                || BuildConfig.MAPS_API_KEY.trim().isEmpty()
                || "DEFAULT_API_KEY".equals(BuildConfig.MAPS_API_KEY)) {
            Log.w(TAG, "Maps SDK key is not configured; mini map is unavailable.");
            mapInitializationFailed = true;
            showMapMessage(R.string.map_load_error);
            return;
        }
        try {
            binding.mapView.onCreate(savedInstanceState);
            mapLifecycleInitialized = true;
            binding.progressMap.setVisibility(View.VISIBLE);
            binding.tvMapMessage.setVisibility(View.GONE);
            binding.mapView.getMapAsync(googleMap -> {
                miniMap = googleMap;
                miniMap.getUiSettings().setAllGesturesEnabled(false);
                miniMap.getUiSettings().setMapToolbarEnabled(false);
                miniMap.setOnMapClickListener(location -> openDirections());
                miniMap.setOnMarkerClickListener(marker -> {
                    openDirections();
                    return true;
                });
                renderMiniMap();
            });
        } catch (RuntimeException mapError) {
            Log.e(TAG, "Unable to initialize the restaurant mini map.", mapError);
            mapInitializationFailed = true;
            showMapMessage(R.string.map_load_error);
        }
    }

    private void renderMiniMap() {
        Restaurant restaurant = currentRestaurant;
        if (restaurant == null || !restaurant.hasValidLocation()) {
            if (miniMap != null) {
                miniMap.clear();
            }
            showMapMessage(R.string.restaurant_location_missing);
            return;
        }
        if (mapInitializationFailed) {
            showMapMessage(R.string.map_load_error);
            return;
        }

        binding.mapView.setVisibility(View.VISIBLE);
        binding.tvMapMessage.setVisibility(View.GONE);
        if (miniMap == null) {
            binding.progressMap.setVisibility(View.VISIBLE);
            return;
        }

        binding.progressMap.setVisibility(View.GONE);
        LatLng restaurantLocation = new LatLng(
                restaurant.getLocationLatitude(), restaurant.getLocationLongitude());
        miniMap.clear();
        Marker marker = miniMap.addMarker(new MarkerOptions()
                .position(restaurantLocation)
                .title(valueOrFallback(restaurant.getName(), getString(R.string.restaurant_name_missing)))
                .snippet(valueOrFallback(restaurant.getAddress(), getString(R.string.restaurant_address_placeholder))));
        miniMap.moveCamera(CameraUpdateFactory.newLatLngZoom(restaurantLocation, 16f));
        if (marker != null) {
            marker.showInfoWindow();
        }
    }

    private void showMapMessage(int messageResId) {
        binding.progressMap.setVisibility(View.GONE);
        binding.mapView.setVisibility(View.INVISIBLE);
        binding.tvMapMessage.setText(messageResId);
        binding.tvMapMessage.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mapLifecycleInitialized) binding.mapView.onStart();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mapLifecycleInitialized) binding.mapView.onResume();
    }

    @Override
    protected void onPause() {
        if (mapLifecycleInitialized) binding.mapView.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (mapLifecycleInitialized) binding.mapView.onStop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (reviewsRegistration != null) reviewsRegistration.remove();
        if (mapLifecycleInitialized) binding.mapView.onDestroy();
        binding = null;
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (mapLifecycleInitialized) binding.mapView.onSaveInstanceState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapLifecycleInitialized && binding != null) binding.mapView.onLowMemory();
    }

    private void recordViewHistory(String restaurantId) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || restaurantId == null || restaurantId.trim().isEmpty()) return;
        Map<String, Object> history = new HashMap<>();
        history.put("userId", user.getUid());
        String targetType = isEntertainmentTarget() ? "entertainment" : "food";
        history.put("targetType", targetType);
        history.put("targetId", restaurantId);
        if (!isEntertainmentTarget()) {
            history.put("restaurantId", restaurantId);
        }
        history.put("viewedAt", FieldValue.serverTimestamp());
        FirebaseFirestore.getInstance().collection("viewHistory")
                .document(user.getUid() + "_" + targetType + "_" + restaurantId)
                .set(history, SetOptions.merge());
    }

    private boolean isEntertainmentTarget() {
        return currentRestaurant != null && currentRestaurant.isEntertainment();
    }

    private static String valueOrFallback(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value;
    }
}
