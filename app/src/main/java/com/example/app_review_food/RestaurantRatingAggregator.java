package com.example.app_review_food;

import androidx.annotation.NonNull;

import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

/** Rebuilds one restaurant aggregate from approved reviews only. */
public final class RestaurantRatingAggregator {
    private RestaurantRatingAggregator() { }

    public static void recalculate(@NonNull String restaurantId,
                                   @NonNull Completion completion) {
        recalculate("food", restaurantId, completion);
    }

    public static void recalculate(@NonNull String targetType, @NonNull String targetId,
                                   @NonNull Completion completion) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        boolean entertainment = "entertainment".equalsIgnoreCase(targetType);
        com.google.firebase.firestore.Query query = db.collection("reviews");
        query = entertainment
                ? query.whereEqualTo("targetType", "entertainment").whereEqualTo("targetId", targetId)
                : query.whereEqualTo("restaurantId", targetId);
        query.whereEqualTo("status", "approved")
                .get()
                .addOnSuccessListener(snapshot -> {
                    double sum = 0d;
                    long count = snapshot.size();
                    double foodSum = 0d, spaceSum = 0d, serviceSum = 0d, priceSum = 0d;
                    long foodCount = 0L, spaceCount = 0L, serviceCount = 0L, priceCount = 0L;
                    for (com.google.firebase.firestore.DocumentSnapshot document
                            : snapshot.getDocuments()) {
                        Double value = document.getDouble("rating");
                        if (value == null || !Double.isFinite(value)
                                || value < 1d || value > 5d) {
                            completion.onFailure(new IllegalStateException(
                                    "Approved review has an invalid rating: " + document.getId()));
                            return;
                        }
                        sum += value;
                        Double food = document.getDouble("foodRating");
                        if (isValidRating(food)) { foodSum += food; foodCount++; }
                        Double space = document.getDouble("spaceRating");
                        if (isValidRating(space)) { spaceSum += space; spaceCount++; }
                        Double service = document.getDouble("serviceRating");
                        if (isValidRating(service)) { serviceSum += service; serviceCount++; }
                        Double price = document.getDouble("priceRating");
                        if (isValidRating(price)) { priceSum += price; priceCount++; }
                    }
                    double rating = count == 0L ? 0d : sum / count;
                    Map<String, Object> aggregate = new HashMap<>();
                    aggregate.put("rating", rating);
                    aggregate.put("reviewCount", count);
                    aggregate.put("avgRating", FieldValue.delete());
                    aggregate.put("totalReviews", FieldValue.delete());
                    aggregate.put("ratingUpdatedAt", FieldValue.serverTimestamp());
                    putCriterion(aggregate, "foodRating", foodSum, foodCount);
                    putCriterion(aggregate, "spaceRating", spaceSum, spaceCount);
                    putCriterion(aggregate, "serviceRating", serviceSum, serviceCount);
                    putCriterion(aggregate, "priceRating", priceSum, priceCount);
                    db.collection(entertainment ? "entertainments" : "Restaurants").document(targetId)
                            .set(aggregate, SetOptions.merge())
                            .addOnSuccessListener(unused -> completion.onSuccess(rating, count))
                            .addOnFailureListener(completion::onFailure);
                })
                .addOnFailureListener(completion::onFailure);
    }

    private static boolean isValidRating(Double value) {
        return value != null && Double.isFinite(value) && value >= 1d && value <= 5d;
    }

    private static void putCriterion(Map<String, Object> aggregate, String field,
                                     double sum, long count) {
        aggregate.put(field, count == 0L ? FieldValue.delete() : sum / count);
        aggregate.put(field + "Count", count);
    }

    public interface Completion {
        void onSuccess(double rating, long reviewCount);
        void onFailure(@NonNull Exception error);
    }
}
