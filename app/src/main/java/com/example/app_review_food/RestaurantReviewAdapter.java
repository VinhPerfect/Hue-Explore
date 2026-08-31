package com.example.app_review_food;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.app_review_food.databinding.ItemReviewBinding;
import com.example.app_review_food.model.Review;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class RestaurantReviewAdapter
        extends RecyclerView.Adapter<RestaurantReviewAdapter.Holder> {
    private final List<Review> reviews = new ArrayList<>();
    private final ReviewImageAdapter.OnImageClickListener imageClickListener;
    private final OnReportClickListener reportClickListener;
    private final Map<String, Profile> users = new HashMap<>();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    private static class Profile {
        String name;
        String avatar;
        Profile(String n, String a) { name = n; avatar = a; }
    }

    public interface OnReportClickListener { void onReportClick(Review review); }

    public RestaurantReviewAdapter(ReviewImageAdapter.OnImageClickListener imageClickListener,
                                   OnReportClickListener reportClickListener) {
        this.imageClickListener = imageClickListener;
        this.reportClickListener = reportClickListener;
    }

    public void submitList(List<Review> items) {
        reviews.clear();
        if (items != null) reviews.addAll(items);
        notifyDataSetChanged();
    }

    @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemReviewBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(reviews.get(position));
    }

    @Override public int getItemCount() { return reviews.size(); }

    final class Holder extends RecyclerView.ViewHolder {
        private final ItemReviewBinding binding;
        private final ReviewImageAdapter imageAdapter = new ReviewImageAdapter(imageClickListener);

        Holder(ItemReviewBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            binding.rvReviewImages.setAdapter(imageAdapter);
        }

        void bind(Review review) {
            String userId = review.getUserId();
            if (userId != null && !users.containsKey(userId)) {
                users.put(userId, null); // mark as pending
                db.collection("users").document(userId).get().addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        users.put(userId, new Profile(doc.getString("displayName"), doc.getString("avatarUrl")));
                        int pos = getAdapterPosition();
                        if (pos != RecyclerView.NO_POSITION) notifyItemChanged(pos);
                    }
                });
            }

            Profile p = userId != null ? users.get(userId) : null;
            String name = p != null && p.name != null && !p.name.trim().isEmpty() 
                    ? p.name : itemView.getContext().getString(R.string.review_member_name);
                    
            binding.tvReviewerName.setText(name);
            binding.tvReviewContent.setText(review.getContent() == null ? "" : review.getContent());
            binding.ratingBarReview.setRating((float) review.getRating());
            binding.tvReviewDate.setText(review.getCreatedAt() == null ? ""
                    : DateFormat.getDateInstance(DateFormat.MEDIUM)
                    .format(review.getCreatedAt().toDate()));
            Glide.with(binding.ivReviewerAvatar).load(p != null ? p.avatar : null)
                    .placeholder(R.drawable.ic_person_placeholder)
                    .error(R.drawable.ic_person_placeholder)
                    .circleCrop().into(binding.ivReviewerAvatar);
            imageAdapter.submitList(review.getImageUrls());
            binding.rvReviewImages.setVisibility(
                    review.getImageUrls().isEmpty() ? View.GONE : View.VISIBLE);
            binding.btnReportReview.setVisibility(View.VISIBLE);
            binding.btnReportReview.setOnClickListener(v -> reportClickListener.onReportClick(review));
        }
    }
}
