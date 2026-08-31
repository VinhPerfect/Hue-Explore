package com.example.app_review_food;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.app_review_food.databinding.ItemMenuItemBinding;
import com.example.app_review_food.image.CloudinaryImageUtils;
import com.example.app_review_food.model.RestaurantMenuItem;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MenuItemAdapter extends RecyclerView.Adapter<MenuItemAdapter.Holder> {
    private final List<RestaurantMenuItem> items = new ArrayList<>();
    public void submitList(List<RestaurantMenuItem> values) { items.clear(); items.addAll(values); notifyDataSetChanged(); }
    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemMenuItemBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }
    @Override public void onBindViewHolder(@NonNull Holder holder, int position) { holder.bind(items.get(position)); }
    @Override public int getItemCount() { return items.size(); }

    static class Holder extends RecyclerView.ViewHolder {
        private final ItemMenuItemBinding binding;
        Holder(ItemMenuItemBinding binding) { super(binding.getRoot()); this.binding = binding; }
        void bind(RestaurantMenuItem item) {
            binding.tvMenuItemName.setText(item.getName());
            binding.tvMenuItemCategory.setText(item.getCategory());
            String description = item.getDescription() == null ? "" : item.getDescription().trim();
            binding.tvMenuItemDescription.setText(description);
            // Dùng INVISIBLE (không GONE) để giữ chiều cao card đồng đều
            binding.tvMenuItemDescription.setVisibility(description.isEmpty()
                    ? android.view.View.INVISIBLE : android.view.View.VISIBLE);
            NumberFormat currency = NumberFormat.getNumberInstance(new Locale("vi", "VN"));
            binding.tvMenuItemPrice.setText(item.getPrice() == null
                    ? itemView.getContext().getString(R.string.menu_item_contact)
                    : itemView.getContext().getString(
                            R.string.menu_item_price, currency.format(item.getPrice())));
            binding.tvMenuItemUnavailable.setVisibility(item.isAvailable() ? android.view.View.GONE : android.view.View.VISIBLE);
            int fallback = PlaceVisuals.itemFallback(item);
            Glide.with(binding.ivMenuItem).load(CloudinaryImageUtils.cardUrl(item.getImageUrl())).placeholder(fallback)
                    .error(fallback).thumbnail(0.25f).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .skipMemoryCache(false).centerCrop().into(binding.ivMenuItem);
        }
    }
}
