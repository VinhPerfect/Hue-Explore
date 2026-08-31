package com.example.app_review_food;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import com.bumptech.glide.Glide;
import com.example.app_review_food.auth.LoginActivity;
import com.example.app_review_food.auth.ChangePasswordActivity;
import com.example.app_review_food.databinding.ActivityProfileBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

public class ProfileActivity extends HueFoodActivity {
    private static final String TAG = "ProfileActivity";
    private ActivityProfileBinding binding;
    private final FirebaseAuth auth = FirebaseAuth.getInstance();
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final FavoriteCountObserver favoriteCountObserver = new FavoriteCountObserver(db);
    private boolean syncingBottomNavigation;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProfileBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        protectScrollableContentFromBottomNavigation(
                binding.profileScroll, binding.bottomNavView);
        setupClickListeners();
        setupStatLabels();
        setupNavigation();
    }

    @Override protected void onStart() {
        super.onStart();
        loadUserProfile();
        loadUserStats();
    }

    @Override protected void onResume() {
        super.onResume();
        if (binding.bottomNavView.getSelectedItemId() != R.id.navProfile) {
            syncingBottomNavigation = true;
            binding.bottomNavView.setSelectedItemId(R.id.navProfile);
            syncingBottomNavigation = false;
        }
    }

    @Override protected void onStop() {
        favoriteCountObserver.stop();
        super.onStop();
    }

    private FirebaseUser currentUserOrRedirect() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) openLoginAndClearTask();
        return user;
    }

    private void loadUserProfile() {
        FirebaseUser user = currentUserOrRedirect();
        if (user == null) return;
        setLoading(true);
        db.collection("users").document(user.getUid()).get()
                .addOnSuccessListener(document -> {
                    setLoading(false);
                    if (!document.exists()) {
                        Log.e(TAG, "Không tồn tại users/" + user.getUid());
                        Toast.makeText(this, R.string.profile_missing, Toast.LENGTH_LONG).show();
                        return;
                    }
                    if ("admin".equals(document.getString("role"))) {
                        openAdminAndClearTask();
                        return;
                    }
                    String name = document.getString("displayName");
                    String email = document.getString("email");
                    String avatarUrl = document.getString("avatarUrl");
                    binding.tvProfileName.setText(nonEmpty(name, getString(R.string.profile_default_name)));
                    binding.tvProfileEmail.setText(nonEmpty(email, nonEmpty(user.getEmail(), "")));
                    Glide.with(this).load(avatarUrl).placeholder(R.drawable.ic_person_placeholder)
                            .error(R.drawable.ic_person_placeholder).circleCrop().into(binding.ivProfileAvatar);
                    binding.contentProfile.setVisibility(View.VISIBLE);
                })
                .addOnFailureListener(error -> {
                    setLoading(false);
                    Toast.makeText(this, R.string.profile_load_error, Toast.LENGTH_LONG).show();
                });
    }

    private void loadUserStats() {
        FirebaseUser user = currentUserOrRedirect();
        if (user == null) return;
        String uid = user.getUid();
        db.collection("reviews").whereEqualTo("userId", uid).get()
                .addOnSuccessListener(snapshot -> {
                    binding.statReviews.tvStatValue.setText(String.valueOf(snapshot.size()));
                    long likes = 0;
                    for (DocumentSnapshot document : snapshot.getDocuments()) {
                        Long value = document.getLong("likeCount");
                        if (value != null) likes += value;
                    }
                    binding.statLikes.tvStatValue.setText(String.valueOf(likes));
                })
                .addOnFailureListener(error -> showStatsUnavailable());
        favoriteCountObserver.start(uid, new FavoriteCountObserver.Listener() {
            @Override public void onCountChanged(int count) {
                FirebaseUser currentUser = auth.getCurrentUser();
                if (currentUser != null && uid.equals(currentUser.getUid())) {
                    binding.statFavorites.tvStatValue.setText(String.valueOf(count));
                }
            }

            @Override public void onError(Exception error) {
                Log.e(TAG, "Không thể cập nhật tổng favorite", error);
                showStatsUnavailable();
            }
        });
    }

    private void setupStatLabels() {
        binding.statReviews.tvStatLabel.setText(R.string.profile_stat_reviews);
        binding.statFavorites.tvStatLabel.setText(R.string.profile_stat_favorites);
        binding.statLikes.tvStatLabel.setText(R.string.profile_stat_likes);
        binding.statReviews.ivStatIcon.setImageResource(R.drawable.ic_star_filled);
        binding.statFavorites.ivStatIcon.setImageResource(R.drawable.ic_favorite);
        binding.statLikes.ivStatIcon.setImageResource(R.drawable.ic_favorite_border);
        binding.statReviews.ivStatIcon.setColorFilter(getColor(R.color.primary));
        binding.statFavorites.ivStatIcon.setColorFilter(getColor(R.color.secondary));
        binding.statLikes.ivStatIcon.setColorFilter(getColor(R.color.primary));
    }

    private void setupClickListeners() {
        binding.btnEditProfile.setOnClickListener(v -> openEditProfile());
        binding.btnMenuEdit.setOnClickListener(v -> openEditProfile());
        binding.btnMenuFavorites.setOnClickListener(v -> openFavorites());
        binding.btnMenuEntertainmentFavorites.setOnClickListener(v -> {
            Intent intent = new Intent(this, FavoritesActivity.class);
            intent.putExtra(FavoritesActivity.EXTRA_INITIAL_TYPE, "entertainment");
            startActivity(intent);
        });
        binding.btnMenuReviews.setOnClickListener(v -> openMyReviews());
        binding.btnMenuPassword.setOnClickListener(v -> openPasswordChange());
        binding.btnMenuSettings.setOnClickListener(v -> showSettings());
        binding.btnMenuHelp.setOnClickListener(v -> showHelp());
        binding.btnLogout.setOnClickListener(v -> confirmLogout());
    }

    private void setupNavigation() {
        binding.toolbarProfile.setNavigationContentDescription(R.string.profile_menu_hint);
        binding.toolbarProfile.setNavigationOnClickListener(v ->
                NavigationDrawerOverlay.show(this, R.id.drawerProfile));
        binding.bottomNavView.setSelectedItemId(R.id.navProfile);
        binding.bottomNavView.setOnItemSelectedListener(item -> {
            if (syncingBottomNavigation) return true;
            int id = item.getItemId();
            if (id == R.id.navProfile) return true;
            if (id == R.id.navFavorite) {
                openFavorites();
                return true;
            }
            if (id == R.id.navExplore) {
                startActivity(new Intent(this, ExploreActivity.class));
                return true;
            }
            if (id == R.id.navHome) {
                Intent intent = new Intent(this, HomeActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                finish();
                return true;
            }
            return false;
        });
    }

    private void openEditProfile() { startActivity(new Intent(this, EditProfileActivity.class)); }
    private void openFavorites() { startActivity(new Intent(this, FavoritesActivity.class)); }
    private void openMyReviews() { startActivity(new Intent(this, MyReviewsActivity.class)); }

    private void openPasswordChange() {
        if (currentUserOrRedirect() != null) startActivity(new Intent(this, ChangePasswordActivity.class));
    }

    private void showSettings() { startActivity(new Intent(this, SettingsActivity.class)); }

    private void showHelp() { startActivity(new Intent(this, AboutActivity.class)); }

    private void confirmLogout() {
        UiDialogs.showDestructive(this, R.string.profile_logout, R.string.profile_logout_confirm,
                R.string.profile_logout, this::logoutUser);
    }

    private void logoutUser() { auth.signOut(); openLoginAndClearTask(); }
    private void openLoginAndClearTask() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent); finish();
    }
    private void openAdminAndClearTask() {
        Intent intent = new Intent(this, AdminActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent); finish();
    }
    private void setLoading(boolean loading) { binding.progressProfile.setVisibility(loading ? View.VISIBLE : View.GONE); }
    private void showStatsUnavailable() { Toast.makeText(this, R.string.profile_stats_error, Toast.LENGTH_SHORT).show(); }
    private static String nonEmpty(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value;
    }
}
