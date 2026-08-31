package com.example.app_review_food.model;

import com.google.firebase.Timestamp;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class Review implements Serializable {
    private String id;
    private String userId;
    private String restaurantId;
    private String content;
    private String imageUrl;
    private List<String> imageUrls = new ArrayList<>();
    private String status;
    private String moderationNote;
    private double rating;
    private Timestamp createdAt;
    private Timestamp updatedAt;
    private float foodScore;
    private float spaceScore;
    private float serviceScore;
    private float priceScore;

    // Default Constructor (Required for Firebase / Object mapping)
    public Review() {
    }

    // Full Parameter Constructor
    public Review(String id, String userId, String restaurantId, String content, String imageUrl, 
                  float foodScore, float spaceScore, float serviceScore, float priceScore) {
        this.id = id;
        this.userId = userId;
        this.restaurantId = restaurantId;
        this.content = content;
        this.imageUrl = imageUrl;
        this.foodScore = foodScore;
        this.spaceScore = spaceScore;
        this.serviceScore = serviceScore;
        this.priceScore = priceScore;
    }

    // Getters and Setters
    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getRestaurantId() {
        return restaurantId;
    }

    public void setRestaurantId(String restaurantId) {
        this.restaurantId = restaurantId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public List<String> getImageUrls() {
        return imageUrls == null ? new ArrayList<>() : imageUrls;
    }

    public void setImageUrls(List<String> imageUrls) {
        this.imageUrls = imageUrls == null ? new ArrayList<>() : imageUrls;
    }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getModerationNote() { return moderationNote; }
    public void setModerationNote(String moderationNote) { this.moderationNote = moderationNote; }
    public double getRating() { return rating; }
    public void setRating(double rating) { this.rating = rating; }
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
    public Timestamp getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Timestamp updatedAt) { this.updatedAt = updatedAt; }

    public float getFoodScore() {
        return foodScore;
    }

    public void setFoodScore(float foodScore) {
        this.foodScore = foodScore;
    }

    public float getSpaceScore() {
        return spaceScore;
    }

    public void setSpaceScore(float spaceScore) {
        this.spaceScore = spaceScore;
    }

    public float getServiceScore() {
        return serviceScore;
    }

    public void setServiceScore(float serviceScore) {
        this.serviceScore = serviceScore;
    }

    public float getPriceScore() {
        return priceScore;
    }

    public void setPriceScore(float priceScore) {
        this.priceScore = priceScore;
    }
}
