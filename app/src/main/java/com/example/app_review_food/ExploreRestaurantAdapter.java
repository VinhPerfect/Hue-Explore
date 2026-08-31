package com.example.app_review_food;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.app_review_food.databinding.ItemExploreRestaurantBinding;
import com.example.app_review_food.image.CloudinaryImageUtils;
import com.example.app_review_food.model.Restaurant;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class ExploreRestaurantAdapter extends RecyclerView.Adapter<ExploreRestaurantAdapter.Holder> {
    interface Listener {
        void onRestaurantClick(Restaurant restaurant);
        void onFavoriteClick(Restaurant restaurant, boolean favorite);
    }
    private final List<Restaurant> restaurants = new ArrayList<>();
    private final Set<String> favoriteIds = new HashSet<>();
    private final Listener listener;

    ExploreRestaurantAdapter(Listener listener) { this.listener = listener; }
    void submitList(List<Restaurant> values) { restaurants.clear(); restaurants.addAll(values); notifyDataSetChanged(); }
    void setFavoriteIds(Set<String> ids) { favoriteIds.clear(); favoriteIds.addAll(ids); notifyDataSetChanged(); }
    void setFavorite(String id, boolean value) { if (value) favoriteIds.add(id); else favoriteIds.remove(id); notifyDataSetChanged(); }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemExploreRestaurantBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }
    @Override public void onBindViewHolder(@NonNull Holder holder, int position) { holder.bind(restaurants.get(position)); }
    @Override public int getItemCount() { return restaurants.size(); }

    class Holder extends RecyclerView.ViewHolder {
        private final ItemExploreRestaurantBinding binding;
        Holder(ItemExploreRestaurantBinding binding) { super(binding.getRoot()); this.binding = binding; }
        void bind(Restaurant restaurant) {
            binding.tvExploreName.setText(value(restaurant.getName(), itemView.getContext().getString(R.string.restaurant_unknown)));
            boolean hasReviews = restaurant.getReviewCount() > 0;
            // Rating luôn hiển thị, icon ẩn khi chưa có review
            binding.ivExploreRating.setVisibility(hasReviews
                    ? android.view.View.VISIBLE : android.view.View.GONE);
            binding.tvExploreRating.setText(hasReviews
                    ? String.format(Locale.getDefault(), "%.1f · %d đánh giá",
                            restaurant.getRating(), restaurant.getReviewCount())
                    : itemView.getContext().getString(R.string.restaurant_no_reviews));
            binding.tvExploreCategory.setText(value(restaurant.getCategory(), "—"));
            binding.tvExplorePrice.setText(value(restaurant.getPriceRange(),
                    itemView.getContext().getString(R.string.restaurant_price_missing)));
            binding.tvExplorePrice.setVisibility(android.view.View.VISIBLE);
            binding.tvExploreAddress.setText(value(restaurant.getAddress(),
                    itemView.getContext().getString(R.string.restaurant_address_placeholder)));
            binding.tvExploreDistance.setVisibility(android.view.View.GONE);
            int fallback = PlaceVisuals.restaurantFallback(restaurant);
            Glide.with(binding.ivExploreImage).load(CloudinaryImageUtils.cardUrl(restaurant.getImageUrl())).placeholder(fallback)
                    .error(fallback).thumbnail(0.25f).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .skipMemoryCache(false).centerCrop().into(binding.ivExploreImage);
            boolean favorite = favoriteIds.contains(restaurant.getId());
            binding.btnExploreFavorite.setIconResource(favorite ? R.drawable.ic_favorite : R.drawable.ic_favorite_border);
            binding.btnExploreFavorite.setIconTintResource(favorite ? R.color.secondary : R.color.on_surface_variant);
            binding.btnExploreFavorite.setContentDescription(itemView.getContext().getString(
                    favorite ? R.string.home_remove_favorite : R.string.home_add_favorite));
            binding.btnExploreFavorite.setOnClickListener(v -> {
                boolean next = !favoriteIds.contains(restaurant.getId());
                setFavorite(restaurant.getId(), next); listener.onFavoriteClick(restaurant, next);
            });
            binding.cardExploreRestaurant.setOnClickListener(v -> listener.onRestaurantClick(restaurant));
        }
    }
    private static String value(String value, String fallback) { return value == null || value.trim().isEmpty() ? fallback : value; }
}
