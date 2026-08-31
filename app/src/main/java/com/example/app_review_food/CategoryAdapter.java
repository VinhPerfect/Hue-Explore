package com.example.app_review_food;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.app_review_food.image.CloudinaryImageUtils;
import com.example.app_review_food.databinding.ItemCategoryBinding;
import com.example.app_review_food.model.Category;

import java.util.ArrayList;
import java.util.List;

public class CategoryAdapter extends RecyclerView.Adapter<CategoryAdapter.Holder> {
    public interface Listener { void onCategoryClick(Category category); }
    private final List<Category> categories = new ArrayList<>();
    private final Listener listener;
    private String selectedId;

    public CategoryAdapter(Listener listener) { this.listener = listener; }

    public void submitList(List<Category> values) {
        categories.clear(); categories.addAll(values); notifyDataSetChanged();
    }

    public void clearSelection() { selectedId = null; notifyDataSetChanged(); }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemCategoryBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }
    @Override public void onBindViewHolder(@NonNull Holder holder, int position) { holder.bind(categories.get(position)); }
    @Override public int getItemCount() { return categories.size(); }

    class Holder extends RecyclerView.ViewHolder {
        private final ItemCategoryBinding binding;
        Holder(ItemCategoryBinding binding) { super(binding.getRoot()); this.binding = binding; }
        void bind(Category category) {
            binding.tvCategoryLabel.setText(category.getName());
            boolean selected = category.getId() != null && category.getId().equals(selectedId);
            binding.frameCategoryIcon.setCardBackgroundColor(binding.getRoot().getContext().getColor(
                    selected ? R.color.primary_fixed : R.color.surface_container_low));
            binding.frameCategoryIcon.setStrokeColor(binding.getRoot().getContext().getColor(
                    selected ? R.color.primary : R.color.surface_container_low));
            binding.frameCategoryIcon.setStrokeWidth(selected
                    ? Math.round(2f * binding.getRoot().getResources().getDisplayMetrics().density) : 0);
            binding.tvCategoryLabel.setTextColor(binding.getRoot().getContext().getColor(
                    selected ? R.color.primary : R.color.on_surface_variant));
            int fallback = PlaceVisuals.categoryFallback(category);
            String imageUrl = category.getImageUrl();
            if (imageUrl == null || imageUrl.trim().isEmpty()) imageUrl = category.getIconUrl();
            int radius = Math.round(12f * binding.getRoot().getResources().getDisplayMetrics().density);
            Glide.with(binding.ivCategoryIcon).load(CloudinaryImageUtils.thumbnailUrl(imageUrl))
                    .placeholder(fallback).error(fallback)
                    .thumbnail(0.25f).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .skipMemoryCache(false)
                    .transform(new com.bumptech.glide.load.resource.bitmap.CenterCrop(),
                            new com.bumptech.glide.load.resource.bitmap.RoundedCorners(radius))
                    .into(binding.ivCategoryIcon);
            binding.getRoot().setOnClickListener(v -> {
                selectedId = category.getId(); notifyDataSetChanged(); listener.onCategoryClick(category);
            });
        }
    }
}
