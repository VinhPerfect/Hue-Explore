package com.example.app_review_food;

import com.example.app_review_food.model.Category;
import com.example.app_review_food.model.Restaurant;
import com.example.app_review_food.model.RestaurantMenuItem;

import java.text.Normalizer;
import java.util.Locale;

/** Central mapping for local visual fallbacks when Firestore has no HTTPS image yet. */
public final class PlaceVisuals {
    private PlaceVisuals() { }

    public static int categoryFallback(Category category) {
        if (category == null || !"entertainment".equals(category.getCategoryType())) {
            return R.drawable.ic_ramen_dining;
        }
        return entertainmentFallback(category.getSlug(), category.getName(), category.getId());
    }

    public static int restaurantFallback(Restaurant restaurant) {
        if (restaurant == null || !restaurant.isEntertainment()) {
            return R.drawable.ic_food_placeholder;
        }
        return entertainmentFallback(
                restaurant.getCategoryId(), restaurant.getCategory(), restaurant.getName());
    }

    public static int itemFallback(RestaurantMenuItem item) {
        if (item == null) return R.drawable.ic_food_placeholder;
        switch (item.getItemType()) {
            case "ticket": return R.drawable.ic_cinema;
            case "service":
            case "activity": return entertainmentFallback(
                    item.getName(), item.getCategory(), item.getDescription());
            default: return R.drawable.ic_food_placeholder;
        }
    }

    public static int entertainmentFallback(String... values) {
        StringBuilder text = new StringBuilder();
        for (String value : values) if (value != null) text.append(' ').append(value);
        String key = normalize(text.toString());
        if (key.contains("cinema") || key.contains("rap chieu") || key.contains("cinestar")) return R.drawable.ic_cinema;
        if (key.contains("karaoke")) return R.drawable.ic_karaoke;
        if (key.contains("game") || key.contains("tro choi") || key.contains("vui choi")
                || key.contains("bowling")) return R.drawable.ic_amusement;
        if (key.contains("sport") || key.contains("the thao") || key.contains("pickleball")) return R.drawable.ic_sport;
        if (key.contains("culture") || key.contains("van hoa") || key.contains("nghe thuat") || key.contains("nha hat")) return R.drawable.ic_culture;
        if (key.contains("park") || key.contains("cong vien")) return R.drawable.ic_park;
        if (key.contains("sightseeing") || key.contains("tham quan") || key.contains("check in") || key.contains("kinh thanh") || key.contains("thuy tien")) return R.drawable.ic_sightseeing;
        return R.drawable.ic_amusement;
    }

    private static String normalize(String value) {
        String decomposed = Normalizer.normalize(
                value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "").replace('đ', 'd');
    }
}
