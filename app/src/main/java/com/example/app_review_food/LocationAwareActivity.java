package com.example.app_review_food;

import android.Manifest;
import android.location.Location;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.app_review_food.location.LocationHelper;

import java.util.Map;

public abstract class LocationAwareActivity extends HueFoodActivity {
    private static final String TAG = "LocationAwareActivity";

    private LocationHelper locationHelper;
    private ActivityResultLauncher<String[]> locationPermissionLauncher;
    private boolean approximateLocationNoticeShown;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        locationHelper = LocationHelper.getInstance(this);
        locationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                this::handlePermissionResult);
    }

    @Override
    protected void onStart() {
        super.onStart();
        refreshCurrentLocation();
    }

    /**
     * Refresh vị trí hiện tại.
     *
     * <p>Nếu đã có cached location còn hợp lệ, deliver ngay về UI để phản hồi nhanh,
     * sau đó vẫn request location mới ở background để cập nhật chính xác hơn.
     * Nếu không có cache, chỉ request mới.
     */
    protected final void refreshCurrentLocation() {
        if (!locationHelper.hasLocationPermission()) {
            if (!locationHelper.hasRequestedPermission()) {
                locationHelper.markPermissionRequested();
                locationPermissionLauncher.launch(new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                });
            }
            return;
        }
        showApproximateLocationNoticeIfNeeded();

        // Nếu đang có cached location hợp lệ: deliver ngay để UI phản hồi nhanh
        Location cached = locationHelper.getCurrentUserLocation();
        if (cached != null) {
            Log.d(TAG, "Delivering cached location immediately before requesting fresh.");
            onCurrentLocationAvailable(cached);
        }

        // Luôn request location mới (bất kể có cache hay không)
        requestLocationFix();
    }

    @Nullable
    protected final Location getCurrentUserLocation() {
        return locationHelper.getCurrentUserLocation();
    }

    /**
     * Được gọi khi có location mới hoặc cached hợp lệ.
     * Subclass override để tính khoảng cách, sort "Gần nhất", v.v.
     */
    protected void onCurrentLocationAvailable(@NonNull Location location) {
        // Hook mặc định rỗng – subclass override nếu cần
    }

    private void handlePermissionResult(Map<String, Boolean> result) {
        if (locationHelper.hasLocationPermission()) {
            showApproximateLocationNoticeIfNeeded();
            requestLocationFix();
        } else {
            Toast.makeText(this, R.string.location_permission_explanation, Toast.LENGTH_LONG).show();
        }
    }

    private void requestLocationFix() {
        locationHelper.requestCurrentLocation(new LocationHelper.Callback() {
            @Override
            public void onLocationAvailable(@NonNull Location location) {
                onCurrentLocationAvailable(location);
            }

            @Override
            public void onLocationError(@NonNull LocationHelper.Error error, @Nullable Exception exception) {
                if (exception != null) {
                    Log.e(TAG, "Unable to acquire current location.", exception);
                }
                int message = error == LocationHelper.Error.SERVICES_DISABLED
                        ? R.string.location_services_disabled
                        : error == LocationHelper.Error.LOW_ACCURACY
                        ? (locationHelper.hasPreciseLocationPermission()
                        ? R.string.location_accuracy_low : R.string.location_precise_required)
                        : error == LocationHelper.Error.PERMISSION_DENIED
                        ? R.string.location_permission_explanation
                        : R.string.location_unavailable;
                Toast.makeText(LocationAwareActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showApproximateLocationNoticeIfNeeded() {
        if (locationHelper.hasPreciseLocationPermission() || approximateLocationNoticeShown) return;
        approximateLocationNoticeShown = true;
        Toast.makeText(this, R.string.location_precise_required, Toast.LENGTH_LONG).show();
    }
}
