package com.example.app_review_food;

import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.app_review_food.databinding.ItemRestaurantGalleryImageBinding;
import com.example.app_review_food.image.CloudinaryImageUtils;

import java.util.ArrayList;
import java.util.List;

public final class RestaurantGalleryAdapter
        extends RecyclerView.Adapter<RestaurantGalleryAdapter.Holder> {
    private final List<String> urls = new ArrayList<>();
    private final OnImageClickListener clickListener;
    private final boolean fitCenter;
    private int fallbackDrawable = R.drawable.ic_food_placeholder;

    public RestaurantGalleryAdapter(OnImageClickListener clickListener) {
        this(clickListener, false);
    }

    public RestaurantGalleryAdapter(OnImageClickListener clickListener, boolean fitCenter) {
        this.clickListener = clickListener;
        this.fitCenter = fitCenter;
    }

    public void submitList(List<String> imageUrls) {
        urls.clear();
        if (imageUrls != null) urls.addAll(imageUrls);
        notifyDataSetChanged();
    }

    public void setFallbackDrawable(int drawableResId) {
        fallbackDrawable = drawableResId;
    }

    @NonNull @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemRestaurantGalleryImageBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(urls.get(position), position);
    }

    @Override public int getItemCount() { return urls.size(); }

    final class Holder extends RecyclerView.ViewHolder {
        private final ItemRestaurantGalleryImageBinding binding;

        Holder(ItemRestaurantGalleryImageBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(String url, int position) {
            binding.ivGalleryImage.setScaleType(fitCenter
                    ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
            com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> request =
                    Glide.with(binding.ivGalleryImage).load(CloudinaryImageUtils.detailUrl(url))
                            .placeholder(fallbackDrawable)
                            .error(fallbackDrawable)
                            .thumbnail(0.25f)
                            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                            .skipMemoryCache(false);
            if (fitCenter) request.fitCenter(); else request.centerCrop();
            request.into(binding.ivGalleryImage);
            binding.getRoot().setOnClickListener(v -> {
                if (clickListener != null) clickListener.onImageClick(position);
            });
        }
    }

    public interface OnImageClickListener {
        void onImageClick(int position);
    }
}
