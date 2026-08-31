package com.example.app_review_food.model;

public class RestaurantMenuItem {
    private String id;
    private String restaurantId;
    private String name;
    private String description;
    private Double price;
    private String imageUrl;
    private String category;
    private boolean available;
    private String itemType;

    public RestaurantMenuItem() { }
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getRestaurantId() { return restaurantId; }
    public void setRestaurantId(String restaurantId) { this.restaurantId = restaurantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Double getPrice() { return price; }
    public void setPrice(Double price) { this.price = price; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }
    /** Missing itemType belongs to the legacy Food menu. */
    public String getItemType() { return itemType == null || itemType.trim().isEmpty() ? "food" : itemType; }
    public void setItemType(String itemType) { this.itemType = itemType; }
}
