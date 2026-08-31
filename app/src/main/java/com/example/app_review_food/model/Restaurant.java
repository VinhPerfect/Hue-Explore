package com.example.app_review_food.model;

import com.google.firebase.firestore.IgnoreExtraProperties;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@IgnoreExtraProperties
public class Restaurant implements Serializable {
    public static final String TYPE_FOOD = "food";
    public static final String TYPE_ENTERTAINMENT = "entertainment";

    private String id;
    private String name;
    private String address;
    private String category;
    private String categoryId;
    private String openTime;
    private String priceRange;
    private Double minPrice;
    private Double maxPrice;
    private String description;
    private String placeType;
    private Double latitude;
    private Double longitude;
    private double lat;
    private double lng;
    private String imageUrl;
    private List<String> imageUrls = new ArrayList<>();
    private String searchKeywords;
    private double rating;
    private long reviewCount;
    private boolean isChain;
    private boolean isFeatured;
    private Long featuredOrder;
    private String status;

    // Default Constructor (Required for Firebase / Object mapping)
    public Restaurant() {
    }

    // Full Parameter Constructor
    public Restaurant(String id, String name, String address, String category, String openTime, 
                      String priceRange, double lat, double lng, String imageUrl, String searchKeywords) {
        this.id = id;
        this.name = name;
        this.address = address;
        this.category = category;
        this.openTime = openTime;
        this.priceRange = priceRange;
        this.lat = lat;
        this.lng = lng;
        this.imageUrl = imageUrl;
        this.searchKeywords = searchKeywords;
    }

    // Getters and Setters
    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(String categoryId) {
        this.categoryId = categoryId;
    }

    public String getOpenTime() {
        return openTime;
    }

    public void setOpenTime(String openTime) {
        this.openTime = openTime;
    }

    public String getPriceRange() {
        return priceRange;
    }

    public void setPriceRange(String priceRange) {
        this.priceRange = priceRange;
    }

    public Double getMinPrice() { return minPrice; }
    public void setMinPrice(Double minPrice) { this.minPrice = minPrice; }
    public Double getMaxPrice() { return maxPrice; }
    public void setMaxPrice(Double maxPrice) { this.maxPrice = maxPrice; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    /** Missing placeType belongs to the legacy Food dataset. */
    public String getPlaceType() {
        return TYPE_ENTERTAINMENT.equalsIgnoreCase(placeType)
                ? TYPE_ENTERTAINMENT : TYPE_FOOD;
    }

    public void setPlaceType(String placeType) { this.placeType = placeType; }
    public boolean isEntertainment() {
        return TYPE_ENTERTAINMENT.equals(getPlaceType());
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public boolean hasValidLocation() {
        double resolvedLatitude = getLocationLatitude();
        double resolvedLongitude = getLocationLongitude();
        if (resolvedLatitude == 0.0d && resolvedLongitude == 0.0d) {
            return false;
        }
        return Double.isFinite(resolvedLatitude) && Double.isFinite(resolvedLongitude)
                && resolvedLatitude >= -90.0d && resolvedLatitude <= 90.0d
                && resolvedLongitude >= -180.0d && resolvedLongitude <= 180.0d;
    }

    /**
     * Returns the Firestore location used by the UI. New documents use
     * latitude/longitude; legacy documents fall back to lat/lng only when the
     * new coordinate pair is absent.
     */
    public double getLocationLatitude() {
        return latitude != null && longitude != null ? latitude : lat;
    }

    public double getLocationLongitude() {
        return latitude != null && longitude != null ? longitude : lng;
    }

    public double getLat() {
        return lat;
    }

    public void setLat(double lat) {
        this.lat = lat;
    }

    public double getLng() {
        return lng;
    }

    public void setLng(double lng) {
        this.lng = lng;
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

    public String getSearchKeywords() {
        return searchKeywords;
    }

    public void setSearchKeywords(String searchKeywords) {
        this.searchKeywords = searchKeywords;
    }

    public double getRating() {
        return rating;
    }

    public void setRating(double rating) {
        this.rating = rating;
    }

    public long getReviewCount() {
        return reviewCount;
    }

    public void setReviewCount(long reviewCount) {
        this.reviewCount = reviewCount;
    }

    public boolean isChain() {
        return isChain;
    }

    public void setChain(boolean chain) {
        isChain = chain;
    }

    public boolean getIsFeatured() {
        return isFeatured;
    }

    public void setIsFeatured(boolean featured) {
        isFeatured = featured;
    }

    /** Legacy documents without featuredOrder are sorted after configured featured places. */
    public long getFeaturedOrder() {
        return featuredOrder == null ? 999L : featuredOrder;
    }

    public void setFeaturedOrder(Long featuredOrder) {
        this.featuredOrder = featuredOrder;
    }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
