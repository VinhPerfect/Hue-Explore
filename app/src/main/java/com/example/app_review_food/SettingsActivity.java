package com.example.app_review_food;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;

import com.example.app_review_food.auth.ChangePasswordActivity;
import com.example.app_review_food.databinding.ActivitySettingsBinding;
import com.example.app_review_food.location.LocationHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class SettingsActivity extends HueFoodActivity {
    private ActivitySettingsBinding binding;
    private ActivityResultLauncher<String[]> locationRequest;
    private ActivityResultLauncher<String> notificationRequest;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); binding = ActivitySettingsBinding.inflate(getLayoutInflater()); setContentView(binding.getRoot());
        locationRequest = registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> updatePermissionLabels());
        notificationRequest = registerForActivityResult(new ActivityResultContracts.RequestPermission(), result -> updatePermissionLabels());
        binding.toolbarSettings.setNavigationOnClickListener(v -> finish());
        binding.btnLocationPermission.setOnClickListener(v -> requestLocationOrOpenSettings());
        binding.btnNotificationPermission.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 33) requestOrOpenSettings(Manifest.permission.POST_NOTIFICATIONS, notificationRequest);
            else openAppSettings();
        });
        binding.btnTheme.setOnClickListener(v -> showThemeDialog());
        binding.btnChangePassword.setOnClickListener(v -> startActivity(new Intent(this, ChangePasswordActivity.class)));
        binding.btnAbout.setOnClickListener(v -> startActivity(new Intent(this, AboutActivity.class)));
    }
    @Override protected void onResume() { super.onResume(); updatePermissionLabels(); }
    private void updatePermissionLabels() {
        boolean location = LocationHelper.getInstance(this).hasLocationPermission();
        boolean notifications = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        binding.btnLocationPermission.setText(getString(R.string.settings_permission_format, getString(R.string.settings_location), getString(location ? R.string.settings_allowed : R.string.settings_not_allowed)));
        binding.btnNotificationPermission.setText(getString(R.string.settings_permission_format, getString(R.string.settings_notifications), getString(notifications ? R.string.settings_allowed : R.string.settings_not_allowed)));
        binding.btnTheme.setText(R.string.settings_theme);
    }
    private void requestOrOpenSettings(String permission, ActivityResultLauncher<String> launcher) {
        if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) openAppSettings();
        else launcher.launch(permission);
    }
    private void requestLocationOrOpenSettings() {
        LocationHelper helper = LocationHelper.getInstance(this);
        if (helper.hasLocationPermission()) {
            openAppSettings();
            return;
        }
        helper.markPermissionRequested();
        locationRequest.launch(new String[] {
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        });
    }
    private void showThemeDialog() {
        String[] labels = {getString(R.string.settings_theme_system), getString(R.string.settings_theme_light), getString(R.string.settings_theme_dark)};
        int[] modes = {AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.MODE_NIGHT_YES};
        new MaterialAlertDialogBuilder(this).setTitle(R.string.settings_theme).setItems(labels, (dialog, which) -> {
            getSharedPreferences("app_settings", MODE_PRIVATE).edit().putInt("night_mode", modes[which]).apply();
            AppCompatDelegate.setDefaultNightMode(modes[which]);
        }).show();
    }
    private void openAppSettings() { Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())); startActivity(intent); }
}
