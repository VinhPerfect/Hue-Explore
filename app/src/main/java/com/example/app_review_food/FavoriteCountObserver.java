package com.example.app_review_food;

import android.util.Log;

import com.example.app_review_food.model.Restaurant;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Observes and validates the combined Food + Entertainment favorite count for one UID. */
final class FavoriteCountObserver {
    interface Listener {
        void onCountChanged(int count);
        void onError(Exception error);
    }

    private static final String TAG = "FavoriteCount";
    private final FirebaseFirestore db;
    private final Set<String> foodIds = new HashSet<>();
    private final Set<String> entertainmentIds = new HashSet<>();
    private ListenerRegistration foodRegistration;
    private ListenerRegistration entertainmentRegistration;
    private String observedUserId;
    private boolean foodLoaded;
    private boolean entertainmentLoaded;
    private int validationVersion;

    FavoriteCountObserver(FirebaseFirestore db) {
        this.db = db;
    }

    void start(String userId, Listener listener) {
        stop();
        observedUserId = userId;
        foodLoaded = false;
        entertainmentLoaded = false;
        foodIds.clear();
        entertainmentIds.clear();

        foodRegistration = db.collection("favorites")
                .whereEqualTo("userId", userId)
                .addSnapshotListener((snapshot, error) -> {
                    if (!userId.equals(observedUserId)) return;
                    if (error != null) {
                        listener.onError(error);
                        return;
                    }
                    foodIds.clear();
                    if (snapshot != null) {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            if (!userId.equals(document.getString("userId"))) continue;
                            String id = document.getString("restaurantId");
                            if (isNonBlank(id)
                                    && !isNonBlank(document.getString("entertainmentId"))) {
                                foodIds.add(id.trim());
                            }
                        }
                    }
                    foodLoaded = true;
                    validateWhenReady(userId, listener);
                });

        entertainmentRegistration = db.collection("entertainmentFavorites")
                .whereEqualTo("userId", userId)
                .addSnapshotListener((snapshot, error) -> {
                    if (!userId.equals(observedUserId)) return;
                    if (error != null) {
                        listener.onError(error);
                        return;
                    }
                    entertainmentIds.clear();
                    if (snapshot != null) {
                        for (DocumentSnapshot document : snapshot.getDocuments()) {
                            if (!userId.equals(document.getString("userId"))) continue;
                            String id = document.getString("entertainmentId");
                            if (isNonBlank(id)
                                    && !isNonBlank(document.getString("restaurantId"))) {
                                entertainmentIds.add(id.trim());
                            }
                        }
                    }
                    entertainmentLoaded = true;
                    validateWhenReady(userId, listener);
                });
    }

    void stop() {
        observedUserId = null;
        validationVersion++;
        if (foodRegistration != null) {
            foodRegistration.remove();
            foodRegistration = null;
        }
        if (entertainmentRegistration != null) {
            entertainmentRegistration.remove();
            entertainmentRegistration = null;
        }
    }

    private void validateWhenReady(String userId, Listener listener) {
        if (!foodLoaded || !entertainmentLoaded || !userId.equals(observedUserId)) return;
        int version = ++validationVersion;
        List<ValidationBatch> batches = new ArrayList<>();
        addBatches(batches, "Restaurants", foodIds, Restaurant.TYPE_FOOD);
        addBatches(batches, "entertainments", entertainmentIds,
                Restaurant.TYPE_ENTERTAINMENT);
        if (batches.isEmpty()) {
            listener.onCountChanged(0);
            return;
        }

        int[] completed = {0};
        int[] validCount = {0};
        boolean[] failed = {false};
        for (ValidationBatch batch : batches) {
            db.collection(batch.collection)
                    .whereIn(FieldPath.documentId(), batch.ids)
                    .get()
                    .addOnCompleteListener(task -> {
                        if (version != validationVersion || !userId.equals(observedUserId)) return;
                        completed[0]++;
                        if (task.isSuccessful()) {
                            for (DocumentSnapshot document : task.getResult().getDocuments()) {
                                String storedType = document.getString("placeType");
                                boolean expectedType = !isNonBlank(storedType)
                                        || batch.expectedType.equalsIgnoreCase(storedType.trim());
                                if (expectedType && isNonBlank(document.getString("name"))) {
                                    validCount[0]++;
                                } else {
                                    Log.w(TAG, "Bỏ qua favorite sai loại: "
                                            + batch.collection + "/" + document.getId());
                                }
                            }
                        } else if (task.getException() != null) {
                            failed[0] = true;
                            listener.onError(task.getException());
                        }
                        if (completed[0] == batches.size() && !failed[0]) {
                            listener.onCountChanged(validCount[0]);
                        }
                    });
        }
    }

    private static void addBatches(List<ValidationBatch> batches, String collection,
                                   Set<String> ids, String expectedType) {
        List<String> values = new ArrayList<>(ids);
        for (int start = 0; start < values.size(); start += 30) {
            batches.add(new ValidationBatch(collection,
                    new ArrayList<>(values.subList(start, Math.min(start + 30, values.size()))),
                    expectedType));
        }
    }

    private static boolean isNonBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static final class ValidationBatch {
        final String collection;
        final List<String> ids;
        final String expectedType;

        ValidationBatch(String collection, List<String> ids, String expectedType) {
            this.collection = collection;
            this.ids = ids;
            this.expectedType = expectedType;
        }
    }
}
