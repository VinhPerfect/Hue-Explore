package com.example.app_review_food;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.app_review_food.databinding.ActivityProfileListBinding;
import com.example.app_review_food.databinding.ItemMyReviewBinding;
import com.bumptech.glide.Glide;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MyReviewsActivity extends HueFoodActivity {
    private ActivityProfileListBinding binding;
    private final List<ReviewItem> allReviews = new ArrayList<>();
    private final List<ReviewItem> reviews = new ArrayList<>();
    private final Map<String, String> restaurantNames = new HashMap<>();
    private final Map<String, String> restaurantImages = new HashMap<>();
    private ReviewAdapter adapter;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private String statusFilter = "all";

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState); binding = ActivityProfileListBinding.inflate(getLayoutInflater()); setContentView(binding.getRoot());
        binding.toolbar.setTitle(R.string.profile_reviews); binding.toolbar.setNavigationOnClickListener(v -> finish());
        adapter = new ReviewAdapter(); binding.rvItems.setLayoutManager(new LinearLayoutManager(this)); binding.rvItems.setAdapter(adapter);
        binding.scrollFavoriteFilter.setVisibility(View.VISIBLE);
        binding.chipFavoriteAll.setText(R.string.place_type_all);
        binding.chipFavoriteFood.setText(R.string.review_status_pending_moderation);
        binding.chipFavoriteEntertainment.setText(R.string.review_status_approved);
        com.google.android.material.chip.Chip rejectedChip = new com.google.android.material.chip.Chip(this);
        rejectedChip.setId(View.generateViewId());
        rejectedChip.setText(R.string.review_status_rejected);
        rejectedChip.setCheckable(true);
        binding.chipGroupFavoriteFilter.addView(rejectedChip);
        int rejectedChipId = rejectedChip.getId();
        binding.chipGroupFavoriteFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            statusFilter = id == R.id.chipFavoriteFood ? "pending"
                    : id == R.id.chipFavoriteEntertainment ? "approved"
                    : id == rejectedChipId ? "rejected" : "all";
            applyFilter();
        });
        binding.ivEmptyState.setImageResource(R.drawable.ic_star_filled);
        binding.tvEmptySubtitle.setText(R.string.reviews_empty_subtitle);
        loadReviews();
    }

    private void loadReviews() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser(); if (user == null) { finish(); return; }
        binding.progressList.setVisibility(View.VISIBLE); binding.layoutEmpty.setVisibility(View.GONE);
        db.collection("reviews").whereEqualTo("userId", user.getUid()).get().addOnSuccessListener(snapshot -> {
            allReviews.clear();
            for (DocumentSnapshot doc : snapshot.getDocuments()) allReviews.add(new ReviewItem(doc));
            allReviews.sort((first, second) -> {
                if (first.createdAt == null && second.createdAt == null) return 0;
                if (first.createdAt == null) return 1;
                if (second.createdAt == null) return -1;
                return second.createdAt.compareTo(first.createdAt);
            });
            binding.progressList.setVisibility(View.GONE); applyFilter();
            for (ReviewItem item : allReviews) loadRestaurantName(item.restaurantId, item.targetType);
        }).addOnFailureListener(error -> { binding.progressList.setVisibility(View.GONE); binding.tvEmpty.setText(R.string.reviews_error); binding.tvEmptySubtitle.setText(R.string.common_try_again_later); binding.layoutEmpty.setVisibility(View.VISIBLE); Toast.makeText(this, R.string.reviews_error, Toast.LENGTH_LONG).show(); });
    }

    private void applyFilter() {
        reviews.clear();
        for (ReviewItem item : allReviews) {
            if ("all".equals(statusFilter) || statusFilter.equals(item.status)) reviews.add(item);
        }
        adapter.notifyDataSetChanged();
        binding.tvEmpty.setText(R.string.reviews_empty);
        binding.layoutEmpty.setVisibility(reviews.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void loadRestaurantName(String id, String targetType) {
        if (id == null || restaurantNames.containsKey(id)) return;
        db.collection("entertainment".equals(targetType) ? "entertainments" : "Restaurants")
                .document(id).get().addOnSuccessListener(doc -> {
            restaurantNames.put(id, doc.exists() && doc.getString("name") != null ? doc.getString("name") : getString(R.string.restaurant_unknown));
            restaurantImages.put(id, doc.getString("imageUrl"));
            adapter.notifyDataSetChanged();
        });
    }

    private static class ReviewItem {
        final String restaurantId, targetType, content, status, moderationNote;
        final float rating; final Timestamp createdAt;
        ReviewItem(DocumentSnapshot doc) {
            String target = doc.getString("targetId");
            String entertainmentId = doc.getString("entertainmentId");
            restaurantId = target != null ? target : entertainmentId != null
                    ? entertainmentId : doc.getString("restaurantId");
            String type = doc.getString("targetType");
            targetType = type == null ? (entertainmentId == null ? "food" : "entertainment") : type;
            content = doc.getString("content");
            String rawStatus = doc.getString("status");
            status = "approved".equals(rawStatus) || "rejected".equals(rawStatus)
                    ? rawStatus : "pending";
            String note = doc.getString("moderationNote");
            moderationNote = note == null ? doc.getString("rejectionReason") : note;
            Double ratingValue = doc.getDouble("rating"); rating = ratingValue == null ? 0f : ratingValue.floatValue(); createdAt = doc.getTimestamp("createdAt");
        }
    }

    private class ReviewAdapter extends RecyclerView.Adapter<ReviewAdapter.Holder> {
        @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) { return new Holder(ItemMyReviewBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false)); }
        @Override public void onBindViewHolder(@NonNull Holder holder, int position) { holder.bind(reviews.get(position)); }
        @Override public int getItemCount() { return reviews.size(); }
        class Holder extends RecyclerView.ViewHolder {
            final ItemMyReviewBinding item; Holder(ItemMyReviewBinding item) { super(item.getRoot()); this.item = item; }
            void bind(ReviewItem review) {
                item.tvRestaurantName.setText(restaurantNames.getOrDefault(review.restaurantId, getString(R.string.restaurant_loading)));
                Glide.with(item.ivRestaurantThumbnail).load(restaurantImages.get(review.restaurantId))
                        .placeholder(R.drawable.ic_food_placeholder).error(R.drawable.ic_food_placeholder)
                        .centerCrop().into(item.ivRestaurantThumbnail);
                item.tvContent.setText(review.content == null ? "" : review.content); item.ratingReview.setRating(review.rating);
                if ("approved".equals(review.status)) {
                    item.tvStatus.setText(R.string.review_status_approved);
                    item.tvStatus.setTextColor(getColor(R.color.success));
                } else if ("rejected".equals(review.status)) {
                    item.tvStatus.setText(R.string.review_status_rejected);
                    item.tvStatus.setTextColor(getColor(R.color.error));
                } else {
                    item.tvStatus.setText(R.string.review_status_pending_moderation);
                    item.tvStatus.setTextColor(getColor(R.color.primary));
                }
                boolean showNote = "rejected".equals(review.status)
                        && review.moderationNote != null && !review.moderationNote.trim().isEmpty();
                item.tvModerationNote.setVisibility(showNote ? View.VISIBLE : View.GONE);
                if (showNote) item.tvModerationNote.setText(getString(
                        R.string.review_rejection_reason, review.moderationNote));
                item.tvDate.setText(review.createdAt == null ? "" : DateFormat.getDateInstance(DateFormat.MEDIUM).format(review.createdAt.toDate()));
                item.getRoot().setOnClickListener(v -> openRestaurant(review.restaurantId, review.targetType));
            }
        }
    }

    private void openRestaurant(String restaurantId, String targetType) {
        if (restaurantId == null) return;
        db.collection("entertainment".equals(targetType) ? "entertainments" : "Restaurants")
                .document(restaurantId).get().addOnSuccessListener(doc -> {
            com.example.app_review_food.model.Restaurant restaurant = doc.toObject(com.example.app_review_food.model.Restaurant.class);
            if (restaurant == null) return;
            restaurant.setId(doc.getId());
            restaurant.setPlaceType("entertainment".equals(targetType) ? "entertainment" : "food");
            android.content.Intent intent = new android.content.Intent(this, RestaurantDetailActivity.class);
            intent.putExtra(RestaurantDetailActivity.EXTRA_RESTAURANT, restaurant);
            startActivity(intent);
        });
    }
}
