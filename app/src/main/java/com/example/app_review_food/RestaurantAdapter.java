package com.example.app_review_food;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.app_review_food.databinding.ItemRestaurantBinding;
import com.example.app_review_food.image.CloudinaryImageUtils;
import com.example.app_review_food.model.Restaurant;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;
import java.text.Normalizer;
import java.util.regex.Pattern;

public class RestaurantAdapter extends RecyclerView.Adapter<RestaurantAdapter.RestaurantViewHolder> {

    public interface OnRestaurantClickListener {
        void onRestaurantClick(Restaurant restaurant);
    }
    public interface OnFavoriteClickListener {
        void onFavoriteClick(Restaurant restaurant, boolean shouldFavorite);
    }

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private final List<Restaurant> allRestaurants = new ArrayList<>();
    private final List<Restaurant> restaurants = new ArrayList<>();
    private final OnRestaurantClickListener listener;
    private final OnFavoriteClickListener favoriteListener;
    private final boolean horizontalCard;
    private final Set<String> favoriteRestaurantIds = new HashSet<>();
    private String currentQuery = "";

    public RestaurantAdapter(OnRestaurantClickListener listener) {
        this(listener, null, false);
    }

    public RestaurantAdapter(OnRestaurantClickListener listener, OnFavoriteClickListener favoriteListener) {
        this(listener, favoriteListener, false);
    }

    public RestaurantAdapter(OnRestaurantClickListener listener,
                             OnFavoriteClickListener favoriteListener,
                             boolean horizontalCard) {
        this.listener = listener;
        this.favoriteListener = favoriteListener;
        this.horizontalCard = horizontalCard;
    }

    public void submitList(List<Restaurant> newRestaurants) {
        allRestaurants.clear();
        allRestaurants.addAll(newRestaurants);
        applyFilter();
    }

    public void filter(String query) {
        currentQuery = normalize(query);
        applyFilter();
    }

    public void filterCategory(String category) {
        currentQuery = normalize(category);
        applyFilter();
    }

    public void setFavoriteRestaurantIds(Set<String> ids) {
        List<Integer> changedPositions = new ArrayList<>();
        for (int position = 0; position < restaurants.size(); position++) {
            String id = restaurants.get(position).getId();
            if (favoriteRestaurantIds.contains(id) != ids.contains(id)) {
                changedPositions.add(position);
            }
        }
        favoriteRestaurantIds.clear();
        favoriteRestaurantIds.addAll(ids);
        for (int position : changedPositions) notifyItemChanged(position);
    }

    public void setFavoriteState(String restaurantId, boolean favorite) {
        boolean changed = favorite
                ? favoriteRestaurantIds.add(restaurantId)
                : favoriteRestaurantIds.remove(restaurantId);
        if (!changed) return;
        for (int position = 0; position < restaurants.size(); position++) {
            String id = restaurants.get(position).getId();
            if (restaurantId == null ? id == null : restaurantId.equals(id)) {
                notifyItemChanged(position);
            }
        }
    }

    private void applyFilter() {
        restaurants.clear();
        if (currentQuery.isEmpty()) {
            restaurants.addAll(allRestaurants);
        } else {
            for (Restaurant restaurant : allRestaurants) {
                String searchableText = normalize(joinFields(
                        restaurant.getName(), restaurant.getAddress(), restaurant.getCategory(),
                        restaurant.getOpenTime(), restaurant.getPriceRange(),
                        restaurant.getSearchKeywords()));
                if (searchableText.contains(currentQuery)) restaurants.add(restaurant);
            }
        }
        notifyDataSetChanged();
    }

    private static String joinFields(String... fields) {
        StringBuilder builder = new StringBuilder();
        for (String field : fields) {
            if (field != null) builder.append(field).append(' ');
        }
        return builder.toString();
    }

    private static String normalize(String value) {
        if (value == null) return "";
        String decomposed = Normalizer.normalize(
                value.toLowerCase(Locale.ROOT).trim(), Normalizer.Form.NFD);
        return DIACRITICS.matcher(decomposed)
                .replaceAll("")
                .replace('đ', 'd')
                .replaceAll("\\s+", " ");
    }

    @NonNull
    @Override
    public RestaurantViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemRestaurantBinding binding = ItemRestaurantBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        if (horizontalCard) {
            // Featured / Recommendations: cố định cả width lẫn height để các card đồng đều
            int widthPx = Math.round(268f * parent.getResources().getDisplayMetrics().density);
            int heightPx = Math.round(376f * parent.getResources().getDisplayMetrics().density);
            ViewGroup.MarginLayoutParams params =
                    (ViewGroup.MarginLayoutParams) binding.getRoot().getLayoutParams();
            params.width = widthPx;
            params.height = heightPx;
            params.setMarginEnd(Math.round(
                    16f * parent.getResources().getDisplayMetrics().density));
            binding.getRoot().setLayoutParams(params);
        }
        return new RestaurantViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull RestaurantViewHolder holder, int position) {
        holder.bind(restaurants.get(position));
    }

    @Override
    public int getItemCount() {
        return restaurants.size();
    }

    class RestaurantViewHolder extends RecyclerView.ViewHolder {
        private final ItemRestaurantBinding binding;

        RestaurantViewHolder(ItemRestaurantBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Restaurant restaurant) {
            binding.tvRestaurantName.setText(valueOrFallback(restaurant.getName(), itemView.getContext().getString(R.string.restaurant_name_missing)));
            binding.tvRestaurantAddress.setText(valueOrFallback(restaurant.getAddress(), itemView.getContext().getString(R.string.restaurant_address_placeholder)));
            binding.tvRestaurantCategory.setText(valueOrFallback(
                    restaurant.getCategory(), itemView.getContext().getString(R.string.restaurant_category_other)));
            binding.tvRestaurantPriceRange.setText(valueOrFallback(restaurant.getPriceRange(), itemView.getContext().getString(R.string.restaurant_price_missing)));
            boolean hasReviews = restaurant.getReviewCount() > 0;
            // Rating badge luôn visible để layout không thay đổi khi review xuất hiện
            binding.layoutRatingBadge.setVisibility(android.view.View.VISIBLE);
            binding.tvRestaurantRating.setText(hasReviews
                    ? String.format(Locale.getDefault(), "%.1f", restaurant.getRating()) : "Mới");
            binding.ivRatingIcon.setVisibility(hasReviews
                    ? android.view.View.VISIBLE : android.view.View.GONE);
            binding.tvRestaurantReviewCount.setText(hasReviews
                    ? formatReviewCount(restaurant.getReviewCount())
                    : itemView.getContext().getString(R.string.restaurant_no_reviews));

            int fallback = PlaceVisuals.restaurantFallback(restaurant);
            Glide.with(binding.ivRestaurantThumbnail)
                    .load(CloudinaryImageUtils.cardUrl(restaurant.getImageUrl()))
                    .placeholder(fallback)
                    .error(fallback)
                    .thumbnail(0.25f)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .skipMemoryCache(false)
                    .centerCrop()
                    .into(binding.ivRestaurantThumbnail);

            binding.cardRestaurant.setOnClickListener(v -> listener.onRestaurantClick(restaurant));
            boolean favorite = favoriteRestaurantIds.contains(restaurant.getId());
            binding.btnRestaurantFavorite.setIconResource(
                    favorite ? R.drawable.ic_favorite : R.drawable.ic_favorite_border);
            binding.btnRestaurantFavorite.setIconTintResource(
                    favorite ? R.color.secondary : R.color.on_surface_variant);
            binding.btnRestaurantFavorite.setContentDescription(binding.getRoot().getContext().getString(
                    favorite ? R.string.home_remove_favorite : R.string.home_add_favorite));
            binding.btnRestaurantFavorite.setVisibility(favoriteListener == null
                    ? android.view.View.GONE : android.view.View.VISIBLE);
            binding.btnRestaurantFavorite.setOnClickListener(v -> {
                if (favoriteListener == null) return;
                boolean next = !favoriteRestaurantIds.contains(restaurant.getId());
                setFavoriteState(restaurant.getId(), next);
                favoriteListener.onFavoriteClick(restaurant, next);
            });
        }
    }

    private static String valueOrFallback(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value;
    }

    private static String formatReviewCount(long count) {
        if (count >= 1000) return String.format(Locale.getDefault(), "%.1fK đánh giá", count / 1000d);
        return String.format(Locale.getDefault(), "%d đánh giá", count);
    }
}
