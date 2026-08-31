package com.example.app_review_food;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.app_review_food.databinding.ActivityProfileListBinding;
import com.example.app_review_food.model.Restaurant;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public class FavoritesActivity extends HueFoodActivity {
    private static final String TAG = "FavoritesActivity";
    public static final String EXTRA_INITIAL_TYPE = "extra_initial_type";
    private ActivityProfileListBinding binding;
    private RestaurantAdapter adapter;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final HashSet<String> validFavoriteIds = new HashSet<>();
    private final List<Restaurant> allFavoriteRestaurants = new ArrayList<>();
    private final List<Restaurant> displayedRestaurants = new ArrayList<>();
    private ListenerRegistration favoritesRegistration;
    private ListenerRegistration entertainmentFavoritesRegistration;
    private final Map<String, String> foodFavoriteDocumentIds = new HashMap<>();
    private final Map<String, String> entertainmentFavoriteDocumentIds = new HashMap<>();
    private int loadVersion;
    private String observedUserId;
    private boolean foodFavoritesLoaded;
    private boolean entertainmentFavoritesLoaded;
    private String placeTypeFilter = "all";

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProfileListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        protectScrollableContentFromBottomNavigation(
                binding.rvItems, binding.bottomNavView);
        binding.toolbar.setTitle(R.string.profile_favorites);
        binding.toolbar.setNavigationIcon(R.drawable.ic_menu);
        binding.toolbar.setNavigationContentDescription(R.string.profile_menu_hint);
        binding.toolbar.setNavigationOnClickListener(v -> NavigationDrawerOverlay.show(this, R.id.drawerFavorites));
        adapter = new RestaurantAdapter(restaurant -> {
            Intent intent = new Intent(this, RestaurantDetailActivity.class);
            intent.putExtra(RestaurantDetailActivity.EXTRA_RESTAURANT, restaurant);
            startActivity(intent);
        }, this::onFavoriteClick);
        binding.rvItems.setLayoutManager(new LinearLayoutManager(this));
        binding.rvItems.setAdapter(adapter);
        binding.scrollFavoriteFilter.setVisibility(View.VISIBLE);
        binding.chipGroupFavoriteFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int checkedId = checkedIds.get(0);
            placeTypeFilter = checkedId == R.id.chipFavoriteFood
                    ? Restaurant.TYPE_FOOD
                    : checkedId == R.id.chipFavoriteEntertainment
                    ? Restaurant.TYPE_ENTERTAINMENT : "all";
            applyPlaceTypeFilter();
        });
        if (Restaurant.TYPE_ENTERTAINMENT.equals(getIntent().getStringExtra(EXTRA_INITIAL_TYPE))) {
            binding.chipFavoriteEntertainment.setChecked(true);
            placeTypeFilter = Restaurant.TYPE_ENTERTAINMENT;
        }
        binding.bottomNavView.setVisibility(View.VISIBLE);
        binding.ivEmptyState.setImageResource(R.drawable.ic_favorite_border);
        binding.tvEmptySubtitle.setText(R.string.favorites_empty_subtitle);
        binding.btnEmptyAction.setVisibility(View.VISIBLE);
        binding.btnEmptyAction.setOnClickListener(v -> openRoot(ExploreActivity.class));
        binding.bottomNavView.setSelectedItemId(R.id.navFavorite);
        binding.bottomNavView.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.navFavorite) return true;
            if (id == R.id.navHome) { openRoot(HomeActivity.class); return true; }
            if (id == R.id.navExplore) { openRoot(ExploreActivity.class); return true; }
            if (id == R.id.navProfile) { openRoot(ProfileActivity.class); return true; }
            return false;
        });
    }

    @Override protected void onStart() {
        super.onStart();
        observeFavorites();
    }

    @Override protected void onResume() {
        super.onResume();
        if (binding.bottomNavView.getSelectedItemId() != R.id.navFavorite) {
            binding.bottomNavView.setSelectedItemId(R.id.navFavorite);
        }
    }

    private void openRoot(Class<?> destination) {
        Intent intent = new Intent(this, destination);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    @Override protected void onStop() {
        stopFavoriteListeners();
        observedUserId = null;
        loadVersion++;
        super.onStop();
    }

    private void observeFavorites() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { finish(); return; }
        stopFavoriteListeners();
        observedUserId = user.getUid();
        foodFavoritesLoaded = false;
        entertainmentFavoritesLoaded = false;
        foodFavoriteDocumentIds.clear();
        entertainmentFavoriteDocumentIds.clear();
        validFavoriteIds.clear();
        allFavoriteRestaurants.clear();
        displayedRestaurants.clear();
        loadVersion++;
        adapter.submitList(displayedRestaurants);
        adapter.setFavoriteRestaurantIds(new HashSet<>());
        showLoading(true);
        String userId = observedUserId;
        favoritesRegistration = db.collection("favorites")
                .whereEqualTo("userId", userId)
                .addSnapshotListener((snapshot, error) -> {
                    if (!isCurrentObservedUser(userId)) return;
                    if (error != null) {
                        Log.e(TAG, "Không thể tải favorites", error);
                        showError();
                        return;
                    }
                    foodFavoriteDocumentIds.clear();
                    if (snapshot != null) {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            if (!userId.equals(document.getString("userId"))) continue;
                            String restaurantId = document.getString("restaurantId");
                            if (isNonBlank(restaurantId)
                                    && !isNonBlank(document.getString("entertainmentId"))) {
                                foodFavoriteDocumentIds.put(restaurantId.trim(), document.getId());
                            } else {
                                Log.w(TAG, "Bỏ qua food favorite sai schema: " + document.getId());
                            }
                        }
                    }
                    foodFavoritesLoaded = true;
                    rebuildFavoritesWhenReady();
                });
        entertainmentFavoritesRegistration = db.collection("entertainmentFavorites")
                .whereEqualTo("userId", userId)
                .addSnapshotListener((snapshot, error) -> {
                    if (!isCurrentObservedUser(userId)) return;
                    if (error != null) {
                        Log.e(TAG, "Không thể tải entertainmentFavorites", error);
                        showError();
                        return;
                    }
                    entertainmentFavoriteDocumentIds.clear();
                    if (snapshot != null) {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            if (!userId.equals(document.getString("userId"))) continue;
                            String id = document.getString("entertainmentId");
                            if (isNonBlank(id)
                                    && !isNonBlank(document.getString("restaurantId"))) {
                                entertainmentFavoriteDocumentIds.put(id.trim(), document.getId());
                            } else {
                                Log.w(TAG, "Bỏ qua entertainment favorite sai schema: "
                                        + document.getId());
                            }
                        }
                    }
                    entertainmentFavoritesLoaded = true;
                    rebuildFavoritesWhenReady();
                });
    }

    private void stopFavoriteListeners() {
        if (favoritesRegistration != null) {
            favoritesRegistration.remove();
            favoritesRegistration = null;
        }
        if (entertainmentFavoritesRegistration != null) {
            entertainmentFavoritesRegistration.remove();
            entertainmentFavoritesRegistration = null;
        }
    }

    private boolean isCurrentObservedUser(String userId) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        return currentUser != null && userId.equals(observedUserId)
                && userId.equals(currentUser.getUid());
    }

    private static boolean isNonBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private void rebuildFavoritesWhenReady() {
        if (!foodFavoritesLoaded || !entertainmentFavoritesLoaded) return;
        rebuildFavorites();
    }

    private void rebuildFavorites() {
        loadRestaurants(++loadVersion);
    }

    private void loadRestaurants(int version) {
        List<String> foodIds = new ArrayList<>(foodFavoriteDocumentIds.keySet());
        List<String> entertainmentIds = new ArrayList<>(entertainmentFavoriteDocumentIds.keySet());
        List<String> ids = new ArrayList<>(foodIds);
        ids.addAll(entertainmentIds);
        if (ids.isEmpty()) {
            allFavoriteRestaurants.clear();
            displayedRestaurants.clear();
            validFavoriteIds.clear();
            adapter.submitList(displayedRestaurants);
            adapter.setFavoriteRestaurantIds(new HashSet<>());
            showEmpty();
            return;
        }
        List<QueryBatch> batches = new ArrayList<>();
        addBatches(batches, "Restaurants", foodIds, Restaurant.TYPE_FOOD);
        addBatches(batches, "entertainments", entertainmentIds, Restaurant.TYPE_ENTERTAINMENT);
        List<Restaurant> loaded = new ArrayList<>();
        int[] completed = {0};
        for (QueryBatch batch : batches) {
            db.collection(batch.collection)
                    .whereIn(FieldPath.documentId(), batch.ids)
                    .get()
                    .addOnCompleteListener(task -> {
                if (version != loadVersion) return;
                completed[0]++;
                if (task.isSuccessful()) {
                    for (DocumentSnapshot document : task.getResult().getDocuments()) {
                        Restaurant restaurant = document.toObject(Restaurant.class);
                        String storedPlaceType = document.getString("placeType");
                        boolean expectedType = !isNonBlank(storedPlaceType)
                                || batch.placeType.equalsIgnoreCase(storedPlaceType.trim());
                        if (restaurant != null && isNonBlank(restaurant.getName()) && expectedType) {
                            restaurant.setId(document.getId());
                            restaurant.setPlaceType(batch.placeType);
                            loaded.add(restaurant);
                        } else {
                            Log.w(TAG, "Bỏ qua favorite orphan/sai loại: " + batch.collection
                                    + "/" + document.getId());
                        }
                    }
                }
                if (completed[0] == batches.size()) {
                    allFavoriteRestaurants.clear();
                    allFavoriteRestaurants.addAll(loaded);
                    validFavoriteIds.clear();
                    for (Restaurant restaurant : loaded) validFavoriteIds.add(restaurant.getId());
                    adapter.setFavoriteRestaurantIds(new HashSet<>(validFavoriteIds));
                    applyPlaceTypeFilter();
                }
            });
        }
    }

    private static void addBatches(List<QueryBatch> batches, String collection,
                                   List<String> ids, String placeType) {
        for (int start = 0; start < ids.size(); start += 30) {
            batches.add(new QueryBatch(collection,
                    new ArrayList<>(ids.subList(start, Math.min(start + 30, ids.size()))), placeType));
        }
    }

    private static final class QueryBatch {
        final String collection;
        final List<String> ids;
        final String placeType;
        QueryBatch(String collection, List<String> ids, String placeType) {
            this.collection = collection; this.ids = ids; this.placeType = placeType;
        }
    }

    private void onFavoriteClick(Restaurant restaurant, boolean shouldFavorite) {
        if (shouldFavorite) return;
        boolean entertainment = restaurant.isEntertainment();
        String favoriteDocumentId = entertainment
                ? entertainmentFavoriteDocumentIds.get(restaurant.getId())
                : foodFavoriteDocumentIds.get(restaurant.getId());
        if (favoriteDocumentId == null) {
            adapter.setFavoriteState(restaurant.getId(), true);
            Toast.makeText(this, R.string.home_favorite_error, Toast.LENGTH_SHORT).show();
            return;
        }

        int oldIndex = displayedRestaurants.indexOf(restaurant);
        allFavoriteRestaurants.remove(restaurant);
        displayedRestaurants.remove(restaurant);
        validFavoriteIds.remove(restaurant.getId());
        adapter.submitList(displayedRestaurants);
        if (displayedRestaurants.isEmpty()) showEmpty();

        db.collection(entertainment ? "entertainmentFavorites" : "favorites")
                .document(favoriteDocumentId).delete()
                .addOnFailureListener(error -> {
                    Log.e(TAG, "Không thể xóa favorite " + favoriteDocumentId, error);
                    int restoreIndex = Math.max(0, Math.min(oldIndex, displayedRestaurants.size()));
                    if (!allFavoriteRestaurants.contains(restaurant)) allFavoriteRestaurants.add(restaurant);
                    displayedRestaurants.add(restoreIndex, restaurant);
                    validFavoriteIds.add(restaurant.getId());
                    adapter.submitList(displayedRestaurants);
                    adapter.setFavoriteRestaurantIds(new HashSet<>(validFavoriteIds));
                    binding.layoutEmpty.setVisibility(View.GONE);
                    Toast.makeText(this, R.string.home_favorite_error, Toast.LENGTH_SHORT).show();
                });
    }

    private void showEmpty() {
        showLoading(false);
        binding.tvEmpty.setText(R.string.favorites_empty);
        binding.tvEmptySubtitle.setText(R.string.favorites_empty_subtitle);
        binding.btnEmptyAction.setVisibility(View.VISIBLE);
        binding.layoutEmpty.setVisibility(View.VISIBLE);
    }

    private void applyPlaceTypeFilter() {
        displayedRestaurants.clear();
        for (Restaurant restaurant : allFavoriteRestaurants) {
            if ("all".equals(placeTypeFilter)
                    || placeTypeFilter.equals(restaurant.getPlaceType())) {
                displayedRestaurants.add(restaurant);
            }
        }
        adapter.submitList(displayedRestaurants);
        adapter.setFavoriteRestaurantIds(new HashSet<>(validFavoriteIds));
        binding.toolbar.setTitle(Restaurant.TYPE_ENTERTAINMENT.equals(placeTypeFilter)
                ? R.string.favorites_entertainment_title
                : Restaurant.TYPE_FOOD.equals(placeTypeFilter)
                ? R.string.favorites_food_title : R.string.profile_favorites);
        showLoading(false);
        if (displayedRestaurants.isEmpty()) showEmpty();
        else binding.layoutEmpty.setVisibility(View.GONE);
    }

    private void showError() {
        showLoading(false);
        binding.tvEmpty.setText(R.string.favorites_error);
        binding.tvEmptySubtitle.setText(R.string.common_try_again_later);
        binding.btnEmptyAction.setVisibility(View.GONE);
        binding.layoutEmpty.setVisibility(View.VISIBLE);
        Toast.makeText(this, R.string.favorites_error, Toast.LENGTH_LONG).show();
    }

    private void showLoading(boolean value) {
        binding.progressList.setVisibility(value ? View.VISIBLE : View.GONE);
        if (value) binding.layoutEmpty.setVisibility(View.GONE);
    }
}
