package com.example.app_review_food;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.example.app_review_food.auth.LoginActivity;
import com.example.app_review_food.auth.ChangePasswordActivity;
import com.example.app_review_food.auth.VerifyEmailActivity;
import com.example.app_review_food.databinding.ActivityAdminBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.AggregateSource;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class AdminActivity extends HueFoodActivity {
    private static final String TAG = "AdminActivity";

    private ActivityAdminBinding binding;
    private FirebaseAuth auth;
    private FirebaseFirestore firestore;
    private boolean adminValidated;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAdminBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.getRoot().setVisibility(View.INVISIBLE);

        auth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
        setupClickListeners();
        checkAdminAccess();
    }

    private void checkAdminAccess() {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            openLoginAndClearTask();
            return;
        }
        user.reload().addOnSuccessListener(unused -> {
            if (isUiUnavailable()) return;
            FirebaseUser refreshed = auth.getCurrentUser();
            if (refreshed == null) {
                openLoginAndClearTask();
            } else if (!refreshed.isEmailVerified()) {
                openVerifyEmailAndClearTask();
            } else {
                loadAndValidateAdminProfile(refreshed);
            }
        }).addOnFailureListener(error -> {
            if (isUiUnavailable()) return;
            Log.e(TAG, "Không thể kiểm tra phiên admin", error);
            Toast.makeText(this, "Không thể kiểm tra phiên quản trị.", Toast.LENGTH_LONG).show();
            openLoginAndClearTask();
        });
    }

    private void loadAndValidateAdminProfile(FirebaseUser user) {
        firestore.collection("users").document(user.getUid()).get()
                .addOnSuccessListener(document -> {
                    if (isUiUnavailable()) return;
                    if ("disabled".equals(document.getString("accountStatus"))) {
                        auth.signOut();
                        Toast.makeText(this, "Tài khoản của bạn đã bị vô hiệu hóa.", Toast.LENGTH_LONG).show();
                        openLoginAndClearTask();
                        return;
                    }
                    if (!document.exists() || !"admin".equals(document.getString("role"))) {
                        Toast.makeText(this, "Bạn không có quyền truy cập trang quản trị.", Toast.LENGTH_LONG).show();
                        openHomeAndClearTask();
                        return;
                    }
                    binding.getRoot().setVisibility(View.VISIBLE);
                    adminValidated = true;
                    loadAdminProfile(
                            document.getString("displayName"),
                            document.getString("avatarUrl"));
                    loadDashboardStats();
                })
                .addOnFailureListener(error -> {
                    if (isUiUnavailable()) return;
                    Log.e(TAG, "Không thể kiểm tra quyền admin", error);
                    Toast.makeText(this, "Không thể kiểm tra quyền quản trị lúc này.", Toast.LENGTH_LONG).show();
                    openHomeAndClearTask();
                });
    }

    private void loadAdminProfile(String displayName, String avatarUrl) {
        if (isUiUnavailable()) return;
        if (displayName != null && !displayName.trim().isEmpty()) {
            binding.tvAdminGreeting.setText(getString(R.string.admin_greeting_format, displayName.trim()));
        } else {
            binding.tvAdminGreeting.setText(R.string.admin_greeting_default);
        }

        Glide.with(this)
                .load(avatarUrl == null || avatarUrl.trim().isEmpty() ? null : avatarUrl)
                .placeholder(R.drawable.ic_person_placeholder)
                .error(R.drawable.ic_person_placeholder)
                .circleCrop()
                .into(binding.ivAdminAvatar);
    }

    private void loadDashboardStats() {
        if (isUiUnavailable()) return;
        loadCollectionCount("Restaurants", binding.tvTotalRestaurants);
        loadCollectionCount("users", binding.tvTotalUsers);
        loadCollectionCount("reviews", binding.tvTotalReviews);
        loadCollectionCount("reports", binding.tvTotalReports);
        loadQueryCount(firestore.collection("reviews").whereEqualTo("status", "pending"), binding.tvPendingReviews);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adminValidated && !isUiUnavailable()) loadDashboardStats();
    }

    private void loadCollectionCount(String collection, TextView target) {
        if (isUiUnavailable()) return;
        target.setText("--");
        firestore.collection(collection)
                .count()
                .get(AggregateSource.SERVER)
                .addOnSuccessListener(snapshot -> {
                    if (isUiUnavailable()) return;
                    target.setText(formatCount(snapshot.getCount()));
                })
                .addOnFailureListener(error -> {
                    if (isUiUnavailable()) return;
                    target.setText("--");
                    Log.e(TAG, "Không thể đếm collection " + collection, error);
                });
    }

    private void loadQueryCount(Query query, TextView target) {
        if (isUiUnavailable()) return;
        target.setText("--");
        query.count().get(AggregateSource.SERVER)
                .addOnSuccessListener(snapshot -> {
                    if (isUiUnavailable()) return;
                    target.setText(formatCount(snapshot.getCount()));
                })
                .addOnFailureListener(error -> {
                    if (isUiUnavailable()) return;
                    target.setText("--");
                    Log.e(TAG, "Không thể tải thống kê", error);
                });
    }

    private boolean isUiUnavailable() {
        return binding == null || isFinishing() || isDestroyed();
    }

    static String formatCount(long value) {
        if (value < 1_000L) return Long.toString(value);
        if (value < 1_000_000L) return compact(value, 1_000L, "K");
        if (value < 1_000_000_000L) return compact(value, 1_000_000L, "M");
        return compact(value, 1_000_000_000L, "B");
    }

    private static String compact(long value, long divisor, String suffix) {
        BigDecimal result = BigDecimal.valueOf(value)
                .divide(BigDecimal.valueOf(divisor), 1, RoundingMode.HALF_UP)
                .stripTrailingZeros();
        return result.toPlainString() + suffix;
    }

    private void setupClickListeners() {
        binding.btnAdminLogout.setOnClickListener(v -> logout());
        binding.btnAdminMenu.setOnClickListener(v ->
                Toast.makeText(this, R.string.admin_system_management, Toast.LENGTH_SHORT).show());
        binding.ivAdminAvatar.setOnClickListener(v ->
                startActivity(new Intent(this, ChangePasswordActivity.class)));

        binding.cardManageRestaurants.setOnClickListener(v ->
                startActivity(AdminSectionActivity.intent(this, AdminSectionActivity.TYPE_FOOD)));
        binding.cardManageEntertainments.setOnClickListener(v ->
                startActivity(AdminSectionActivity.intent(this, AdminSectionActivity.TYPE_ENTERTAINMENT)));
        binding.cardManageUsers.setOnClickListener(v -> openManagement(AdminManagementActivity.USERS));
        binding.cardManageReviews.setOnClickListener(v ->
                startActivity(new Intent(this, AdminReviewsActivity.class)));
        binding.cardManageReports.setOnClickListener(v -> openManagement(AdminManagementActivity.REPORTS));
    }

    private void openManagement(String mode) {
        Intent intent = new Intent(this, AdminManagementActivity.class);
        intent.putExtra(AdminManagementActivity.EXTRA_MODE, mode);
        startActivity(intent);
    }

    private void logout() {
        auth.signOut();
        openLoginAndClearTask();
    }

    private void openLoginAndClearTask() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void openHomeAndClearTask() {
        Intent intent = new Intent(this, HomeActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void openVerifyEmailAndClearTask() {
        Intent intent = new Intent(this, VerifyEmailActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    @Override
    protected void onDestroy() {
        binding = null;
        super.onDestroy();
    }
}
