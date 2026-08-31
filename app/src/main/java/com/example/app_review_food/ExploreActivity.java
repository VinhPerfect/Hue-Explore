package com.example.app_review_food;

import android.content.Intent;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.app_review_food.auth.LoginActivity;
import com.example.app_review_food.databinding.ActivityExploreBinding;
import com.example.app_review_food.model.Category;
import com.example.app_review_food.model.Restaurant;
import com.google.android.material.chip.Chip;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ExploreActivity extends LocationAwareActivity implements ExploreRestaurantAdapter.Listener {
    public static final String EXTRA_CATEGORY_ID = "extra_category_id";
    public static final String EXTRA_PLACE_TYPE = "extra_place_type";
    private static final String TYPE_ALL = "all";
    private static final String TAG = "ExploreActivity";
    private static final Pattern NUMBER = Pattern.compile("([0-9][0-9.]*)");

    /** Sort mode index cho danh sách dialog sắp xếp. */
    private static final int SORT_RATING   = 0;
    private static final int SORT_REVIEWS  = 1;
    private static final int SORT_PRICE_LO = 2;
    private static final int SORT_PRICE_HI = 3;

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final List<Restaurant> allRestaurants = new ArrayList<>();
    private final List<Category> categories = new ArrayList<>();
    private final ExploreFilterState allFilterState = new ExploreFilterState();
    private final ExploreFilterState foodFilterState = new ExploreFilterState();
    private final ExploreFilterState entertainmentFilterState = new ExploreFilterState();
    private final Map<String, String> favoriteDocuments = new HashMap<>();
    private final Map<String, String> foodFavoriteDocuments = new HashMap<>();
    private final Map<String, String> entertainmentFavoriteDocuments = new HashMap<>();
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private ActivityExploreBinding binding;
    private ExploreRestaurantAdapter adapter;
    private ListenerRegistration restaurantListener, entertainmentListener,
            categoryListener, entertainmentCategoryListener, favoriteListener,
            entertainmentFavoriteListener;
    private String query = "", categoryFilterId = "";
    private String placeTypeFilter = TYPE_ALL;
    private boolean sortNearest, rating4, lowPrice, featuredOnly, syncingNavigation;
    private boolean sortExplicit;
    private boolean foodCategoriesLoaded, entertainmentCategoriesLoaded;
    private int sortMode;
    private Runnable pendingSearch;

    private static final class ExploreFilterState {
        String categoryId = "";
        boolean sortNearest;
        boolean rating4;
        boolean lowPrice;
        boolean featuredOnly;
        boolean sortExplicit;
        int sortMode = SORT_RATING;
    }

    /** Vị trí người dùng hiện tại – null nếu chưa có hoặc không lấy được. */
    private Location currentUserLocation;

    // -------------------------------------------------------------------------
    // Lifecycle
    // -------------------------------------------------------------------------

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityExploreBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        protectScrollableContentFromBottomNavigation(
                binding.rvExploreRestaurants, binding.bottomNavView);
        adapter = new ExploreRestaurantAdapter(this);
        binding.rvExploreRestaurants.setLayoutManager(new LinearLayoutManager(this));
        binding.rvExploreRestaurants.setAdapter(adapter);
        restoreState(state);
        if (state == null) {
            String requestedType = value(getIntent().getStringExtra(EXTRA_PLACE_TYPE));
            if (Restaurant.TYPE_FOOD.equals(requestedType)
                    || Restaurant.TYPE_ENTERTAINMENT.equals(requestedType)) {
                placeTypeFilter = requestedType;
            }
            categoryFilterId = value(getIntent().getStringExtra(EXTRA_CATEGORY_ID)).trim();
            captureActiveFilterState();
        }
        setupPlaceTypeFilters();
        setupSearch();
        setupQuickFilters();
        rebuildCategoryChips();
        setupActions();
    }

    @Override
    protected void onStart() {
        super.onStart(); // gọi LocationAwareActivity.onStart() → refreshCurrentLocation()
        loadData();
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncNavigation(R.id.navExplore);
    }

    @Override
    protected void onStop() {
        removeListeners();
        super.onStop();
    }

    // -------------------------------------------------------------------------
    // Location callback từ LocationAwareActivity
    // -------------------------------------------------------------------------

    /**
     * Được gọi khi LocationHelper trả về vị trí người dùng (fresh hoặc cache).
     * Lưu lại và re-apply filter để tính khoảng cách + sort "Gần nhất" nếu đang bật.
     */
    @Override
    protected void onCurrentLocationAvailable(@NonNull Location location) {
        Log.d(TAG, String.format(Locale.US,
                "onCurrentLocationAvailable: lat=%.6f, lng=%.6f, accuracy=%.1fm",
                location.getLatitude(), location.getLongitude(),
                location.hasAccuracy() ? location.getAccuracy() : Float.NaN));
        currentUserLocation = location;
        // Nếu đang sort "Gần nhất", cập nhật lại danh sách với vị trí mới
        if (sortNearest) {
            applyFilters();
        }
    }

    // -------------------------------------------------------------------------
    // Data loading
    // -------------------------------------------------------------------------

    private void loadData() {
        FirebaseUser user = auth.getCurrentUser();
        binding.progressExplore.setVisibility(View.VISIBLE);
        restaurantListener = db.collection("Restaurants").addSnapshotListener((snapshot, error) -> {
            if (error != null) { Log.e(TAG, "Restaurants load failed", error); showError(); return; }
            allRestaurants.removeIf(value -> Restaurant.TYPE_FOOD.equals(value.getPlaceType()));
            if (snapshot != null) for (DocumentSnapshot doc : snapshot.getDocuments()) {
                try {
                    Restaurant value = doc.toObject(Restaurant.class);
                    if (value != null && Restaurant.TYPE_FOOD.equals(value.getPlaceType())
                            && !"inactive".equals(doc.getString("status"))) {
                        value.setId(doc.getId());
                        allRestaurants.add(value);
                    }
                } catch (RuntimeException exception) { Log.e(TAG, "Mapping " + doc.getId(), exception); }
            }
            applyFilters();
        });
        entertainmentListener = db.collection("entertainments").addSnapshotListener((snapshot, error) -> {
            binding.progressExplore.setVisibility(View.GONE);
            if (error != null) { Log.e(TAG, "Entertainments load failed", error); showError(); return; }
            allRestaurants.removeIf(value -> Restaurant.TYPE_ENTERTAINMENT.equals(value.getPlaceType()));
            if (snapshot != null) for (DocumentSnapshot doc : snapshot.getDocuments()) {
                Restaurant value = doc.toObject(Restaurant.class);
                if (value != null && "active".equalsIgnoreCase(value(doc.getString("status")))) {
                    value.setId(doc.getId());
                    value.setPlaceType(Restaurant.TYPE_ENTERTAINMENT);
                    allRestaurants.add(value);
                }
            }
            applyFilters();
        });
        categoryListener = db.collection("categories").orderBy("order").addSnapshotListener((snapshot, error) -> {
            if (error != null) { Log.e(TAG, "Categories load failed", error); return; }
            foodCategoriesLoaded = true;
            categories.removeIf(value -> Restaurant.TYPE_FOOD.equals(value.getCategoryType()));
            if (snapshot != null) for (DocumentSnapshot doc : snapshot.getDocuments()) {
                Category value = doc.toObject(Category.class);
                if (value != null && value.isActive()
                        && Restaurant.TYPE_FOOD.equals(value.getCategoryType())) {
                    value.setId(doc.getId()); categories.add(value);
                }
            }
            rebuildCategoryChips();
        });
        entertainmentCategoryListener = db.collection("entertainmentCategories")
                .orderBy("order").addSnapshotListener((snapshot, error) -> {
            if (error != null) { Log.e(TAG, "Entertainment categories load failed", error); return; }
            entertainmentCategoriesLoaded = true;
            categories.removeIf(value -> Restaurant.TYPE_ENTERTAINMENT.equals(value.getCategoryType()));
            if (snapshot != null) for (DocumentSnapshot doc : snapshot.getDocuments()) {
                Category value = doc.toObject(Category.class);
                if (value != null && value.isActive()) {
                    value.setId(doc.getId());
                    value.setCategoryType(Restaurant.TYPE_ENTERTAINMENT);
                    categories.add(value);
                }
            }
            rebuildCategoryChips();
        });
        if (user == null) {
            favoriteDocuments.clear();
            foodFavoriteDocuments.clear();
            entertainmentFavoriteDocuments.clear();
            adapter.setFavoriteIds(new HashSet<>());
        } else {
            favoriteListener = db.collection("favorites").whereEqualTo("userId", user.getUid())
                    .addSnapshotListener((snapshot, error) -> {
                        if (error != null) { Log.e(TAG, "Favorites load failed", error); return; }
                        foodFavoriteDocuments.clear();
                        if (snapshot != null) for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            String id = doc.getString("restaurantId");
                            if (id != null) foodFavoriteDocuments.put(id, doc.getId());
                        }
                        rebuildFavoriteDocuments();
                        adapter.setFavoriteIds(new HashSet<>(favoriteDocuments.keySet()));
                    });
            entertainmentFavoriteListener = db.collection("entertainmentFavorites")
                    .whereEqualTo("userId", user.getUid()).addSnapshotListener((snapshot, error) -> {
                if (error != null) { Log.e(TAG, "Entertainment favorites load failed", error); return; }
                entertainmentFavoriteDocuments.clear();
                if (snapshot != null) for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    String id = doc.getString("entertainmentId");
                    if (id != null) entertainmentFavoriteDocuments.put(id, doc.getId());
                }
                rebuildFavoriteDocuments();
                adapter.setFavoriteIds(new HashSet<>(favoriteDocuments.keySet()));
            });
        }
    }

    private void rebuildFavoriteDocuments() {
        favoriteDocuments.clear();
        favoriteDocuments.putAll(foodFavoriteDocuments);
        favoriteDocuments.putAll(entertainmentFavoriteDocuments);
    }

    // -------------------------------------------------------------------------
    // UI setup
    // -------------------------------------------------------------------------

    private void setupSearch() {
        binding.etExploreSearch.setText(query);
        binding.etExploreSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
                pendingSearch = () -> { query = s == null ? "" : s.toString().trim(); applyFilters(); };
                searchHandler.postDelayed(pendingSearch, 350);
            }
            @Override public void afterTextChanged(Editable s) { }
        });
    }

    private void setupQuickFilters() {
        // Chip "Gần nhất": functional khi có location
        addQuickChip(getString(R.string.explore_nearest), sortNearest, chip -> {
            if (!chip.isChecked()) {
                // User bỏ chọn "Gần nhất"
                sortNearest = false;
                applyFilters();
                return;
            }
            // User chọn "Gần nhất"
            if (currentUserLocation != null) {
                sortNearest = true;
                applyFilters();
            } else {
                // Chưa có location: bỏ tick và thông báo
                chip.setChecked(false);
                sortNearest = false;
                Toast.makeText(this, R.string.explore_location_unavailable, Toast.LENGTH_SHORT).show();
            }
        });
        addQuickChip(getString(R.string.explore_rating_4), rating4, chip -> { rating4 = chip.isChecked(); applyFilters(); });
        addQuickChip(getString(R.string.explore_low_price), lowPrice, chip -> { lowPrice = chip.isChecked(); applyFilters(); });
    }

    private void setupPlaceTypeFilters() {
        binding.chipExploreAll.setChecked(TYPE_ALL.equals(placeTypeFilter));
        binding.chipExploreFood.setChecked(Restaurant.TYPE_FOOD.equals(placeTypeFilter));
        binding.chipExploreEntertainment.setChecked(
                Restaurant.TYPE_ENTERTAINMENT.equals(placeTypeFilter));
        binding.chipExploreAll.setOnClickListener(v -> selectPlaceType(TYPE_ALL));
        binding.chipExploreFood.setOnClickListener(v ->
                selectPlaceType(Restaurant.TYPE_FOOD));
        binding.chipExploreEntertainment.setOnClickListener(v ->
                selectPlaceType(Restaurant.TYPE_ENTERTAINMENT));
        updateExploreTitle();
    }

    private void selectPlaceType(String value) {
        if (value.equals(placeTypeFilter)) return;
        captureActiveFilterState();
        placeTypeFilter = value;
        activateFilterState();
        setupChipsAgain();
        updateExploreTitle();
        applyFilters();
    }

    private void updateExploreTitle() {
        binding.tvExploreTitle.setText(Restaurant.TYPE_ENTERTAINMENT.equals(placeTypeFilter)
                ? R.string.explore_entertainment_title : R.string.explore_title);
    }

    private void rebuildCategoryChips() {
        binding.chipGroupCategoryFilters.removeAllViews();
        Category selectedCategory = findCategoryById(categoryFilterId);
        boolean activeCategoriesLoaded = Restaurant.TYPE_FOOD.equals(placeTypeFilter)
                ? foodCategoriesLoaded : Restaurant.TYPE_ENTERTAINMENT.equals(placeTypeFilter)
                && entertainmentCategoriesLoaded;
        if (!categoryFilterId.isEmpty() && selectedCategory == null && activeCategoriesLoaded) {
            categoryFilterId = "";
        }
        addCategoryChip(getString(R.string.place_type_all),
                categoryFilterId.isEmpty() && !featuredOnly, chip -> {
                    categoryFilterId = "";
                    featuredOnly = false;
                    applyFilters();
                });
        addCategoryChip(getString(R.string.explore_featured), featuredOnly, chip -> {
            categoryFilterId = "";
            featuredOnly = true;
            applyFilters();
        });
        for (Category category : categories) {
            if (TYPE_ALL.equals(placeTypeFilter)
                    || !placeTypeFilter.equals(category.getCategoryType())) continue;
            addCategoryChip(category.getName(), category.getId().equals(categoryFilterId), chip -> {
                categoryFilterId = category.getId();
                featuredOnly = false;
                applyFilters();
            });
        }
        scrollSelectedCategoryIntoView();
    }

    private void scrollSelectedCategoryIntoView() {
        binding.scrollExploreCategoryFilters.post(() -> {
            for (int index = 0; index < binding.chipGroupCategoryFilters.getChildCount(); index++) {
                View child = binding.chipGroupCategoryFilters.getChildAt(index);
                if (child instanceof Chip && ((Chip) child).isChecked()) {
                    int startPadding = Math.round(
                            20f * getResources().getDisplayMetrics().density);
                    binding.scrollExploreCategoryFilters.smoothScrollTo(
                            Math.max(0, child.getLeft() - startPadding), 0);
                    return;
                }
            }
        });
    }

    private interface ChipAction { void run(Chip chip); }
    private void addQuickChip(String text, boolean checked, ChipAction action) {
        binding.chipGroupQuickFilters.addView(createFilterChip(text, checked, action));
    }

    private void addCategoryChip(String text, boolean checked, ChipAction action) {
        binding.chipGroupCategoryFilters.addView(createFilterChip(text, checked, action));
    }

    private Chip createFilterChip(String text, boolean checked, ChipAction action) {
        Chip chip = new Chip(this);
        chip.setText(text);
        chip.setSingleLine(true);
        chip.setMaxLines(1);
        chip.setCheckable(true);
        chip.setChipBackgroundColorResource(R.color.chip_background_selector);
        chip.setTextColor(getColorStateList(R.color.chip_text_selector));
        chip.setChipStrokeColorResource(R.color.outline_variant);
        chip.setChipStrokeWidth(getResources().getDisplayMetrics().density);
        chip.setChipCornerRadius(20 * getResources().getDisplayMetrics().density);
        chip.setEnsureMinTouchTargetSize(false);
        chip.setChecked(checked);
        chip.setOnClickListener(v -> action.run(chip));
        return chip;
    }

    private void setupActions() {
        binding.btnExploreMenu.setOnClickListener(v -> NavigationDrawerOverlay.show(this, R.id.drawerExplore));
        binding.btnExploreSort.setOnClickListener(v -> showSortDialog());
        binding.btnExploreFilter.setOnClickListener(v -> showFilterDialog());
        binding.btnExploreClearFilters.setOnClickListener(v -> clearSearchAndActiveFilters());
        binding.bottomNavView.setSelectedItemId(R.id.navExplore);
        binding.bottomNavView.setOnItemSelectedListener(item -> {
            if (syncingNavigation) return true;
            int id = item.getItemId();
            if (id == R.id.navExplore) return true;
            if (id == R.id.navHome) { finish(); return true; }
            if (id == R.id.navFavorite) {
                openProtected(FavoritesActivity.class);
                return true;
            }
            if (id == R.id.navProfile) {
                openProtected(ProfileActivity.class);
                return true;
            }
            return false;
        });
    }

    // -------------------------------------------------------------------------
    // Sort & Filter dialogs
    // -------------------------------------------------------------------------

    private void showSortDialog() {
        String[] labels = {
                getString(R.string.explore_sort_rating),
                getString(R.string.explore_sort_reviews),
                getString(R.string.explore_sort_price_low),
                getString(R.string.explore_sort_price_high)
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.explore_sort)
                .setSingleChoiceItems(labels, sortMode, (dialog, which) -> {
                    sortMode = which;
                    sortExplicit = true;
                    sortNearest = false;  // Khi chọn sort khác, tắt "Gần nhất"
                    lowPrice = false;
                    setupChipsAgain();
                    applyFilters();
                    dialog.dismiss();
                }).show();
    }

    private void showFilterDialog() {
        String[] labels = {getString(R.string.explore_rating_4), getString(R.string.explore_low_price)};
        boolean[] selected = {rating4, lowPrice};
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.explore_filter)
                .setMultiChoiceItems(labels, selected, (dialog, which, checked) -> selected[which] = checked)
                .setNeutralButton(R.string.explore_reset, (dialog, which) -> {
                    rating4 = false; lowPrice = false; categoryFilterId = "";
                    featuredOnly = false;
                    setupChipsAgain(); applyFilters();
                })
                .setPositiveButton(R.string.explore_apply, (dialog, which) -> {
                    rating4 = selected[0]; lowPrice = selected[1];
                    setupChipsAgain(); applyFilters();
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void setupChipsAgain() {
        binding.chipGroupQuickFilters.removeAllViews();
        setupQuickFilters();
        rebuildCategoryChips();
    }

    // -------------------------------------------------------------------------
    // Filter & Sort logic
    // -------------------------------------------------------------------------

    private void applyFilters() {
        List<Restaurant> filtered = new ArrayList<>();
        String normalizedQuery = normalize(query);
        for (Restaurant restaurant : allRestaurants) {
            if (!TYPE_ALL.equals(placeTypeFilter)
                    && !placeTypeFilter.equals(restaurant.getPlaceType())) continue;
            String searchable = normalize(
                    value(restaurant.getName()) + " "
                    + value(restaurant.getAddress()) + " "
                    + value(restaurant.getCategory()) + " "
                    + value(restaurant.getSearchKeywords()));
            if (!normalizedQuery.isEmpty() && !searchable.contains(normalizedQuery)) continue;
            if (!matchesSelectedCategory(restaurant)) continue;
            if (featuredOnly && !restaurant.getIsFeatured()) continue;
            if (rating4 && restaurant.getRating() < 4d) continue;
            filtered.add(restaurant);
        }
        applySorting(filtered);
        adapter.submitList(filtered);
        updateResultCount(filtered.size());
        binding.layoutExploreEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
        binding.rvExploreRestaurants.setVisibility(filtered.isEmpty() ? View.GONE : View.VISIBLE);
        binding.tvExploreEmptyTitle.setText(R.string.explore_empty_title);
        binding.tvExploreEmptySubtitle.setText(R.string.explore_empty_subtitle);
        binding.btnExploreClearFilters.setVisibility(filtered.isEmpty()
                && hasSearchOrActiveFilters() ? View.VISIBLE : View.GONE);
    }

    private void applySorting(List<Restaurant> values) {
        if (sortNearest && currentUserLocation != null) {
            // Sort theo khoảng cách từ vị trí người dùng (ascending)
            final Location userLoc = currentUserLocation;
            values.sort(Comparator.comparingDouble(r -> distanceTo(r, userLoc)));
            return;
        }
        if (featuredOnly && !sortExplicit && !lowPrice) {
            values.sort(Comparator.comparingLong(Restaurant::getFeaturedOrder)
                    .thenComparing(Comparator.comparingDouble(
                            Restaurant::getRating).reversed()));
            return;
        }
        // Fallback: nếu sortNearest nhưng chưa có location, sort theo rating
        Comparator<Restaurant> comparator;
        if (lowPrice || sortMode == SORT_PRICE_LO) comparator = Comparator.comparingDouble(this::minimumPrice);
        else if (sortMode == SORT_PRICE_HI) comparator = Comparator.comparingDouble(this::minimumPrice).reversed();
        else if (sortMode == SORT_REVIEWS) comparator = Comparator.comparingLong(Restaurant::getReviewCount).reversed();
        else comparator = Comparator.comparingDouble(Restaurant::getRating).reversed();
        values.sort(comparator);
    }

    /**
     * Tính khoảng cách (mét) từ người dùng tới nhà hàng.
     * Trả Double.MAX_VALUE nếu nhà hàng không có tọa độ hợp lệ.
     */
    private double distanceTo(@NonNull Restaurant restaurant, @NonNull Location userLocation) {
        if (!restaurant.hasValidLocation()) return Double.MAX_VALUE;
        float[] results = new float[1];
        Location.distanceBetween(userLocation.getLatitude(), userLocation.getLongitude(),
                restaurant.getLocationLatitude(), restaurant.getLocationLongitude(), results);
        return results[0];
    }

    private double minimumPrice(Restaurant restaurant) {
        if (restaurant.getMinPrice() != null) return restaurant.getMinPrice();
        Matcher matcher = NUMBER.matcher(value(restaurant.getPriceRange()).replace(".", ""));
        return matcher.find() ? Double.parseDouble(matcher.group(1)) : Double.MAX_VALUE;
    }

    private boolean matchesSelectedCategory(Restaurant restaurant) {
        if (categoryFilterId.isEmpty()) return true;
        String restaurantCategoryId = value(restaurant.getCategoryId()).trim();
        if (categoryFilterId.equals(restaurantCategoryId)) return true;
        // An explicit but different ID is authoritative. Name/slug fallback is legacy-only.
        if (!restaurantCategoryId.isEmpty()) return false;
        Category selected = findCategoryById(categoryFilterId);
        if (selected == null) return false;
        String legacyCategory = normalize(restaurant.getCategory());
        return legacyCategory.equals(normalize(selected.getName()))
                || (!value(selected.getSlug()).trim().isEmpty()
                && legacyCategory.equals(normalize(selected.getSlug())));
    }

    private Category findCategoryById(String id) {
        if (value(id).trim().isEmpty()) return null;
        for (Category category : categories) {
            if (id.equals(category.getId())
                    && (TYPE_ALL.equals(placeTypeFilter)
                    || placeTypeFilter.equals(category.getCategoryType()))) {
                return category;
            }
        }
        return null;
    }

    private boolean hasSearchOrActiveFilters() {
        return !query.trim().isEmpty() || !categoryFilterId.isEmpty() || featuredOnly
                || rating4 || lowPrice || sortNearest;
    }

    private void clearSearchAndActiveFilters() {
        if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
        query = "";
        categoryFilterId = "";
        rating4 = false;
        lowPrice = false;
        featuredOnly = false;
        sortNearest = false;
        sortExplicit = false;
        sortMode = SORT_RATING;
        binding.etExploreSearch.setText("");
        setupChipsAgain();
        applyFilters();
    }

    private ExploreFilterState activeFilterState() {
        if (Restaurant.TYPE_FOOD.equals(placeTypeFilter)) return foodFilterState;
        if (Restaurant.TYPE_ENTERTAINMENT.equals(placeTypeFilter)) {
            return entertainmentFilterState;
        }
        return allFilterState;
    }

    private void captureActiveFilterState() {
        ExploreFilterState state = activeFilterState();
        state.categoryId = categoryFilterId;
        state.rating4 = rating4;
        state.lowPrice = lowPrice;
        state.featuredOnly = featuredOnly;
        state.sortNearest = sortNearest;
        state.sortExplicit = sortExplicit;
        state.sortMode = sortMode;
    }

    private void activateFilterState() {
        ExploreFilterState state = activeFilterState();
        categoryFilterId = state.categoryId;
        rating4 = state.rating4;
        lowPrice = state.lowPrice;
        featuredOnly = state.featuredOnly;
        sortNearest = state.sortNearest;
        sortExplicit = state.sortExplicit;
        sortMode = state.sortMode;
    }

    private void updateResultCount(int count) {
        binding.tvExploreResultCount.setText(getString(R.string.explore_result_count, count));
    }

    // -------------------------------------------------------------------------
    // Adapter listener
    // -------------------------------------------------------------------------

    @Override
    public void onRestaurantClick(Restaurant restaurant) {
        Intent intent = new Intent(this, RestaurantDetailActivity.class);
        intent.putExtra(RestaurantDetailActivity.EXTRA_RESTAURANT, restaurant);
        Location userLocation = getCurrentUserLocation();
        if (userLocation != null) {
            double distanceMeters = distanceTo(restaurant, userLocation);
            if (Double.isFinite(distanceMeters) && distanceMeters != Double.MAX_VALUE) {
                intent.putExtra(RestaurantDetailActivity.EXTRA_DISTANCE_METERS, distanceMeters);
            }
        }
        startActivity(intent);
    }

    @Override
    public void onFavoriteClick(Restaurant restaurant, boolean favorite) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            adapter.setFavorite(restaurant.getId(), !favorite);
            requestAuthentication();
            return;
        }
        if (favorite) {
            String id = user.getUid() + "_" + restaurant.getId();
            Map<String, Object> data = new HashMap<>();
            data.put("userId", user.getUid());
            data.put(restaurant.isEntertainment() ? "entertainmentId" : "restaurantId",
                    restaurant.getId());
            data.put("createdAt", FieldValue.serverTimestamp());
            data.put("updatedAt", FieldValue.serverTimestamp());
            db.collection(restaurant.isEntertainment()
                    ? "entertainmentFavorites" : "favorites").document(id).set(data, SetOptions.merge())
                    .addOnFailureListener(error -> rollbackFavorite(restaurant.getId(), false, error));
        } else {
            String id = favoriteDocuments.get(restaurant.getId());
            if (id == null) { adapter.setFavorite(restaurant.getId(), true); return; }
            db.collection(restaurant.isEntertainment()
                    ? "entertainmentFavorites" : "favorites").document(id).delete()
                    .addOnFailureListener(error -> rollbackFavorite(restaurant.getId(), true, error));
        }
    }

    private void rollbackFavorite(String id, boolean value, Exception error) {
        Log.e(TAG, "Favorite update failed: " + id, error);
        adapter.setFavorite(id, value);
        Toast.makeText(this, R.string.home_favorite_error, Toast.LENGTH_SHORT).show();
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private void syncNavigation(int id) {
        if (binding.bottomNavView.getSelectedItemId() == id) return;
        syncingNavigation = true;
        binding.bottomNavView.setSelectedItemId(id);
        syncingNavigation = false;
    }

    private void showError() {
        binding.layoutExploreEmpty.setVisibility(View.VISIBLE);
        binding.tvExploreEmptyTitle.setText(R.string.home_data_error);
        binding.tvExploreEmptySubtitle.setText(R.string.common_try_again_later);
        Toast.makeText(this, R.string.home_data_error, Toast.LENGTH_LONG).show();
    }

    private void openProtected(Class<?> destination) {
        if (auth.getCurrentUser() == null) requestAuthentication();
        else startActivity(new Intent(this, destination));
    }

    private void requestAuthentication() {
        Toast.makeText(this, R.string.authentication_required, Toast.LENGTH_SHORT).show();
        startActivity(new Intent(this, LoginActivity.class));
    }

    private void removeListeners() {
        if (restaurantListener != null) restaurantListener.remove();
        if (entertainmentListener != null) entertainmentListener.remove();
        if (categoryListener != null) categoryListener.remove();
        if (entertainmentCategoryListener != null) entertainmentCategoryListener.remove();
        if (favoriteListener != null) favoriteListener.remove();
        if (entertainmentFavoriteListener != null) entertainmentFavoriteListener.remove();
        restaurantListener = entertainmentListener = categoryListener =
                entertainmentCategoryListener = favoriteListener = entertainmentFavoriteListener = null;
    }

    private void restoreState(Bundle state) {
        if (state == null) return;
        query = state.getString("query", "");
        placeTypeFilter = state.getString("placeType", TYPE_ALL);
        restoreFilterState(state, "all_", allFilterState);
        restoreFilterState(state, "food_", foodFilterState);
        restoreFilterState(state, "entertainment_", entertainmentFilterState);
        activateFilterState();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        captureActiveFilterState();
        out.putString("query", query);
        out.putString("placeType", placeTypeFilter);
        saveFilterState(out, "all_", allFilterState);
        saveFilterState(out, "food_", foodFilterState);
        saveFilterState(out, "entertainment_", entertainmentFilterState);
    }

    private void restoreFilterState(Bundle bundle, String prefix, ExploreFilterState state) {
        state.categoryId = bundle.getString(prefix + "categoryId", "");
        state.rating4 = bundle.getBoolean(prefix + "rating4");
        state.lowPrice = bundle.getBoolean(prefix + "lowPrice");
        state.featuredOnly = bundle.getBoolean(prefix + "featuredOnly");
        state.sortNearest = bundle.getBoolean(prefix + "sortNearest");
        state.sortExplicit = bundle.getBoolean(prefix + "sortExplicit");
        state.sortMode = bundle.getInt(prefix + "sortMode", SORT_RATING);
    }

    private void saveFilterState(Bundle bundle, String prefix, ExploreFilterState state) {
        bundle.putString(prefix + "categoryId", state.categoryId);
        bundle.putBoolean(prefix + "rating4", state.rating4);
        bundle.putBoolean(prefix + "lowPrice", state.lowPrice);
        bundle.putBoolean(prefix + "featuredOnly", state.featuredOnly);
        bundle.putBoolean(prefix + "sortNearest", state.sortNearest);
        bundle.putBoolean(prefix + "sortExplicit", state.sortExplicit);
        bundle.putInt(prefix + "sortMode", state.sortMode);
    }

    private static String normalize(String input) {
        String n = Normalizer.normalize(
                value(input).toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return n.replace('đ', 'd').trim();
    }

    private static String value(String input) {
        return input == null ? "" : input;
    }
}
