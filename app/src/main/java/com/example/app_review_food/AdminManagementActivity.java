package com.example.app_review_food;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.app_review_food.databinding.ActivityAdminManagementBinding;
import com.example.app_review_food.databinding.ItemAdminRecordBinding;
import com.example.app_review_food.image.CloudinaryImageUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.text.Normalizer;

/** One audited admin list surface; behavior is selected by an explicit management mode. */
public final class AdminManagementActivity extends HueFoodActivity {
    public static final String EXTRA_MODE = "adminMode";
    public static final String RESTAURANTS = "restaurants", USERS = "users",
            CATEGORIES = "categories", REPORTS = "reports", VIDEOS = "videos",
            ITEMS = "items", ENTERTAINMENTS = "entertainments",
            ENTERTAINMENT_CATEGORIES = "entertainmentCategories",
            ENTERTAINMENT_SERVICES = "entertainmentServices",
            ENTERTAINMENT_VIDEOS = "entertainmentVideos",
            FOOD_FEATURED = "foodFeatured",
            ENTERTAINMENT_FEATURED = "entertainmentFeatured";
    private ActivityAdminManagementBinding binding;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final List<DocumentSnapshot> allRecords = new ArrayList<>();
    private final List<DocumentSnapshot> records = new ArrayList<>();
    private final Map<String, String> restaurantNames = new LinkedHashMap<>();
    private final Map<String, String> restaurantTypes = new LinkedHashMap<>();
    private RecordAdapter adapter;
    private String mode;
    private String placeTypeFilter = "all";
    private String searchQuery = "";

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAdminManagementBinding.inflate(getLayoutInflater()); setContentView(binding.getRoot());
        mode = getIntent().getStringExtra(EXTRA_MODE);
        if (!RESTAURANTS.equals(mode) && !USERS.equals(mode) && !CATEGORIES.equals(mode)
                && !REPORTS.equals(mode) && !VIDEOS.equals(mode)
                && !ITEMS.equals(mode) && !ENTERTAINMENTS.equals(mode)
                && !ENTERTAINMENT_CATEGORIES.equals(mode)
                && !ENTERTAINMENT_SERVICES.equals(mode)
                && !ENTERTAINMENT_VIDEOS.equals(mode)
                && !FOOD_FEATURED.equals(mode)
                && !ENTERTAINMENT_FEATURED.equals(mode)) { finish(); return; }
        binding.toolbarAdminManagement.setTitle(titleForMode()); binding.toolbarAdminManagement.setNavigationOnClickListener(v -> finish());
        binding.etAdminSearch.setHint(searchHintForMode());
        binding.etAdminSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                searchQuery = normalize(value == null ? "" : value.toString());
                applyFilter();
            }
            @Override public void afterTextChanged(Editable value) { }
        });
        binding.btnAdminAdd.setVisibility(!isFeaturedMode() && (RESTAURANTS.equals(mode) || CATEGORIES.equals(mode)
                || VIDEOS.equals(mode) || ITEMS.equals(mode) || isEntertainmentMode())
                ? View.VISIBLE : View.GONE);
        binding.btnAdminAdd.setOnClickListener(v -> {
            if (VIDEOS.equals(mode) || ENTERTAINMENT_VIDEOS.equals(mode))
                startActivity(AdminEditVideoActivity.intent(this, null, ENTERTAINMENT_VIDEOS.equals(mode)));
            else startActivity(AdminEditEntityActivity.intent(this, mode, null));
        });
        
        if (RESTAURANTS.equals(mode) || CATEGORIES.equals(mode)
                || ITEMS.equals(mode) || VIDEOS.equals(mode)) {
            binding.scrollAdminFilter.setVisibility(View.VISIBLE);
            binding.chipGroupAdminFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
                if (checkedIds.isEmpty()) return;
                int id = checkedIds.get(0);
                if (id == R.id.chipFilterFood) placeTypeFilter = "food";
                else if (id == R.id.chipFilterEntertainment) placeTypeFilter = "entertainment";
                else placeTypeFilter = "all";
                applyFilter();
            });
        }
        
        adapter = new RecordAdapter(); binding.rvAdminManagement.setLayoutManager(new LinearLayoutManager(this)); binding.rvAdminManagement.setAdapter(adapter);
        verifyAdmin();
    }

    @Override protected void onResume() { super.onResume(); if (adapter != null && binding.getRoot().isShown()) load(); }

    private void verifyAdmin() {
        String uid = FirebaseAuth.getInstance().getUid(); if (uid == null) { finish(); return; }
        binding.getRoot().setVisibility(View.INVISIBLE);
        db.collection("users").document(uid).get().addOnSuccessListener(doc -> {
            if (!doc.exists() || !"admin".equals(doc.getString("role")) || "disabled".equals(doc.getString("accountStatus"))) { finish(); return; }
            binding.getRoot().setVisibility(View.VISIBLE); load();
        }).addOnFailureListener(e -> finish());
    }

    private void load() {
        binding.progressAdminManagement.setVisibility(View.VISIBLE);
        if (VIDEOS.equals(mode) || ITEMS.equals(mode) || ENTERTAINMENT_SERVICES.equals(mode)
                || ENTERTAINMENT_VIDEOS.equals(mode)) {
            db.collection(ENTERTAINMENT_SERVICES.equals(mode) || ENTERTAINMENT_VIDEOS.equals(mode)
                    ? "entertainments" : "Restaurants").get().addOnSuccessListener(snapshot -> {
                restaurantNames.clear();
                restaurantTypes.clear();
                for (DocumentSnapshot document : snapshot.getDocuments()) {
                    restaurantNames.put(document.getId(), value(document.getString("name"), document.getId()));
                    restaurantTypes.put(document.getId(), value(
                            document.getString("placeType"), isEntertainmentMode() ? "entertainment" : "food"));
                }
                loadRecords();
            }).addOnFailureListener(error -> loadRecords());
            return;
        }
        loadRecords();
    }

    private void loadRecords() {
        db.collection(collection()).get().addOnSuccessListener(snapshot -> {
            allRecords.clear(); allRecords.addAll(snapshot.getDocuments());
            if (isFeaturedMode()) allRecords.sort((a, b) -> {
                int featured = Boolean.compare(Boolean.TRUE.equals(b.getBoolean("isFeatured")),
                        Boolean.TRUE.equals(a.getBoolean("isFeatured")));
                if (featured != 0) return featured;
                int order = Long.compare(value(a.getLong("featuredOrder"), 999L),
                        value(b.getLong("featuredOrder"), 999L));
                return order != 0 ? order : title(a).compareToIgnoreCase(title(b));
            });
            else allRecords.sort((a,b) -> title(a).compareToIgnoreCase(title(b)));
            binding.progressAdminManagement.setVisibility(View.GONE); 
            applyFilter();
        }).addOnFailureListener(e -> { binding.progressAdminManagement.setVisibility(View.GONE); Toast.makeText(this, R.string.admin_action_failed, Toast.LENGTH_LONG).show(); });
    }

    private void applyFilter() {
        records.clear();
        for (DocumentSnapshot doc : allRecords) {
            if (!matchesSearch(doc)) continue;
            if ("all".equals(placeTypeFilter)) {
                records.add(doc);
            } else {
                String type;
                if (RESTAURANTS.equals(mode)) type = value(doc.getString("placeType"), "food");
                else if (CATEGORIES.equals(mode)) type = value(doc.getString("categoryType"), "food");
                else if (ITEMS.equals(mode) || VIDEOS.equals(mode)) type = value(
                        restaurantTypes.get(doc.getString("restaurantId")), "food");
                else type = "all";
                
                if (placeTypeFilter.equals(type)) records.add(doc);
            }
        }
        adapter.notifyDataSetChanged();
        binding.tvAdminManagementEmpty.setVisibility(records.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private boolean matchesSearch(DocumentSnapshot document) {
        if (searchQuery.isEmpty()) return true;
        StringBuilder searchable = new StringBuilder();
        appendSearch(searchable, title(document));
        appendSearch(searchable, subtitle(document));
        appendSearch(searchable, document.getId());
        appendSearch(searchable, document.getString("name"));
        appendSearch(searchable, document.getString("address"));
        appendSearch(searchable, document.getString("category"));
        appendSearch(searchable, document.getString("displayName"));
        appendSearch(searchable, document.getString("email"));
        appendSearch(searchable, document.getString("content"));
        appendSearch(searchable, document.getString("reason"));
        appendSearch(searchable, document.getString("creatorName"));
        appendSearch(searchable, document.getString("source"));
        String restaurantId = document.getString(ENTERTAINMENT_SERVICES.equals(mode)
                || ENTERTAINMENT_VIDEOS.equals(mode) ? "entertainmentId" : "restaurantId");
        appendSearch(searchable, restaurantNames.get(restaurantId));
        return normalize(searchable.toString()).contains(searchQuery);
    }

    private static void appendSearch(StringBuilder destination, String value) {
        if (value != null && !value.trim().isEmpty()) destination.append(' ').append(value);
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .trim();
    }

    private int searchHintForMode() {
        if (RESTAURANTS.equals(mode) || FOOD_FEATURED.equals(mode)) return R.string.admin_search_restaurants;
        if (ENTERTAINMENTS.equals(mode) || ENTERTAINMENT_FEATURED.equals(mode)) return R.string.admin_search_entertainments;
        if (CATEGORIES.equals(mode) || ENTERTAINMENT_CATEGORIES.equals(mode)) return R.string.admin_search_categories;
        if (ITEMS.equals(mode)) return R.string.admin_search_items;
        if (ENTERTAINMENT_SERVICES.equals(mode)) return R.string.admin_search_services;
        if (USERS.equals(mode)) return R.string.admin_search_users;
        if (VIDEOS.equals(mode) || ENTERTAINMENT_VIDEOS.equals(mode)) return R.string.admin_search_videos;
        if (REPORTS.equals(mode)) return R.string.admin_search_reports;
        return R.string.admin_search_default;
    }

    private int titleForMode() {
        if (RESTAURANTS.equals(mode)) return R.string.admin_restaurants_title;
        if (USERS.equals(mode)) return R.string.admin_users_title;
        if (CATEGORIES.equals(mode)) return R.string.admin_categories_title;
        if (VIDEOS.equals(mode)) return R.string.admin_videos_title;
        if (ITEMS.equals(mode)) return R.string.admin_items_title;
        if (ENTERTAINMENTS.equals(mode)) return R.string.admin_entertainments_title;
        if (ENTERTAINMENT_CATEGORIES.equals(mode)) return R.string.admin_entertainment_categories_title;
        if (ENTERTAINMENT_SERVICES.equals(mode)) return R.string.admin_entertainment_services_title;
        if (ENTERTAINMENT_VIDEOS.equals(mode)) return R.string.admin_entertainment_videos_title;
        if (FOOD_FEATURED.equals(mode)) return R.string.admin_food_featured_title;
        if (ENTERTAINMENT_FEATURED.equals(mode)) return R.string.admin_entertainment_featured_title;
        return R.string.admin_reports_title;
    }
    private String collection() {
        if (RESTAURANTS.equals(mode)) return "Restaurants";
        if (VIDEOS.equals(mode)) return "restaurantVideos";
        if (ITEMS.equals(mode)) return "menuItems";
        if (FOOD_FEATURED.equals(mode)) return "Restaurants";
        if (ENTERTAINMENT_FEATURED.equals(mode)) return "entertainments";
        if (isEntertainmentMode()) return mode;
        return mode;
    }
    private String title(DocumentSnapshot d) {
        if (USERS.equals(mode)) return value(d.getString("displayName"), value(d.getString("email"), d.getId()));
        if (REPORTS.equals(mode)) return value(d.getString("reason"), d.getId());
        if (VIDEOS.equals(mode) || ENTERTAINMENT_VIDEOS.equals(mode)) return value(d.getString("title"), getString(R.string.video_review_untitled));
        if (ITEMS.equals(mode) || ENTERTAINMENT_SERVICES.equals(mode)) return value(d.getString("name"), d.getId());
        return value(d.getString("name"), d.getId());
    }
    private String subtitle(DocumentSnapshot d) {
        if (RESTAURANTS.equals(mode) || ENTERTAINMENTS.equals(mode) || isFeaturedMode())
            return value(d.getString("address"), "—") + "\n"
                    + value(d.getString("category"), "") + " · ★ "
                    + value(d.getDouble("rating"), 0d) + " · order "
                    + value(d.getLong("featuredOrder"), 999L);
        if (USERS.equals(mode)) return value(d.getString("email"), "—") + "\nUID: " + d.getId();
        if (CATEGORIES.equals(mode) || ENTERTAINMENT_CATEGORIES.equals(mode)) return value(d.getString("slug"), "—") + " · order " + value(d.getLong("order"), 0L);
        if (VIDEOS.equals(mode) || ENTERTAINMENT_VIDEOS.equals(mode)) {
            String restaurantId = value(d.getString(ENTERTAINMENT_VIDEOS.equals(mode) ? "entertainmentId" : "restaurantId"), "—");
            String restaurant = restaurantNames.getOrDefault(restaurantId, restaurantId);
            return restaurant + "\n" + value(d.getString("creatorName"), "—")
                    + " · " + value(d.getString("source"), "—");
        }
        if (ITEMS.equals(mode) || ENTERTAINMENT_SERVICES.equals(mode)) {
            String restaurantId = value(d.getString(ENTERTAINMENT_SERVICES.equals(mode) ? "entertainmentId" : "restaurantId"), "—");
            return restaurantNames.getOrDefault(restaurantId, restaurantId) + "\n"
                    + value(d.getString(ENTERTAINMENT_SERVICES.equals(mode) ? "serviceType" : "itemType"), "food") + " · "
                    + value(d.getString("category"), "—");
        }
        return value(d.getString("targetType"), "—") + "/" + value(d.getString("targetId"), "—") + "\nNgười báo cáo: " + value(d.getString("reporterId"), "—");
    }
    private String status(DocumentSnapshot d) {
        if (isFeaturedMode()) return Boolean.TRUE.equals(d.getBoolean("isFeatured")) ? "featured" : "normal";
        if (USERS.equals(mode)) return value(d.getString("role"), "user") + " · " + value(d.getString("accountStatus"), "active");
        if (CATEGORIES.equals(mode) || ENTERTAINMENT_CATEGORIES.equals(mode)) return Boolean.FALSE.equals(d.getBoolean("active")) ? "disabled" : "active";
        if (VIDEOS.equals(mode) || ENTERTAINMENT_VIDEOS.equals(mode)) return Boolean.TRUE.equals(d.getBoolean("active")) ? "active" : "inactive";
        if (ITEMS.equals(mode) || ENTERTAINMENT_SERVICES.equals(mode)) return Boolean.FALSE.equals(d.getBoolean("available")) ? "inactive" : "active";
        return value(d.getString("status"), "active");
    }
    private String image(DocumentSnapshot d) {
        if (USERS.equals(mode)) return d.getString("avatarUrl");
        if (ENTERTAINMENT_CATEGORIES.equals(mode)) {
            String imageUrl = d.getString("imageUrl");
            return imageUrl == null || imageUrl.trim().isEmpty() ? d.getString("iconUrl") : imageUrl;
        }
        if (CATEGORIES.equals(mode)) return d.getString("iconUrl");
        if (RESTAURANTS.equals(mode) || ENTERTAINMENTS.equals(mode) || isFeaturedMode()) return d.getString("imageUrl");
        if (VIDEOS.equals(mode) || ENTERTAINMENT_VIDEOS.equals(mode)) return d.getString("thumbnailUrl");
        if (ITEMS.equals(mode) || ENTERTAINMENT_SERVICES.equals(mode)) return d.getString("imageUrl");
        return null;
    }

    private int imageFallback(DocumentSnapshot d) {
        if (USERS.equals(mode)) return R.drawable.ic_person_placeholder;
        if (ENTERTAINMENTS.equals(mode) || ENTERTAINMENT_FEATURED.equals(mode) || (RESTAURANTS.equals(mode)
                && "entertainment".equals(value(d.getString("placeType"), "food")))) {
            return PlaceVisuals.entertainmentFallback(
                    d.getString("categoryId"), d.getString("category"), d.getString("name"));
        }
        if (ENTERTAINMENT_CATEGORIES.equals(mode) || (CATEGORIES.equals(mode)
                && "entertainment".equals(value(d.getString("categoryType"), "food")))) {
            return PlaceVisuals.entertainmentFallback(
                    d.getString("slug"), d.getString("name"), d.getId());
        }
        if (ENTERTAINMENT_SERVICES.equals(mode) || (ITEMS.equals(mode)
                && "entertainment".equals(value(
                restaurantTypes.get(d.getString("restaurantId")), "food")))) {
            return "ticket".equals(d.getString(ENTERTAINMENT_SERVICES.equals(mode)
                    ? "serviceType" : "itemType"))
                    ? R.drawable.ic_cinema : R.drawable.ic_sport;
        }
        return R.drawable.ic_food_placeholder;
    }

    private void primary(DocumentSnapshot d) {
        if (VIDEOS.equals(mode) || ENTERTAINMENT_VIDEOS.equals(mode)) { startActivity(AdminEditVideoActivity.intent(this, d.getId(), ENTERTAINMENT_VIDEOS.equals(mode))); return; }
        if (isFeaturedMode()) {
            startActivity(AdminEditEntityActivity.intent(this,
                    ENTERTAINMENT_FEATURED.equals(mode) ? ENTERTAINMENTS : RESTAURANTS, d.getId()));
            return;
        }
        if (RESTAURANTS.equals(mode) || CATEGORIES.equals(mode) || ITEMS.equals(mode)
                || ENTERTAINMENTS.equals(mode) || ENTERTAINMENT_CATEGORIES.equals(mode)
                || ENTERTAINMENT_SERVICES.equals(mode)) { startActivity(AdminEditEntityActivity.intent(this, mode, d.getId())); return; }
        if (USERS.equals(mode)) {
            String message = "UID: " + d.getId() + "\nTên: " + value(d.getString("displayName"), "—") + "\nEmail: " + value(d.getString("email"), "—")
                    + "\nRole: " + value(d.getString("role"), "user") + "\nTrạng thái: " + value(d.getString("accountStatus"), "active");
            new MaterialAlertDialogBuilder(this).setTitle(R.string.admin_users_title).setMessage(message).setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        viewReportTarget(d);
    }

    private void secondary(DocumentSnapshot d) {
        if (isFeaturedMode()) update(d, "isFeatured", !Boolean.TRUE.equals(d.getBoolean("isFeatured")));
        else if (RESTAURANTS.equals(mode) || ENTERTAINMENTS.equals(mode)) update(d, "status", "inactive".equals(d.getString("status")) ? "active" : "inactive");
        else if (CATEGORIES.equals(mode) || ENTERTAINMENT_CATEGORIES.equals(mode)) update(d, "active", Boolean.FALSE.equals(d.getBoolean("active")));
        else if (VIDEOS.equals(mode) || ENTERTAINMENT_VIDEOS.equals(mode)) update(d, "active", !Boolean.TRUE.equals(d.getBoolean("active")));
        else if (ITEMS.equals(mode) || ENTERTAINMENT_SERVICES.equals(mode)) update(d, "available", Boolean.FALSE.equals(d.getBoolean("available")));
        else if (USERS.equals(mode)) {
            if (d.getId().equals(FirebaseAuth.getInstance().getUid())) { Toast.makeText(this, "Không thể tự thay đổi role của tài khoản đang dùng.", Toast.LENGTH_LONG).show(); return; }
            update(d, "role", "admin".equals(d.getString("role")) ? "user" : "admin");
        } else update(d, "status", "resolved");
    }

    private void danger(DocumentSnapshot d) {
        if (USERS.equals(mode)) {
            if (d.getId().equals(FirebaseAuth.getInstance().getUid())) { Toast.makeText(this, "Không thể tự vô hiệu hóa tài khoản đang dùng.", Toast.LENGTH_LONG).show(); return; }
            update(d, "accountStatus", "disabled".equals(d.getString("accountStatus")) ? "active" : "disabled");
        } else if (REPORTS.equals(mode)) update(d, "status", "dismissed");
        else new MaterialAlertDialogBuilder(this).setMessage(R.string.admin_delete_confirm).setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> db.collection(collection()).document(d.getId()).delete()
                        .addOnSuccessListener(v -> load()).addOnFailureListener(e -> failed())).show();
    }

    private void update(DocumentSnapshot d, String field, Object value) {
        Map<String,Object> changes = new HashMap<>(); changes.put(field, value); changes.put("updatedAt", FieldValue.serverTimestamp());
        db.collection(collection()).document(d.getId()).update(changes).addOnSuccessListener(v -> load()).addOnFailureListener(e -> failed());
    }

    private void viewReportTarget(DocumentSnapshot report) {
        String type = report.getString("targetType"), id = report.getString("targetId");
        String targetCollection = "restaurant".equals(type) || "food".equals(type) ? "Restaurants"
                : "entertainment".equals(type) ? "entertainments"
                : "review".equals(type) ? "reviews" : null;
        if (targetCollection == null || id == null) { new MaterialAlertDialogBuilder(this).setMessage("Không xác định được đối tượng báo cáo.").setPositiveButton(android.R.string.ok,null).show(); return; }
        db.collection(targetCollection).document(id).get().addOnSuccessListener(doc -> {
            String detail = doc.exists() ? value(doc.getString("title"), value(doc.getString("content"), value(doc.getString("name"), doc.getId()))) : "Đối tượng không còn tồn tại.";
            new MaterialAlertDialogBuilder(this).setTitle(value(report.getString("reason"), "Báo cáo")).setMessage(detail).setPositiveButton(android.R.string.ok,null).show();
        }).addOnFailureListener(e -> failed());
    }

    private void failed() { Toast.makeText(this, R.string.admin_action_failed, Toast.LENGTH_LONG).show(); }
    private boolean isEntertainmentMode() {
        return ENTERTAINMENTS.equals(mode) || ENTERTAINMENT_CATEGORIES.equals(mode)
                || ENTERTAINMENT_SERVICES.equals(mode) || ENTERTAINMENT_VIDEOS.equals(mode)
                || ENTERTAINMENT_FEATURED.equals(mode);
    }
    private boolean isFeaturedMode() {
        return FOOD_FEATURED.equals(mode) || ENTERTAINMENT_FEATURED.equals(mode);
    }
    private static String value(String v, String fallback) { return v == null || v.trim().isEmpty() ? fallback : v.trim(); }
    private static long value(Long v, long fallback) { return v == null ? fallback : v; }
    private static double value(Double v, double fallback) { return v == null ? fallback : v; }

    private final class RecordAdapter extends RecyclerView.Adapter<RecordAdapter.Holder> {
        @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup p, int type) { return new Holder(ItemAdminRecordBinding.inflate(LayoutInflater.from(p.getContext()), p, false)); }
        @Override public void onBindViewHolder(@NonNull Holder h, int position) { h.bind(records.get(position)); }
        @Override public int getItemCount() { return records.size(); }
        final class Holder extends RecyclerView.ViewHolder {
            final ItemAdminRecordBinding item; Holder(ItemAdminRecordBinding item) { super(item.getRoot()); this.item=item; }
            void bind(DocumentSnapshot d) {
                item.tvAdminRecordTitle.setText(title(d)); item.tvAdminRecordSubtitle.setText(subtitle(d)); item.tvAdminRecordStatus.setText(status(d));
                int fallback = imageFallback(d);
                Glide.with(itemView).load(CloudinaryImageUtils.thumbnailUrl(image(d)))
                        .placeholder(fallback).error(fallback).thumbnail(0.25f)
                        .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                        .skipMemoryCache(false).centerCrop().into(item.ivAdminRecord);
                item.btnAdminRecordPrimary.setText(REPORTS.equals(mode) || USERS.equals(mode) ? R.string.view : R.string.edit);
                if (isFeaturedMode()) item.btnAdminRecordSecondary.setText(Boolean.TRUE.equals(d.getBoolean("isFeatured"))
                        ? R.string.admin_unmark_featured : R.string.admin_mark_featured);
                else if (RESTAURANTS.equals(mode) || CATEGORIES.equals(mode) || VIDEOS.equals(mode) || ITEMS.equals(mode) || isEntertainmentMode()) item.btnAdminRecordSecondary.setText("active".equals(status(d)) ? R.string.disable : R.string.enable);
                else if (USERS.equals(mode)) item.btnAdminRecordSecondary.setText("admin".equals(d.getString("role")) ? R.string.make_user : R.string.make_admin);
                else item.btnAdminRecordSecondary.setText(R.string.resolve);
                item.btnAdminRecordDanger.setVisibility(isFeaturedMode() ? View.GONE : View.VISIBLE);
                if (USERS.equals(mode)) item.btnAdminRecordDanger.setText("disabled".equals(d.getString("accountStatus")) ? R.string.enable : R.string.disable);
                else if (REPORTS.equals(mode)) item.btnAdminRecordDanger.setText(R.string.dismiss_report); else item.btnAdminRecordDanger.setText(R.string.delete);
                item.btnAdminRecordPrimary.setOnClickListener(v -> primary(d)); item.btnAdminRecordSecondary.setOnClickListener(v -> secondary(d)); item.btnAdminRecordDanger.setOnClickListener(v -> danger(d));
            }
        }
    }
}
