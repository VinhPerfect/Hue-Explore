package com.example.app_review_food;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.core.view.GravityCompat;

import com.bumptech.glide.Glide;
import com.example.app_review_food.auth.LoginActivity;
import com.example.app_review_food.auth.VerifyEmailActivity;
import com.example.app_review_food.databinding.ActivityHomeBinding;
import com.example.app_review_food.model.Category;
import com.example.app_review_food.model.Restaurant;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

public class HomeActivity extends LocationAwareActivity {
    private static final String TAG = "HomeActivity";
    private static final int FEATURED_LIMIT = 6;

    private ActivityHomeBinding binding;
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final List<Restaurant> allRestaurants = new ArrayList<>();
    private final List<Category> allCategories = new ArrayList<>();
    private final Map<String, String> favoriteDocumentIds = new HashMap<>();
    private final Map<String, String> foodFavoriteDocumentIds = new HashMap<>();
    private final Map<String, String> entertainmentFavoriteDocumentIds = new HashMap<>();
    private final HashSet<String> viewedRestaurantIds = new HashSet<>();
    private RestaurantAdapter restaurantAdapter;
    private RestaurantAdapter featuredAdapter;
    private RestaurantAdapter recommendationAdapter;
    private CategoryAdapter categoryAdapter;
    private ListenerRegistration restaurantRegistration;
    private ListenerRegistration entertainmentRegistration;
    private ListenerRegistration categoryRegistration;
    private ListenerRegistration entertainmentCategoryRegistration;
    private ListenerRegistration favoriteRegistration;
    private ListenerRegistration entertainmentFavoriteRegistration;
    private ListenerRegistration historyRegistration;
    private int pendingInitialLoads;
    private boolean categoriesInitiallyLoaded;
    private boolean entertainmentCategoriesInitiallyLoaded;
    private boolean restaurantsInitiallyLoaded;
    private boolean entertainmentsInitiallyLoaded;
    private boolean exploreMode;
    private boolean syncingBottomNavigation;
    private String selectedPlaceType = Restaurant.TYPE_FOOD;
    private String lastRecommendationInputSignature;
    private String lastRecommendationSignature;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityHomeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        protectScrollableContentFromBottomNavigation(
                binding.nestedScrollView, binding.bottomNavView);
        setupRestaurantList();
        setupFeaturedList();
        setupRecommendationList();
        setupCategoryList();
        setupListeners();
        setupNavigationDrawer();
        setupBackNavigation();
        binding.nestedScrollView.setVisibility(View.INVISIBLE);
        binding.progressHome.setVisibility(View.VISIBLE);
    }

    @Override protected void onStart() {
        super.onStart();
        validateSessionAndLoad();
    }

    @Override protected void onResume() {
        super.onResume();
        syncBottomNavigation(exploreMode ? R.id.navExplore : R.id.navHome);
        if (binding != null) binding.navigationView.setCheckedItem(R.id.drawerHome);
    }

    @Override protected void onStop() {
        removeDataListeners();
        super.onStop();
    }

    private void validateSessionAndLoad() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            showGuestExperience();
            startDataListeners(null);
            return;
        }
        binding.progressHome.setVisibility(View.VISIBLE);
        user.reload().addOnSuccessListener(unused -> {
            FirebaseUser refreshed = auth.getCurrentUser();
            if (refreshed == null) openLoginAndClearTask();
            else if (!refreshed.isEmailVerified()) openVerifyEmailAndClearTask();
            else loadAndValidateProfile(refreshed);
        }).addOnFailureListener(error -> {
            Log.e(TAG, "Không thể reload Firebase user", error);
            Toast.makeText(this, R.string.home_session_error, Toast.LENGTH_LONG).show();
            openLoginAndClearTask();
        });
    }

    private void loadAndValidateProfile(FirebaseUser user) {
        db.collection("users").document(user.getUid()).get().addOnSuccessListener(document -> {
            if (!document.exists()) {
                Log.e(TAG, "Không tồn tại users/" + user.getUid());
                Toast.makeText(this, R.string.profile_missing, Toast.LENGTH_LONG).show();
                openLoginAndClearTask(); return;
            }
            if ("disabled".equals(document.getString("accountStatus"))) {
                auth.signOut(); Toast.makeText(this, R.string.home_account_disabled, Toast.LENGTH_LONG).show();
                openLoginAndClearTask(); return;
            }
            if ("admin".equals(document.getString("role"))) { openAdminAndClearTask(); return; }

            String name = document.getString("displayName");
            binding.tvUserGreeting.setText(name == null || name.trim().isEmpty()
                    ? getString(R.string.profile_default_name) : name.trim());
            Glide.with(this).load(document.getString("avatarUrl"))
                    .placeholder(R.drawable.ic_person_placeholder).error(R.drawable.ic_person_placeholder)
                    .circleCrop().into(binding.ivUserAvatar);
            updateDrawerHeader(document.getString("displayName"), document.getString("email"),
                    document.getString("avatarUrl"), document.getString("role"), user);
            binding.navigationView.getMenu().findItem(R.id.drawerLogout)
                    .setTitle(R.string.profile_logout);
            binding.nestedScrollView.setVisibility(View.VISIBLE);
            startDataListeners(user.getUid());
        }).addOnFailureListener(error -> {
            Log.e(TAG, "Không thể tải hồ sơ user", error);
            Toast.makeText(this, R.string.profile_load_error, Toast.LENGTH_LONG).show();
            openLoginAndClearTask();
        });
    }

    private void startDataListeners(String uid) {
        removeDataListeners();
        pendingInitialLoads = 4;
        categoriesInitiallyLoaded = false;
        entertainmentCategoriesInitiallyLoaded = false;
        restaurantsInitiallyLoaded = false;
        entertainmentsInitiallyLoaded = false;
        observeCategories();
        observeRestaurants();
        if (uid == null || uid.trim().isEmpty()) {
            favoriteDocumentIds.clear();
            viewedRestaurantIds.clear();
            updateFavoriteAdapters();
            showRecommendations();
        } else {
            observeFavorites(uid);
            observeViewHistory(uid);
        }
    }

    private void setupRestaurantList() {
        restaurantAdapter = new RestaurantAdapter(restaurant -> {
            Intent intent = new Intent(this, RestaurantDetailActivity.class);
            intent.putExtra(RestaurantDetailActivity.EXTRA_RESTAURANT, restaurant);
            startActivity(intent);
        }, this::toggleFavorite);
        binding.rvRestaurants.setLayoutManager(new LinearLayoutManager(this));
        binding.rvRestaurants.setAdapter(restaurantAdapter);
    }

    private void setupRecommendationList() {
        recommendationAdapter = new RestaurantAdapter(restaurant -> {
            Intent intent = new Intent(this, RestaurantDetailActivity.class);
            intent.putExtra(RestaurantDetailActivity.EXTRA_RESTAURANT, restaurant);
            startActivity(intent);
        }, this::toggleFavorite, true);
        binding.rvRecommendations.setLayoutManager(new LinearLayoutManager(
                this, LinearLayoutManager.HORIZONTAL, false));
        binding.rvRecommendations.setAdapter(recommendationAdapter);
    }

    private void setupFeaturedList() {
        featuredAdapter = new RestaurantAdapter(restaurant -> {
            Intent intent = new Intent(this, RestaurantDetailActivity.class);
            intent.putExtra(RestaurantDetailActivity.EXTRA_RESTAURANT, restaurant);
            startActivity(intent);
        }, this::toggleFavorite, true);
        binding.rvFeatured.setLayoutManager(new LinearLayoutManager(
                this, LinearLayoutManager.HORIZONTAL, false));
        binding.rvFeatured.setAdapter(featuredAdapter);
    }

    private void setupCategoryList() {
        categoryAdapter = new CategoryAdapter(category -> {
            Intent intent = new Intent(this, ExploreActivity.class);
            intent.putExtra(ExploreActivity.EXTRA_CATEGORY_ID, category.getId());
            intent.putExtra(ExploreActivity.EXTRA_PLACE_TYPE, selectedPlaceType);
            startActivity(intent);
        });
        binding.rvCategories.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        binding.rvCategories.setAdapter(categoryAdapter);
    }

    private void observeCategories() {
        categoryRegistration = db.collection("categories").orderBy("order")
                .addSnapshotListener((snapshot, error) -> {
                    if (!categoriesInitiallyLoaded) {
                        categoriesInitiallyLoaded = true;
                        markInitialPartLoaded();
                    }
                    if (error != null) {
                        Log.e(TAG, "Không thể tải categories", error);
                        binding.rvCategories.setVisibility(View.GONE);
                        binding.tvCategoriesEmpty.setText(R.string.categories_load_error);
                        binding.tvCategoriesEmpty.setVisibility(View.VISIBLE);
                        Toast.makeText(this, R.string.home_data_error, Toast.LENGTH_SHORT).show(); return;
                    }
                    allCategories.removeIf(category -> Restaurant.TYPE_FOOD.equals(category.getCategoryType()));
                    if (snapshot != null) for (DocumentSnapshot document : snapshot.getDocuments()) {
                        Category category = document.toObject(Category.class);
                        if (category != null && category.isActive()
                                && Restaurant.TYPE_FOOD.equals(category.getCategoryType())) {
                            category.setId(document.getId()); allCategories.add(category);
                        }
                    }
                    if (Restaurant.TYPE_FOOD.equals(selectedPlaceType)) {
                        showCategoriesForSelectedType();
                    }
                });
        entertainmentCategoryRegistration = db.collection("entertainmentCategories")
                .orderBy("order").addSnapshotListener((snapshot, error) -> {
                    if (!entertainmentCategoriesInitiallyLoaded) {
                        entertainmentCategoriesInitiallyLoaded = true;
                        markInitialPartLoaded();
                    }
                    if (error != null) {
                        Log.e(TAG, "Không thể tải entertainmentCategories", error);
                        return;
                    }
                    allCategories.removeIf(category ->
                            Restaurant.TYPE_ENTERTAINMENT.equals(category.getCategoryType()));
                    if (snapshot != null) for (DocumentSnapshot document : snapshot.getDocuments()) {
                        Category category = document.toObject(Category.class);
                        if (category != null && category.isActive()) {
                            category.setId(document.getId());
                            category.setCategoryType(Restaurant.TYPE_ENTERTAINMENT);
                            allCategories.add(category);
                        }
                    }
                    if (Restaurant.TYPE_ENTERTAINMENT.equals(selectedPlaceType)) {
                        showCategoriesForSelectedType();
                    }
                });
    }

    private void showCategoriesForSelectedType() {
        List<Category> values = new ArrayList<>();
        for (Category category : allCategories) {
            if (selectedPlaceType.equals(category.getCategoryType())) values.add(category);
        }
                    categoryAdapter.submitList(values);
                    binding.rvCategories.setVisibility(values.isEmpty() ? View.GONE : View.VISIBLE);
        binding.tvCategoriesEmpty.setText(Restaurant.TYPE_ENTERTAINMENT.equals(selectedPlaceType)
                ? R.string.entertainment_categories_empty : R.string.categories_empty);
                    binding.tvCategoriesEmpty.setVisibility(values.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void observeRestaurants() {
        restaurantRegistration = db.collection("Restaurants").addSnapshotListener((snapshot, error) -> {
            if (!restaurantsInitiallyLoaded) {
                restaurantsInitiallyLoaded = true;
                markInitialPartLoaded();
            }
            if (error != null) {
                Log.e(TAG, "Không thể tải Restaurants", error);
                showRestaurantError(); return;
            }
            allRestaurants.removeIf(restaurant -> Restaurant.TYPE_FOOD.equals(restaurant.getPlaceType()));
            if (snapshot != null) for (DocumentSnapshot document : snapshot.getDocuments()) {
                if ("inactive".equals(document.getString("status"))) continue;
                try {
                    Restaurant restaurant = document.toObject(Restaurant.class);
                    if (restaurant != null && Restaurant.TYPE_FOOD.equals(restaurant.getPlaceType())) {
                        restaurant.setId(document.getId()); allRestaurants.add(restaurant);
                    }
                } catch (RuntimeException mappingError) {
                    Log.e(TAG, "Restaurant mapping lỗi: " + document.getId(), mappingError);
                }
            }
                    allRestaurants.sort(Comparator.comparingDouble(Restaurant::getRating).reversed()
                            .thenComparing(Comparator.comparingLong(Restaurant::getReviewCount).reversed()));
                    if (Restaurant.TYPE_FOOD.equals(selectedPlaceType)) {
                        showFeaturedRestaurants();
                        showRecommendations();
                    }
                });
        entertainmentRegistration = db.collection("entertainments")
                .addSnapshotListener((snapshot, error) -> {
                    if (!entertainmentsInitiallyLoaded) {
                        entertainmentsInitiallyLoaded = true;
                        markInitialPartLoaded();
                    }
                    if (error != null) {
                        Log.e(TAG, "Không thể tải entertainments", error);
                        showRestaurantError(); return;
                    }
                    allRestaurants.removeIf(restaurant ->
                            Restaurant.TYPE_ENTERTAINMENT.equals(restaurant.getPlaceType()));
                    if (snapshot != null) for (DocumentSnapshot document : snapshot.getDocuments()) {
                        if ("inactive".equals(document.getString("status"))) continue;
                        Restaurant restaurant = document.toObject(Restaurant.class);
                        if (restaurant != null) {
                            restaurant.setId(document.getId());
                            restaurant.setPlaceType(Restaurant.TYPE_ENTERTAINMENT);
                            allRestaurants.add(restaurant);
                        }
                    }
                    allRestaurants.sort(Comparator.comparingDouble(Restaurant::getRating).reversed()
                            .thenComparing(Comparator.comparingLong(Restaurant::getReviewCount).reversed()));
                    if (Restaurant.TYPE_ENTERTAINMENT.equals(selectedPlaceType)) {
                        showFeaturedRestaurants();
                        showRecommendations();
                    }
                });
    }

    private void observeFavorites(String uid) {
        favoriteRegistration = db.collection("favorites").whereEqualTo("userId", uid)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) { Log.e(TAG, "Không thể tải favorite state", error); return; }
                    foodFavoriteDocumentIds.clear();
                    if (snapshot != null) for (DocumentSnapshot document : snapshot.getDocuments()) {
                        String restaurantId = document.getString("restaurantId");
                        if (restaurantId != null) foodFavoriteDocumentIds.put(restaurantId, document.getId());
                    }
                    rebuildFavoriteDocuments();
                    updateFavoriteAdapters();
                    if (Restaurant.TYPE_FOOD.equals(selectedPlaceType)) showRecommendations();
                });
        entertainmentFavoriteRegistration = db.collection("entertainmentFavorites")
                .whereEqualTo("userId", uid).addSnapshotListener((snapshot, error) -> {
                    if (error != null) { Log.e(TAG, "Không thể tải entertainment favorite", error); return; }
                    entertainmentFavoriteDocumentIds.clear();
                    if (snapshot != null) for (DocumentSnapshot document : snapshot.getDocuments()) {
                        String id = document.getString("entertainmentId");
                        if (id != null) entertainmentFavoriteDocumentIds.put(id, document.getId());
                    }
                    rebuildFavoriteDocuments();
                    updateFavoriteAdapters();
                    if (Restaurant.TYPE_ENTERTAINMENT.equals(selectedPlaceType)) showRecommendations();
                });
    }

    private void rebuildFavoriteDocuments() {
        favoriteDocumentIds.clear();
        favoriteDocumentIds.putAll(foodFavoriteDocumentIds);
        favoriteDocumentIds.putAll(entertainmentFavoriteDocumentIds);
    }

    private void observeViewHistory(String uid) {
        historyRegistration = db.collection("viewHistory").whereEqualTo("userId", uid)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        Log.e(TAG, "Không thể tải dữ liệu gợi ý", error);
                        return;
                    }
                    viewedRestaurantIds.clear();
                    if (snapshot != null) for (DocumentSnapshot document : snapshot.getDocuments()) {
                        String restaurantId = document.getString("targetId");
                        if (restaurantId == null) restaurantId = document.getString("restaurantId");
                        if (restaurantId != null) viewedRestaurantIds.add(restaurantId);
                    }
                    showRecommendations();
                });
    }

    private void toggleFavorite(Restaurant restaurant, boolean shouldFavorite) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || restaurant.getId() == null) {
            setFavoriteStateOnAllAdapters(restaurant.getId(), !shouldFavorite);
            requestAuthentication();
            return;
        }
        if (shouldFavorite) {
            String documentId = user.getUid() + "_" + restaurant.getId();
            Map<String, Object> data = new HashMap<>();
            data.put("userId", user.getUid());
            data.put(restaurant.isEntertainment() ? "entertainmentId" : "restaurantId", restaurant.getId());
            data.put("createdAt", FieldValue.serverTimestamp()); data.put("updatedAt", FieldValue.serverTimestamp());
            db.collection(restaurant.isEntertainment() ? "entertainmentFavorites" : "favorites")
                    .document(documentId).set(data, SetOptions.merge())
                    .addOnFailureListener(error -> rollbackFavorite(restaurant.getId(), false, error));
        } else {
            String documentId = favoriteDocumentIds.get(restaurant.getId());
            if (documentId == null) { restaurantAdapter.setFavoriteState(restaurant.getId(), true); return; }
            db.collection(restaurant.isEntertainment() ? "entertainmentFavorites" : "favorites")
                    .document(documentId).delete()
                    .addOnFailureListener(error -> rollbackFavorite(restaurant.getId(), true, error));
        }
    }

    private void rollbackFavorite(String restaurantId, boolean favorite, Exception error) {
        Log.e(TAG, "Cập nhật favorite thất bại: " + restaurantId, error);
        setFavoriteStateOnAllAdapters(restaurantId, favorite);
        Toast.makeText(this, R.string.home_favorite_error, Toast.LENGTH_SHORT).show();
    }

    private void setupListeners() {
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                String query = text == null ? "" : text.toString();
                if (query.trim().isEmpty()) showFeaturedRestaurants();
                else {
                    exploreMode = true;
                    syncBottomNavigation(R.id.navExplore);
                    showAllRestaurants(); restaurantAdapter.filter(query);
                    binding.tvSectionTitleFeatured.setText(R.string.home_search_results);
                    binding.layoutFeatured.setVisibility(View.GONE);
                }
                updateRestaurantEmptyState();
            }
            @Override public void afterTextChanged(Editable editable) { }
        });
        binding.ivUserAvatar.setOnClickListener(v -> openProfile());
        binding.chipPlaceTypeFood.setOnClickListener(v ->
                switchPlaceType(Restaurant.TYPE_FOOD));
        binding.chipPlaceTypeEntertainment.setOnClickListener(v ->
                switchPlaceType(Restaurant.TYPE_ENTERTAINMENT));
        binding.btnMenuHamburger.setOnClickListener(v -> openNavigationDrawer());
        binding.btnViewAll.setOnClickListener(v -> enterExploreMode());
        binding.bottomNavView.setSelectedItemId(R.id.navHome);
        binding.bottomNavView.setOnItemSelectedListener(item -> {
            if (syncingBottomNavigation) return true;
            int id = item.getItemId();
            if (id == R.id.navHome) { exitExploreMode(); return true; }
            if (id == R.id.navExplore) { startActivity(new Intent(this, ExploreActivity.class)); return true; }
            if (id == R.id.navFavorite) {
                if (auth.getCurrentUser() == null) requestAuthentication();
                else startActivity(new Intent(this, FavoritesActivity.class));
                return true;
            }
            if (id == R.id.navProfile) { openProfile(); return true; }
            return false;
        });
    }

    private void openNavigationDrawer() {
        Log.d(TAG, "Hamburger clicked; opening navigation drawer");
        binding.navigationView.bringToFront();
        binding.drawerLayout.setDrawerLockMode(
                androidx.drawerlayout.widget.DrawerLayout.LOCK_MODE_UNLOCKED,
                GravityCompat.START);
        binding.drawerLayout.post(() ->
                binding.drawerLayout.openDrawer(binding.navigationView, true));
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    binding.drawerLayout.closeDrawer(GravityCompat.START);
                } else if (exploreMode) {
                    exitExploreMode();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void setupNavigationDrawer() {
        binding.navigationView.setCheckedItem(R.id.drawerHome);
        binding.navigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();
            item.setChecked(true);
            binding.drawerLayout.closeDrawer(GravityCompat.START);
            if (id == R.id.drawerHome) { exitExploreMode(); return true; }
            if (id == R.id.drawerExplore) { openFromDrawer(ExploreActivity.class); return true; }
            if (id == R.id.drawerFavorites) { openProtectedFromDrawer(FavoritesActivity.class); return true; }
            if (id == R.id.drawerHistory) { openProtectedFromDrawer(ViewHistoryActivity.class); return true; }
            if (id == R.id.drawerReviews) { openProtectedFromDrawer(MyReviewsActivity.class); return true; }
            if (id == R.id.drawerProfile) { openProtectedFromDrawer(ProfileActivity.class); return true; }
            if (id == R.id.drawerSettings) { openFromDrawer(SettingsActivity.class); return true; }
            if (id == R.id.drawerAbout) { openFromDrawer(AboutActivity.class); return true; }
            if (id == R.id.drawerLogout) { confirmDrawerLogout(); return true; }
            return false;
        });
    }

    private void openFromDrawer(Class<?> destination) {
        startActivity(new Intent(this, destination));
    }

    private void openProtectedFromDrawer(Class<?> destination) {
        if (auth.getCurrentUser() == null) requestAuthentication();
        else openFromDrawer(destination);
    }

    private void updateDrawerHeader(String name, String email, String avatarUrl, String role, FirebaseUser user) {
        View header = binding.navigationView.getHeaderView(0);
        android.widget.ImageView avatar = header.findViewById(R.id.ivDrawerAvatar);
        android.widget.TextView nameView = header.findViewById(R.id.tvDrawerName);
        android.widget.TextView emailView = header.findViewById(R.id.tvDrawerEmail);
        com.google.android.material.chip.Chip roleChip = header.findViewById(R.id.chipDrawerRole);
        String fallbackName = user.getDisplayName();
        nameView.setText(name == null || name.trim().isEmpty()
                ? (fallbackName == null || fallbackName.trim().isEmpty() ? getString(R.string.profile_default_name) : fallbackName)
                : name);
        emailView.setText(email == null || email.trim().isEmpty() ? user.getEmail() : email);
        roleChip.setText("admin".equals(role) ? R.string.drawer_admin : R.string.profile_member);
        Glide.with(this).load(avatarUrl).placeholder(R.drawable.ic_person_placeholder)
                .error(R.drawable.ic_person_placeholder).circleCrop().into(avatar);
    }

    private void confirmDrawerLogout() {
        if (auth.getCurrentUser() == null) {
            requestAuthentication();
            return;
        }
        UiDialogs.showDestructive(this, R.string.profile_logout, R.string.drawer_logout_confirm,
                R.string.profile_logout, () -> { auth.signOut(); openLoginAndClearTask(); });
    }

    private void enterExploreMode() {
        exploreMode = true;
        categoryAdapter.clearSelection();
        if (binding.etSearch.getText() != null && !binding.etSearch.getText().toString().isEmpty()) {
            binding.etSearch.setText("");
        }
        showAllRestaurants();
        syncBottomNavigation(R.id.navExplore);
        scrollToRestaurants();
        binding.etSearch.requestFocus();
    }

    private void exitExploreMode() {
        exploreMode = false;
        categoryAdapter.clearSelection();
        binding.etSearch.setText("");
        binding.etSearch.clearFocus();
        showFeaturedRestaurants();
        syncBottomNavigation(R.id.navHome);
        binding.nestedScrollView.smoothScrollTo(0, 0);
    }

    private void syncBottomNavigation(int itemId) {
        if (binding.bottomNavView.getSelectedItemId() == itemId) return;
        syncingBottomNavigation = true;
        binding.bottomNavView.setSelectedItemId(itemId);
        syncingBottomNavigation = false;
    }

    private void showFeaturedRestaurants() {
        if (restaurantAdapter == null || featuredAdapter == null) return;
        List<Restaurant> values = new ArrayList<>();
        for (Restaurant restaurant : restaurantsForSelectedType()) {
            if (restaurant.getIsFeatured()) values.add(restaurant);
        }
        values.sort(Comparator.comparingLong(Restaurant::getFeaturedOrder)
                .thenComparing(Comparator.comparingDouble(Restaurant::getRating).reversed()));
        int end = Math.min(FEATURED_LIMIT, values.size());
        featuredAdapter.submitList(new ArrayList<>(values.subList(0, end)));
        binding.layoutFeatured.setVisibility(end == 0 ? View.GONE : View.VISIBLE);
        binding.tvFeaturedTitle.setText(Restaurant.TYPE_ENTERTAINMENT.equals(selectedPlaceType)
                ? R.string.home_entertainment_featured : R.string.home_featured);
        showDiscoveryRestaurants();
        updateRestaurantEmptyState();
    }

    private void showDiscoveryRestaurants() {
        List<Restaurant> values = restaurantsForSelectedType();
        int end = exploreMode ? values.size() : Math.min(10, values.size());
        restaurantAdapter.submitList(new ArrayList<>(values.subList(0, end)));
        binding.tvSectionTitleFeatured.setText(Restaurant.TYPE_ENTERTAINMENT.equals(selectedPlaceType)
                ? R.string.home_entertainment_discover : R.string.home_food_discover);
    }
    private void showAllRestaurants() {
        restaurantAdapter.submitList(restaurantsForSelectedType());
        binding.tvSectionTitleFeatured.setText(Restaurant.TYPE_ENTERTAINMENT.equals(selectedPlaceType)
                ? R.string.home_all_entertainment : R.string.home_all_restaurants);
        updateRestaurantEmptyState();
    }
    private List<Restaurant> restaurantsForSelectedType() {
        List<Restaurant> values = new ArrayList<>();
        for (Restaurant restaurant : allRestaurants) {
            if (selectedPlaceType.equals(restaurant.getPlaceType())) values.add(restaurant);
        }
        return values;
    }
    private void switchPlaceType(String placeType) {
        if (!Restaurant.TYPE_ENTERTAINMENT.equals(placeType)) placeType = Restaurant.TYPE_FOOD;
        selectedPlaceType = placeType;
        categoryAdapter.clearSelection();
        if (binding.etSearch.getText() != null) binding.etSearch.setText("");
        binding.etSearch.setHint(Restaurant.TYPE_ENTERTAINMENT.equals(selectedPlaceType)
                ? R.string.home_search_entertainment_hint : R.string.home_search_hint);
        showCategoriesForSelectedType();
        showFeaturedRestaurants();
        showRecommendations();
    }

    private void showRecommendations() {
        if (recommendationAdapter == null) return;
        String inputSignature = recommendationInputSignature();
        if (inputSignature.equals(lastRecommendationInputSignature)) return;
        lastRecommendationInputSignature = inputSignature;
        List<Restaurant> candidates = restaurantsForSelectedType();
        Map<String, Integer> categoryAffinity = new HashMap<>();
        for (Restaurant restaurant : allRestaurants) {
            if (!selectedPlaceType.equals(restaurant.getPlaceType())) continue;
            if (!viewedRestaurantIds.contains(restaurant.getId())
                    && !favoriteDocumentIds.containsKey(restaurant.getId())) continue;
            String categoryId = restaurant.getCategoryId();
            if (categoryId == null || categoryId.trim().isEmpty()) continue;
            int weight = favoriteDocumentIds.containsKey(restaurant.getId()) ? 3 : 1;
            categoryAffinity.put(categoryId,
                    categoryAffinity.getOrDefault(categoryId, 0) + weight);
        }
        candidates.sort((first, second) -> Double.compare(
                recommendationScore(second, categoryAffinity),
                recommendationScore(first, categoryAffinity)));
        int end = Math.min(4, candidates.size());
        List<Restaurant> recommendations = new ArrayList<>(candidates.subList(0, end));
        String signature = recommendationSignature(recommendations);
        if (signature.equals(lastRecommendationSignature)) return;
        lastRecommendationSignature = signature;
        Log.d(TAG, "Recommendations type=" + selectedPlaceType
                + " candidates=" + candidates.size()
                + " shown=" + recommendations.size());
        recommendationAdapter.submitList(recommendations);
        binding.layoutRecommendations.setVisibility(
                recommendations.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private String recommendationInputSignature() {
        StringBuilder signature = new StringBuilder(selectedPlaceType);
        for (Restaurant restaurant : allRestaurants) {
            if (!selectedPlaceType.equals(restaurant.getPlaceType())) continue;
            signature.append('|').append(restaurant.getId())
                    .append(':').append(restaurant.getName())
                    .append(':').append(restaurant.getAddress())
                    .append(':').append(restaurant.getCategory())
                    .append(':').append(restaurant.getCategoryId())
                    .append(':').append(restaurant.getPriceRange())
                    .append(':').append(restaurant.getImageUrl())
                    .append(':').append(restaurant.getRating())
                    .append(':').append(restaurant.getReviewCount())
                    .append(':').append(favoriteDocumentIds.containsKey(restaurant.getId()))
                    .append(':').append(viewedRestaurantIds.contains(restaurant.getId()));
        }
        return signature.toString();
    }

    private String recommendationSignature(List<Restaurant> recommendations) {
        StringBuilder signature = new StringBuilder(selectedPlaceType);
        for (Restaurant restaurant : recommendations) {
            signature.append('|').append(restaurant.getId())
                    .append(':').append(restaurant.getName())
                    .append(':').append(restaurant.getAddress())
                    .append(':').append(restaurant.getCategory())
                    .append(':').append(restaurant.getPriceRange())
                    .append(':').append(restaurant.getImageUrl())
                    .append(':').append(restaurant.getRating())
                    .append(':').append(restaurant.getReviewCount());
        }
        return signature.toString();
    }

    private double recommendationScore(Restaurant restaurant,
                                       Map<String, Integer> categoryAffinity) {
        double score = restaurant.getRating() * 20d
                + Math.log1p(Math.max(0, restaurant.getReviewCount())) * 6d;
        String categoryId = restaurant.getCategoryId();
        if (categoryId != null) score += categoryAffinity.getOrDefault(categoryId, 0) * 12d;
        if (favoriteDocumentIds.containsKey(restaurant.getId())) score += 4d;
        return score;
    }

    private void updateFavoriteAdapters() {
        HashSet<String> ids = new HashSet<>(favoriteDocumentIds.keySet());
        if (restaurantAdapter != null) restaurantAdapter.setFavoriteRestaurantIds(ids);
        if (featuredAdapter != null) featuredAdapter.setFavoriteRestaurantIds(ids);
        if (recommendationAdapter != null) recommendationAdapter.setFavoriteRestaurantIds(ids);
    }

    private void setFavoriteStateOnAllAdapters(String restaurantId, boolean value) {
        if (restaurantAdapter != null) restaurantAdapter.setFavoriteState(restaurantId, value);
        if (featuredAdapter != null) featuredAdapter.setFavoriteState(restaurantId, value);
        if (recommendationAdapter != null) recommendationAdapter.setFavoriteState(restaurantId, value);
    }

    private void showGuestExperience() {
        binding.progressHome.setVisibility(View.VISIBLE);
        binding.tvUserGreeting.setText(R.string.guest_name);
        binding.ivUserAvatar.setImageResource(R.drawable.ic_person_placeholder);
        View header = binding.navigationView.getHeaderView(0);
        ((android.widget.TextView) header.findViewById(R.id.tvDrawerName)).setText(R.string.guest_name);
        ((android.widget.TextView) header.findViewById(R.id.tvDrawerEmail)).setText(R.string.guest_browse_subtitle);
        ((com.google.android.material.chip.Chip) header.findViewById(R.id.chipDrawerRole))
                .setText(R.string.guest_role);
        binding.navigationView.getMenu().findItem(R.id.drawerLogout).setTitle(R.string.login_action);
        binding.nestedScrollView.setVisibility(View.VISIBLE);
    }

    private void requestAuthentication() {
        Toast.makeText(this, R.string.authentication_required, Toast.LENGTH_SHORT).show();
        startActivity(new Intent(this, LoginActivity.class));
    }
    private void scrollToRestaurants() { binding.nestedScrollView.post(() -> binding.nestedScrollView.smoothScrollTo(0, binding.layoutRestaurantsHeader.getTop())); }
    private void updateRestaurantEmptyState() {
        boolean empty = restaurantAdapter.getItemCount() == 0;
        binding.tvRestaurantsEmpty.setText(Restaurant.TYPE_ENTERTAINMENT.equals(selectedPlaceType)
                ? R.string.home_empty_entertainment : R.string.home_empty_restaurants);
        binding.tvRestaurantsEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.rvRestaurants.setVisibility(empty ? View.GONE : View.VISIBLE);
    }
    private void showRestaurantError() {
        binding.tvRestaurantsEmpty.setText(R.string.home_data_error);
        binding.tvRestaurantsEmpty.setVisibility(View.VISIBLE); binding.rvRestaurants.setVisibility(View.GONE);
        Toast.makeText(this, R.string.home_data_error, Toast.LENGTH_LONG).show();
    }
    private void markInitialPartLoaded() {
        if (pendingInitialLoads > 0) pendingInitialLoads--;
        if (pendingInitialLoads == 0) binding.progressHome.setVisibility(View.GONE);
    }
    private void removeDataListeners() {
        if (restaurantRegistration != null) { restaurantRegistration.remove(); restaurantRegistration = null; }
        if (entertainmentRegistration != null) { entertainmentRegistration.remove(); entertainmentRegistration = null; }
        if (categoryRegistration != null) { categoryRegistration.remove(); categoryRegistration = null; }
        if (entertainmentCategoryRegistration != null) { entertainmentCategoryRegistration.remove(); entertainmentCategoryRegistration = null; }
        if (favoriteRegistration != null) { favoriteRegistration.remove(); favoriteRegistration = null; }
        if (entertainmentFavoriteRegistration != null) { entertainmentFavoriteRegistration.remove(); entertainmentFavoriteRegistration = null; }
        if (historyRegistration != null) { historyRegistration.remove(); historyRegistration = null; }
    }
    private void openProfile() {
        if (auth.getCurrentUser() == null) requestAuthentication();
        else startActivity(new Intent(this, ProfileActivity.class));
    }
    private void openAdminAndClearTask() { Intent i = new Intent(this, AdminActivity.class); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK); startActivity(i); finish(); }
    private void openVerifyEmailAndClearTask() { Intent i = new Intent(this, VerifyEmailActivity.class); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK); startActivity(i); finish(); }
    private void openLoginAndClearTask() { Intent i = new Intent(this, LoginActivity.class); i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK); startActivity(i); finish(); }
}
