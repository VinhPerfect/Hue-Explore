package com.example.app_review_food;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.app_review_food.image.CloudinaryImageUtils;
import com.example.app_review_food.databinding.ItemRestaurantVideoBinding;
import com.example.app_review_food.model.RestaurantVideo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RestaurantVideoAdapter
        extends RecyclerView.Adapter<RestaurantVideoAdapter.VideoHolder> {

    public interface Listener {
        void onVideoClick(RestaurantVideo video);
    }

    private final List<RestaurantVideo> videos = new ArrayList<>();
    private final Listener listener;
    private final boolean fullWidth;

    public RestaurantVideoAdapter(Listener listener) {
        this(listener, false);
    }

    public RestaurantVideoAdapter(Listener listener, boolean fullWidth) {
        this.listener = listener;
        this.fullWidth = fullWidth;
    }

    public void submitList(List<RestaurantVideo> values) {
        videos.clear();
        videos.addAll(values);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VideoHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemRestaurantVideoBinding binding = ItemRestaurantVideoBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        if (fullWidth) {
            int horizontalPadding = dp(parent, 32);
            int thumbnailHeight = Math.round(
                    (parent.getResources().getDisplayMetrics().widthPixels - horizontalPadding)
                            * 9f / 16f);
            ViewGroup.MarginLayoutParams cardParams =
                    (ViewGroup.MarginLayoutParams) binding.getRoot().getLayoutParams();
            cardParams.width = ViewGroup.LayoutParams.MATCH_PARENT;
            cardParams.height = thumbnailHeight + dp(parent, 104);
            cardParams.setMarginEnd(0);
            cardParams.bottomMargin = dp(parent, 16);
            binding.getRoot().setLayoutParams(cardParams);
            binding.layoutVideoThumbnail.getLayoutParams().height = thumbnailHeight;
        }
        return new VideoHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull VideoHolder holder, int position) {
        holder.bind(videos.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return videos.size();
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }

    static final class VideoHolder extends RecyclerView.ViewHolder {
        private final ItemRestaurantVideoBinding binding;

        VideoHolder(ItemRestaurantVideoBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(RestaurantVideo video, Listener listener) {
            String source = displaySource(video.getSource());
            String title = nonEmpty(video.getTitle(),
                    itemView.getContext().getString(R.string.video_review_untitled));
            String creator = video.getCreatorName();

            binding.tvVideoTitle.setText(title);
            binding.tvVideoSource.setText(source);
            binding.tvVideoCreator.setVisibility(isBlank(creator) ? View.GONE : View.VISIBLE);
            if (!isBlank(creator)) {
                binding.tvVideoCreator.setText(itemView.getContext().getString(
                        R.string.video_review_creator, creator.trim()));
            }
            binding.getRoot().setContentDescription(itemView.getContext().getString(
                    R.string.video_review_open_description, title, source));
            binding.getRoot().setOnClickListener(view -> listener.onVideoClick(video));

            Glide.with(binding.ivVideoThumbnail)
                    .load(CloudinaryImageUtils.cardUrl(video.getThumbnailUrl()))
                    .placeholder(R.drawable.ic_food_placeholder)
                    .error(R.drawable.ic_food_placeholder)
                    .thumbnail(0.25f)
                    .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                    .skipMemoryCache(false)
                    .centerCrop()
                    .into(binding.ivVideoThumbnail);
        }

        private String displaySource(String source) {
            int label;
            if (isBlank(source)) {
                label = R.string.video_source_other;
                return itemView.getContext().getString(label);
            }
            switch (source.trim().toLowerCase(Locale.ROOT)) {
                case "tiktok": label = R.string.video_source_tiktok; break;
                case "youtube": label = R.string.video_source_youtube; break;
                case "facebook": label = R.string.video_source_facebook; break;
                default: label = R.string.video_source_other; break;
            }
            return itemView.getContext().getString(label);
        }

        private static boolean isBlank(String value) {
            return value == null || value.trim().isEmpty();
        }

        private static String nonEmpty(String value, String fallback) {
            return isBlank(value) ? fallback : value.trim();
        }
    }
}
