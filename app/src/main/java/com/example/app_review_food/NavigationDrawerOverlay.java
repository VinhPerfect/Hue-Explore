package com.example.app_review_food;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import androidx.core.view.WindowCompat;

import com.bumptech.glide.Glide;
import com.example.app_review_food.auth.LoginActivity;
import com.google.android.material.chip.Chip;
import com.google.android.material.navigation.NavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

public final class NavigationDrawerOverlay {
    private NavigationDrawerOverlay() { }

    public static void show(Activity activity, int selectedItemId) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_navigation_drawer);
        dialog.setCanceledOnTouchOutside(true);

        Window window = dialog.getWindow();
        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setGravity(Gravity.START);
            window.setDimAmount(0.42f);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setLayout(dp(activity, 320), WindowManager.LayoutParams.MATCH_PARENT);
        }

        NavigationView navigation = dialog.findViewById(R.id.navigationView);
        HueFoodActivity.applySafeInsets(navigation);
        navigation.setCheckedItem(selectedItemId);
        loadHeader(activity, navigation);
        navigation.setNavigationItemSelectedListener(item -> {
            int itemId = item.getItemId();
            item.setChecked(true);
            dialog.dismiss();
            if (itemId == selectedItemId) return true;
            navigate(activity, itemId);
            return true;
        });
        dialog.setOnShowListener(unused -> {
            Window activeWindow = dialog.getWindow();
            if (activeWindow != null) activeWindow.setLayout(dp(activity, 320), WindowManager.LayoutParams.MATCH_PARENT);
        });
        dialog.show();
    }

    private static void loadHeader(Activity activity, NavigationView navigation) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            View header = navigation.getHeaderView(0);
            ((android.widget.TextView) header.findViewById(R.id.tvDrawerName))
                    .setText(R.string.guest_name);
            ((android.widget.TextView) header.findViewById(R.id.tvDrawerEmail))
                    .setText(R.string.guest_browse_subtitle);
            ((Chip) header.findViewById(R.id.chipDrawerRole)).setText(R.string.guest_role);
            navigation.getMenu().findItem(R.id.drawerLogout).setTitle(R.string.login_action);
            return;
        }
        FirebaseFirestore.getInstance().collection("users").document(user.getUid()).get()
                .addOnSuccessListener(document -> {
                    if (activity.isFinishing() || activity.isDestroyed() || !document.exists()) return;
                    View header = navigation.getHeaderView(0);
                    android.widget.ImageView avatar = header.findViewById(R.id.ivDrawerAvatar);
                    android.widget.TextView name = header.findViewById(R.id.tvDrawerName);
                    android.widget.TextView email = header.findViewById(R.id.tvDrawerEmail);
                    Chip role = header.findViewById(R.id.chipDrawerRole);
                    String displayName = document.getString("displayName");
                    String profileEmail = document.getString("email");
                    String userName = user.getDisplayName();
                    name.setText(nonEmpty(displayName, nonEmpty(userName, activity.getString(R.string.profile_default_name))));
                    email.setText(nonEmpty(profileEmail, nonEmpty(user.getEmail(), "")));
                    role.setText("admin".equals(document.getString("role")) ? R.string.drawer_admin : R.string.profile_member);
                    Glide.with(activity).load(document.getString("avatarUrl"))
                            .placeholder(R.drawable.ic_person_placeholder).error(R.drawable.ic_person_placeholder)
                            .circleCrop().into(avatar);
                });
    }

    private static void navigate(Activity activity, int itemId) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (itemId == R.id.drawerLogout) {
            if (user == null) {
                requestAuthentication(activity);
                return;
            }
            UiDialogs.showDestructive(activity, R.string.profile_logout, R.string.drawer_logout_confirm,
                    R.string.profile_logout, () -> {
                        FirebaseAuth.getInstance().signOut();
                        Intent intent = new Intent(activity, LoginActivity.class);
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        activity.startActivity(intent); activity.finish();
                    });
            return;
        }
        Class<?> destination = null;
        if (itemId == R.id.drawerHome) destination = HomeActivity.class;
        else if (itemId == R.id.drawerExplore) destination = ExploreActivity.class;
        else if (itemId == R.id.drawerFavorites) destination = FavoritesActivity.class;
        else if (itemId == R.id.drawerHistory) destination = ViewHistoryActivity.class;
        else if (itemId == R.id.drawerReviews) destination = MyReviewsActivity.class;
        else if (itemId == R.id.drawerProfile) destination = ProfileActivity.class;
        else if (itemId == R.id.drawerSettings) destination = SettingsActivity.class;
        else if (itemId == R.id.drawerAbout) destination = AboutActivity.class;
        if (destination == null) return;
        if (user == null && (itemId == R.id.drawerFavorites
                || itemId == R.id.drawerHistory
                || itemId == R.id.drawerReviews
                || itemId == R.id.drawerProfile)) {
            requestAuthentication(activity);
            return;
        }
        Intent intent = new Intent(activity, destination);
        if (itemId == R.id.drawerHome || itemId == R.id.drawerExplore
                || itemId == R.id.drawerFavorites || itemId == R.id.drawerProfile) {
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        }
        activity.startActivity(intent);
    }

    private static void requestAuthentication(Activity activity) {
        android.widget.Toast.makeText(activity, R.string.authentication_required,
                android.widget.Toast.LENGTH_SHORT).show();
        activity.startActivity(new Intent(activity, LoginActivity.class));
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
    private static String nonEmpty(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value;
    }
}
