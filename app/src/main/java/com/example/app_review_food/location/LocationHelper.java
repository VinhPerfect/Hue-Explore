package com.example.app_review_food.location;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.location.CurrentLocationRequest;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public final class LocationHelper {
    private static final String TAG = "LocationHelper";
    private static final String PREFERENCES = "location_state";
    private static final String KEY_PERMISSION_REQUESTED = "permission_requested";

    /** Location dưới 60 giây tuổi được coi là còn hợp lệ để cache. */
    private static final long MAX_LOCATION_AGE_MS = 60_000L;

    /** Thời gian tối đa chờ FusedLocationProvider trả kết quả. */
    private static final long REQUEST_DURATION_MS = 15_000L;

    /** <= 50m: tốt. */
    private static final float GOOD_ACCURACY_METERS = 50.0f;

    /** <= 100m: chấp nhận được. */
    private static final float ACCEPTABLE_ACCURACY_METERS = 100.0f;

    public enum Error {
        PERMISSION_DENIED,
        SERVICES_DISABLED,
        LOW_ACCURACY,
        UNAVAILABLE,
        FAILED
    }

    public interface Callback {
        void onLocationAvailable(@NonNull Location location);
        void onLocationError(@NonNull Error error, @Nullable Exception exception);
    }

    private static volatile LocationHelper instance;

    private final Context appContext;
    private final FusedLocationProviderClient fusedLocationClient;

    /**
     * Cache vị trí hiện tại. Chỉ được ghi bởi deliverLocation().
     * Sẽ bị xóa (null) mỗi khi request mới bắt đầu.
     */
    private volatile Location currentLocation;

    /**
     * Guard chống concurrent requests: chỉ cho phép một request chạy cùng lúc.
     * Tránh race condition khi onStart() gọi refreshCurrentLocation() hai lần liên tiếp.
     */
    private final AtomicBoolean requestInProgress = new AtomicBoolean(false);

    private LocationHelper(Context context) {
        appContext = context.getApplicationContext();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(appContext);
    }

    public static LocationHelper getInstance(Context context) {
        if (instance == null) {
            synchronized (LocationHelper.class) {
                if (instance == null) {
                    instance = new LocationHelper(context);
                }
            }
        }
        return instance;
    }

    public boolean hasLocationPermission() {
        return hasPreciseLocationPermission()
                || ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public boolean hasPreciseLocationPermission() {
        return ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public boolean hasRequestedPermission() {
        return appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .getBoolean(KEY_PERMISSION_REQUESTED, false);
    }

    public void markPermissionRequested() {
        appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_PERMISSION_REQUESTED, true).apply();
    }

    public boolean areLocationServicesEnabled() {
        LocationManager manager = (LocationManager) appContext.getSystemService(Context.LOCATION_SERVICE);
        return manager != null && (manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER));
    }

    /**
     * Trả về cached location nếu còn hợp lệ (fresh + accuracy OK).
     * Trả null nếu không có hoặc đã cũ.
     */
    @Nullable
    public Location getCurrentUserLocation() {
        Location location = currentLocation;
        if (!isFresh(location) || !hasAcceptableAccuracy(location)) {
            currentLocation = null;
            return null;
        }
        return new Location(location);
    }

    /**
     * Request vị trí hiện tại từ FusedLocationProvider.
     *
     * <p>Luồng:
     * <ol>
     *   <li>Kiểm tra permission, services, Google Play Services.</li>
     *   <li>Xóa cache cũ để tránh dùng lại tọa độ từ lần trước.</li>
     *   <li>Gọi getCurrentLocation() với setMaxUpdateAgeMillis(0) để buộc lấy location mới.</li>
     *   <li>Nếu kết quả không đủ chất lượng, fallback sang requestLocationUpdates() ngắn hạn.</li>
     *   <li>Sau khi xong, xóa guard requestInProgress.</li>
     * </ol>
     */
    @SuppressLint("MissingPermission")
    public void requestCurrentLocation(@NonNull Callback callback) {
        if (!hasLocationPermission()) {
            callback.onLocationError(Error.PERMISSION_DENIED, null);
            return;
        }
        if (!areLocationServicesEnabled()) {
            callback.onLocationError(Error.SERVICES_DISABLED, null);
            return;
        }
        if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext)
                != ConnectionResult.SUCCESS) {
            callback.onLocationError(Error.FAILED, null);
            return;
        }

        // Chặn concurrent requests
        if (!requestInProgress.compareAndSet(false, true)) {
            Log.d(TAG, "requestCurrentLocation: request đang chạy, bỏ qua request trùng lặp.");
            return;
        }

        // Xóa cache cũ để không reuse tọa độ từ lần trước
        currentLocation = null;

        int priority = hasPreciseLocationPermission()
                ? Priority.PRIORITY_HIGH_ACCURACY
                : Priority.PRIORITY_BALANCED_POWER_ACCURACY;

        logDebug("permission FINE=" + hasPreciseLocationPermission()
                + " COARSE=" + hasLocationPermission()
                + " priority=" + priority);

        // setMaxUpdateAgeMillis(0) = không nhận location cũ từ cache hệ thống
        CurrentLocationRequest request = new CurrentLocationRequest.Builder()
                .setPriority(priority)
                .setMaxUpdateAgeMillis(0L)
                .setDurationMillis(REQUEST_DURATION_MS)
                .build();

        fusedLocationClient.getCurrentLocation(request, new CancellationTokenSource().getToken())
                .addOnSuccessListener(location -> {
                    logLocation("getCurrentLocation", location);
                    if (location != null && isFresh(location) && hasAcceptableAccuracy(location)) {
                        requestInProgress.set(false);
                        deliverLocation(location, callback);
                    } else {
                        // Kết quả không đủ chất lượng → thử requestLocationUpdates
                        requestFreshLocationUpdates(priority, callback, location);
                    }
                })
                .addOnFailureListener(exception -> {
                    logDebug("getCurrentLocation failed: " + exception.getMessage());
                    requestFreshLocationUpdates(priority, callback, null);
                });
    }

    @SuppressLint("MissingPermission")
    private void requestFreshLocationUpdates(int priority, @NonNull Callback callback,
                                             @Nullable Location initialLocation) {
        LocationRequest request = new LocationRequest.Builder(priority, 1_000L)
                .setMinUpdateIntervalMillis(500L)
                .setMaxUpdates(5)
                .setDurationMillis(REQUEST_DURATION_MS)
                .build();

        Handler handler = new Handler(Looper.getMainLooper());
        AtomicBoolean completed = new AtomicBoolean(false);
        AtomicReference<Location> bestLocation = new AtomicReference<>();
        considerCandidate(initialLocation, bestLocation);

        LocationCallback locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult result) {
                for (Location location : result.getLocations()) {
                    logLocation("locationUpdate", location);
                    considerCandidate(location, bestLocation);
                    if (isFresh(location) && location.hasAccuracy()
                            && location.getAccuracy() <= GOOD_ACCURACY_METERS
                            && completed.compareAndSet(false, true)) {
                        fusedLocationClient.removeLocationUpdates(this);
                        handler.removeCallbacksAndMessages(null);
                        requestInProgress.set(false);
                        deliverLocation(location, callback);
                        return;
                    }
                }
            }
        };

        Runnable timeout = () -> {
            if (!completed.compareAndSet(false, true)) return;
            fusedLocationClient.removeLocationUpdates(locationCallback);
            requestInProgress.set(false);
            Location best = bestLocation.get();
            if (best != null && isFresh(best) && hasAcceptableAccuracy(best)) {
                deliverLocation(best, callback);
            } else {
                callback.onLocationError(best == null ? Error.UNAVAILABLE : Error.LOW_ACCURACY, null);
            }
        };

        handler.postDelayed(timeout, REQUEST_DURATION_MS);
        fusedLocationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
                .addOnFailureListener(exception -> {
                    if (!completed.compareAndSet(false, true)) return;
                    handler.removeCallbacksAndMessages(null);
                    requestInProgress.set(false);
                    callback.onLocationError(Error.FAILED, exception);
                });
    }

    private void considerCandidate(@Nullable Location candidate,
                                   @NonNull AtomicReference<Location> bestLocation) {
        if (candidate == null || !candidate.hasAccuracy()) return;
        Location currentBest = bestLocation.get();
        if (currentBest == null || candidate.getAccuracy() < currentBest.getAccuracy()) {
            bestLocation.set(new Location(candidate));
        }
    }

    private void deliverLocation(@NonNull Location location, @NonNull Callback callback) {
        currentLocation = new Location(location);
        logLocation("deliverLocation", location);
        callback.onLocationAvailable(new Location(location));
    }

    private static boolean hasAcceptableAccuracy(@Nullable Location location) {
        if (location == null || !location.hasAccuracy()) return false;
        float accuracy = location.getAccuracy();
        return accuracy > 0.0f && accuracy <= ACCEPTABLE_ACCURACY_METERS;
    }

    /**
     * Kiểm tra location có còn "tươi" không.
     *
     * <p>Ưu tiên dùng elapsedRealtimeNanos (uptime-based, không bị ảnh hưởng bởi thay đổi giờ hệ thống).
     * Fallback sang getTime() (wall-clock) nếu elapsedRealtimeNanos không hợp lệ (= 0 trên một số emulator).
     */
    private static boolean isFresh(@Nullable Location location) {
        if (location == null) return false;

        // Ưu tiên kiểm tra bằng elapsedRealtimeNanos
        if (location.getElapsedRealtimeNanos() > 0L) {
            long ageNanos = SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos();
            // ageNanos < 0 = clock skew bất thường, reject
            if (ageNanos < 0L) return false;
            return ageNanos <= MAX_LOCATION_AGE_MS * 1_000_000L;
        }

        // Fallback: dùng wall-clock time (getTime())
        long ageMs = System.currentTimeMillis() - location.getTime();
        return ageMs >= 0L && ageMs <= MAX_LOCATION_AGE_MS;
    }

    private void logLocation(@NonNull String source, @Nullable Location location) {
        if (!isDebugBuild()) return;
        if (location == null) {
            Log.d(TAG, source + ": null");
            return;
        }
        long ageMs;
        if (location.getElapsedRealtimeNanos() > 0L) {
            ageMs = (SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos()) / 1_000_000L;
        } else {
            ageMs = System.currentTimeMillis() - location.getTime();
        }
        Log.d(TAG, String.format(Locale.US,
                "%s: lat=%.6f, lng=%.6f, accuracy=%.1fm, age=%dms, provider=%s",
                source,
                location.getLatitude(), location.getLongitude(),
                location.hasAccuracy() ? location.getAccuracy() : Float.NaN,
                ageMs,
                location.getProvider()));
    }

    private void logDebug(@NonNull String message) {
        if (!isDebugBuild()) return;
        Log.d(TAG, message);
    }

    private boolean isDebugBuild() {
        return (appContext.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }
}
