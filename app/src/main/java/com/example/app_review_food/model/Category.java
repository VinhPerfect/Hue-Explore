package com.example.app_review_food.model;

import com.google.firebase.firestore.IgnoreExtraProperties;

@IgnoreExtraProperties
public class Category {
    private String id;
    private String name;
    private String slug;
    private String iconUrl;
    private String imageUrl;
    private long order;
    private boolean active;
    private String categoryType;

    public Category() { }
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getIconUrl() { return iconUrl; }
    public void setIconUrl(String iconUrl) { this.iconUrl = iconUrl; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public long getOrder() { return order; }
    public void setOrder(long order) { this.order = order; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    /** Missing categoryType belongs to the legacy Food dataset. */
    public String getCategoryType() {
        return "entertainment".equalsIgnoreCase(categoryType)
                ? "entertainment" : "food";
    }
    public void setCategoryType(String categoryType) { this.categoryType = categoryType; }
}
