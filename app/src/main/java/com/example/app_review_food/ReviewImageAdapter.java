package com.example.app_review_food;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.app_review_food.databinding.ItemReviewImageBinding;
import com.example.app_review_food.image.CloudinaryImageUtils;

import java.util.ArrayList;
import java.util.List;

public final class ReviewImageAdapter extends RecyclerView.Adapter<ReviewImageAdapter.Holder> {
    private final List<String> urls = new ArrayList<>();
    private final OnImageClickListener clickListener;

    public ReviewImageAdapter(OnImageClickListener clickListener) {
        this.clickListener = clickListener;
    }

    public void submitList(List<String> imageUrls) {
        urls.clear();
        if (imageUrls != null) urls.addAll(imageUrls);
        notifyDataSetChanged();
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemReviewImageBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(urls.get(position), position);
    }

    @Override public int getItemCount() { return urls.size(); }

    final class Holder extends RecyclerView.ViewHolder {
        private final ItemReviewImageBinding binding;
        Holder(ItemReviewImageBinding binding) { super(binding.getRoot()); this.binding = binding; }
        void bind(String url, int position) {
            Glide.with(binding.ivReviewThumbnail).load(CloudinaryImageUtils.cardUrl(url))
                    .placeholder(R.drawable.ic_food_placeholder)
                    .error(R.drawable.ic_food_placeholder)
                    .thumbnail(0.25f)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .skipMemoryCache(false)
                    .centerCrop().into(binding.ivReviewThumbnail);
            binding.getRoot().setOnClickListener(v -> clickListener.onImageClick(position, urls));
        }
    }

    public interface OnImageClickListener {
        void onImageClick(int position, List<String> urls);
    }
}
