package com.example.app_review_food;

import android.net.Uri;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.app_review_food.databinding.ItemPhotoAttachmentBinding;

import java.util.ArrayList;
import java.util.List;

public final class PhotoAttachmentAdapter
        extends RecyclerView.Adapter<PhotoAttachmentAdapter.Holder> {
    private final List<Uri> images = new ArrayList<>();
    private final OnRemoveListener removeListener;

    public PhotoAttachmentAdapter(OnRemoveListener removeListener) {
        this.removeListener = removeListener;
    }

    public void submitList(List<Uri> uris) {
        images.clear();
        if (uris != null) images.addAll(uris);
        notifyDataSetChanged();
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemPhotoAttachmentBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(images.get(position));
    }

    @Override public int getItemCount() { return images.size(); }

    final class Holder extends RecyclerView.ViewHolder {
        private final ItemPhotoAttachmentBinding binding;

        Holder(ItemPhotoAttachmentBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Uri uri) {
            Glide.with(binding.ivAttachedPhoto).load(uri)
                    .placeholder(R.drawable.ic_food_placeholder)
                    .error(R.drawable.ic_food_placeholder)
                    .centerCrop().into(binding.ivAttachedPhoto);
            binding.btnRemovePhoto.setOnClickListener(v -> {
                int position = getBindingAdapterPosition();
                if (position != RecyclerView.NO_POSITION) removeListener.onRemove(position);
            });
        }
    }

    public interface OnRemoveListener { void onRemove(int position); }
}
