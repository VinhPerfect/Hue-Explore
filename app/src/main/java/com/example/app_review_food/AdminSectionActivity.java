package com.example.app_review_food;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.app_review_food.databinding.ActivityAdminManagementBinding;
import com.example.app_review_food.databinding.ItemAdminSectionBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.List;

/** Shared navigation menu for Food and Entertainment administration. */
public final class AdminSectionActivity extends HueFoodActivity {
    public static final String TYPE_FOOD = "food";
    public static final String TYPE_ENTERTAINMENT = "entertainment";
    private static final String EXTRA_TYPE = "admin_section_type";

    private ActivityAdminManagementBinding binding;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final List<Entry> entries = new ArrayList<>();
    private String type;

    public static Intent intent(Context context, String type) {
        return new Intent(context, AdminSectionActivity.class).putExtra(EXTRA_TYPE, type);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        type = getIntent().getStringExtra(EXTRA_TYPE);
        if (!TYPE_FOOD.equals(type) && !TYPE_ENTERTAINMENT.equals(type)) {
            finish();
            return;
        }
        binding = ActivityAdminManagementBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.getRoot().setVisibility(View.INVISIBLE);
        binding.toolbarAdminManagement.setTitle(TYPE_FOOD.equals(type)
                ? R.string.admin_food_group : R.string.admin_entertainment_group);
        binding.toolbarAdminManagement.setNavigationOnClickListener(view -> finish());
        binding.scrollAdminFilter.setVisibility(View.GONE);
        binding.btnAdminAdd.setVisibility(View.GONE);
        binding.tvAdminManagementEmpty.setVisibility(View.GONE);
        binding.rvAdminManagement.setLayoutManager(new GridLayoutManager(this, 2));
        binding.rvAdminManagement.setAdapter(new SectionAdapter());
        buildEntries();
        verifyAdmin();
    }

    private void buildEntries() {
        entries.clear();
        if (TYPE_FOOD.equals(type)) {
            entries.add(new Entry(R.string.admin_manage_restaurants, R.string.admin_manage_restaurants_desc,
                    R.drawable.ic_ramen_dining, AdminManagementActivity.RESTAURANTS));
            entries.add(new Entry(R.string.admin_food_categories, R.string.admin_food_categories_desc,
                    R.drawable.ic_menu, AdminManagementActivity.CATEGORIES));
            entries.add(new Entry(R.string.admin_manage_items, R.string.admin_manage_items_desc,
                    R.drawable.ic_menu, AdminManagementActivity.ITEMS));
            entries.add(new Entry(R.string.admin_manage_videos, R.string.admin_manage_videos_desc,
                    R.drawable.ic_play_arrow, AdminManagementActivity.VIDEOS));
            entries.add(new Entry(R.string.admin_manage_food_featured, R.string.admin_food_featured_desc,
                    R.drawable.ic_star_filled, AdminManagementActivity.FOOD_FEATURED));
            entries.add(new Entry(R.string.admin_food_reviews_title, R.string.admin_food_reviews_desc,
                    R.drawable.ic_star_filled, "reviews:food"));
        } else {
            entries.add(new Entry(R.string.admin_manage_entertainments, R.string.admin_entertainments_desc,
                    R.drawable.ic_amusement, AdminManagementActivity.ENTERTAINMENTS));
            entries.add(new Entry(R.string.admin_manage_entertainment_categories, R.string.admin_entertainment_categories_desc,
                    R.drawable.ic_menu, AdminManagementActivity.ENTERTAINMENT_CATEGORIES));
            entries.add(new Entry(R.string.admin_manage_entertainment_services, R.string.admin_entertainment_services_desc,
                    R.drawable.ic_sport, AdminManagementActivity.ENTERTAINMENT_SERVICES));
            entries.add(new Entry(R.string.admin_manage_entertainment_videos, R.string.admin_entertainment_videos_desc,
                    R.drawable.ic_play_arrow, AdminManagementActivity.ENTERTAINMENT_VIDEOS));
            entries.add(new Entry(R.string.admin_manage_entertainment_featured, R.string.admin_entertainment_featured_desc,
                    R.drawable.ic_star_filled, AdminManagementActivity.ENTERTAINMENT_FEATURED));
            entries.add(new Entry(R.string.admin_entertainment_reviews_title, R.string.admin_entertainment_reviews_desc,
                    R.drawable.ic_star_filled, "reviews:entertainment"));
        }
    }

    private void verifyAdmin() {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) {
            finish();
            return;
        }
        db.collection("users").document(uid).get().addOnSuccessListener(document -> {
            if (!document.exists() || !"admin".equals(document.getString("role"))
                    || "disabled".equals(document.getString("accountStatus"))) {
                finish();
                return;
            }
            binding.progressAdminManagement.setVisibility(View.GONE);
            binding.getRoot().setVisibility(View.VISIBLE);
            binding.rvAdminManagement.getAdapter().notifyDataSetChanged();
        }).addOnFailureListener(error -> finish());
    }

    private void open(Entry entry) {
        if (entry.destination.startsWith("reviews:")) {
            Intent intent = new Intent(this, AdminReviewsActivity.class);
            intent.putExtra(AdminReviewsActivity.EXTRA_PLACE_FILTER,
                    entry.destination.substring("reviews:".length()));
            startActivity(intent);
            return;
        }
        Intent intent = new Intent(this, AdminManagementActivity.class);
        intent.putExtra(AdminManagementActivity.EXTRA_MODE, entry.destination);
        startActivity(intent);
    }

    private static final class Entry {
        final int titleRes, subtitleRes, iconRes;
        final String destination;
        Entry(int titleRes, int subtitleRes, int iconRes, String destination) {
            this.titleRes = titleRes;
            this.subtitleRes = subtitleRes;
            this.iconRes = iconRes;
            this.destination = destination;
        }
    }

    private final class SectionAdapter extends RecyclerView.Adapter<SectionAdapter.Holder> {
        @NonNull @Override public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(ItemAdminSectionBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }
        @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
            holder.bind(entries.get(position));
        }
        @Override public int getItemCount() { return entries.size(); }

        final class Holder extends RecyclerView.ViewHolder {
            final ItemAdminSectionBinding item;
            Holder(ItemAdminSectionBinding item) { super(item.getRoot()); this.item = item; }
            void bind(Entry entry) {
                item.ivAdminSectionIcon.setImageResource(entry.iconRes);
                item.tvAdminSectionTitle.setText(entry.titleRes);
                item.tvAdminSectionSubtitle.setText(entry.subtitleRes);
                item.getRoot().setOnClickListener(view -> open(entry));
            }
        }
    }
}
