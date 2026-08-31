package com.example.app_review_food;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.bumptech.glide.Glide;
import com.example.app_review_food.databinding.ActivityAdminEditEntityBinding;
import com.example.app_review_food.image.DeviceImageUploadCoordinator;
import com.example.app_review_food.image.ImageUploadManager;
import com.example.app_review_food.model.Restaurant;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Shared Admin editor for places, categories, and place menu/service items. */
public final class AdminEditEntityActivity extends HueFoodActivity {
    private static final String EXTRA_MODE = "mode";
    private static final String EXTRA_ID = "id";

    private ActivityAdminEditEntityBinding binding;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private final List<Option> allOptions = new ArrayList<>();
    private final List<Option> visibleOptions = new ArrayList<>();
    private final ArrayList<String> existingGallery = new ArrayList<>();
    private final ArrayList<String> uploadedGallery = new ArrayList<>();
    private final ArrayList<Uri> selectedGallery = new ArrayList<>();
    private DeviceImageUploadCoordinator images;
    private String mode;
    private String id;
    private String selectedType = Restaurant.TYPE_FOOD;
    private String selectedOptionId;
    private String existingCover = "";
    private Uri selectedCover;
    private boolean saving;
    private boolean creating;

    static Intent intent(Context context, String mode, String id) {
        return new Intent(context, AdminEditEntityActivity.class)
                .putExtra(EXTRA_MODE, mode)
                .putExtra(EXTRA_ID, id);
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        binding = ActivityAdminEditEntityBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        mode = getIntent().getStringExtra(EXTRA_MODE);
        id = getIntent().getStringExtra(EXTRA_ID);
        creating = id == null;
        if (!isRestaurantMode() && !isCategoryMode() && !isItemMode()) { finish(); return; }
        images = new DeviceImageUploadCoordinator(this);
        configureForm();
        binding.toolbarAdminEdit.setNavigationOnClickListener(view -> finish());
        binding.btnAdminChooseCover.setOnClickListener(view -> pickCover());
        binding.btnAdminChooseGallery.setOnClickListener(view -> pickGallery());
        binding.btnAdminSave.setOnClickListener(view -> save());
        setSaving(true);
        verifyAdminAndLoadOptions();
    }

    private boolean isRestaurantMode() { return AdminManagementActivity.RESTAURANTS.equals(mode)
            || AdminManagementActivity.ENTERTAINMENTS.equals(mode); }
    private boolean isCategoryMode() { return AdminManagementActivity.CATEGORIES.equals(mode)
            || AdminManagementActivity.ENTERTAINMENT_CATEGORIES.equals(mode); }
    private boolean isItemMode() { return AdminManagementActivity.ITEMS.equals(mode)
            || AdminManagementActivity.ENTERTAINMENT_SERVICES.equals(mode); }
    private boolean isEntertainmentMode() { return AdminManagementActivity.ENTERTAINMENTS.equals(mode)
            || AdminManagementActivity.ENTERTAINMENT_CATEGORIES.equals(mode)
            || AdminManagementActivity.ENTERTAINMENT_SERVICES.equals(mode); }

    private void configureForm() {
        binding.toolbarAdminEdit.setTitle(isRestaurantMode() ? R.string.admin_edit_restaurant
                : isCategoryMode() ? R.string.admin_edit_category : R.string.admin_edit_item);
        binding.tilAdminType.setHint(isCategoryMode() ? R.string.admin_category_type
                : isRestaurantMode() ? R.string.admin_place_type : R.string.admin_item_type);
        binding.tilAdminCategorySelector.setVisibility(
                isRestaurantMode() || isItemMode() ? View.VISIBLE : View.GONE);
        binding.tilAdminCategorySelector.setHint(isRestaurantMode()
                ? R.string.admin_category : R.string.admin_item_place);
        binding.tilAdminDescription.setVisibility(
                isRestaurantMode() || isItemMode() ? View.VISIBLE : View.GONE);
        binding.tilAdminSecondary.setHint(isRestaurantMode() ? R.string.admin_address
                : isCategoryMode() ? R.string.admin_slug : R.string.admin_item_category);
        binding.tilAdminThird.setHint(isRestaurantMode() ? R.string.admin_featured_order
                : isCategoryMode() ? R.string.admin_order : R.string.admin_item_price);
        binding.tilAdminThird.setVisibility(View.VISIBLE);
        if (isRestaurantMode()) binding.etAdminThird.setInputType(InputType.TYPE_CLASS_NUMBER);
        else if (isItemMode()) binding.etAdminThird.setInputType(
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        binding.tilAdminFourth.setHint(R.string.admin_open_time);
        binding.tilAdminFifth.setHint(R.string.admin_price_range);
        binding.tilAdminSixth.setHint("Latitude");
        binding.tilAdminSeventh.setHint("Longitude");
        int restaurantOnly = isRestaurantMode() ? View.VISIBLE : View.GONE;
        binding.btnAdminChooseGallery.setVisibility(restaurantOnly);
        binding.tvAdminGalleryCount.setVisibility(restaurantOnly);
        binding.tilAdminFourth.setVisibility(restaurantOnly);
        binding.tilAdminFifth.setVisibility(restaurantOnly);
        binding.tilAdminSixth.setVisibility(restaurantOnly);
        binding.tilAdminSeventh.setVisibility(restaurantOnly);
        binding.switchAdminAvailable.setVisibility(View.VISIBLE);
        binding.switchAdminAvailable.setText(isItemMode()
                ? R.string.admin_item_available : R.string.admin_entity_active);
        binding.switchAdminFeatured.setVisibility(restaurantOnly);
        configureTypeChoices();
    }

    private void configureTypeChoices() {
        String[] labels = isItemMode()
                ? (isEntertainmentMode()
                ? new String[]{"Vé", "Hoạt động", "Dịch vụ"}
                : new String[]{"Món ăn", "Vé", "Hoạt động", "Dịch vụ"})
                : new String[]{getString(R.string.place_type_food),
                        getString(R.string.place_type_entertainment)};
        binding.autoAdminType.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_dropdown_item_1line, labels));
        binding.autoAdminType.setText(labels[0], false);
        if (isEntertainmentMode()) {
            selectedType = isItemMode() ? "ticket" : Restaurant.TYPE_ENTERTAINMENT;
            if (!isItemMode()) binding.tilAdminType.setVisibility(View.GONE);
        }
        binding.autoAdminType.setOnItemClickListener((parent, view, position, itemId) -> {
            if (isItemMode()) {
                String[] values = isEntertainmentMode()
                        ? new String[]{"ticket", "activity", "service"}
                        : new String[]{"food", "ticket", "activity", "service"};
                selectedType = values[position];
            } else {
                selectedType = position == 1
                        ? Restaurant.TYPE_ENTERTAINMENT : Restaurant.TYPE_FOOD;
                if (isRestaurantMode()) refreshOptionChoices();
                updatePriceRangeHint();
            }
        });
    }

    private void verifyAdminAndLoadOptions() {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) { finish(); return; }
        db.collection("users").document(uid).get().addOnSuccessListener(document -> {
            if (!document.exists() || !"admin".equals(document.getString("role"))
                    || "disabled".equals(document.getString("accountStatus"))) { finish(); return; }
            loadOptions();
        }).addOnFailureListener(error -> finish());
    }

    private void loadOptions() {
        if (isCategoryMode()) { finishInitialLoad(); return; }
        String collection = isRestaurantMode()
                ? (isEntertainmentMode() ? "entertainmentCategories" : "categories")
                : (isEntertainmentMode() ? "entertainments" : "Restaurants");
        db.collection(collection).get().addOnSuccessListener(snapshot -> {
            allOptions.clear();
            for (DocumentSnapshot document : snapshot.getDocuments()) {
                if (isRestaurantMode() && Boolean.FALSE.equals(document.getBoolean("active"))) continue;
                if (isItemMode() && "inactive".equals(document.getString("status"))) continue;
                String name = value(document.getString("name"), document.getId());
                String type = isRestaurantMode()
                        ? value(document.getString("categoryType"), isEntertainmentMode() ? Restaurant.TYPE_ENTERTAINMENT : Restaurant.TYPE_FOOD)
                        : value(document.getString("placeType"), isEntertainmentMode() ? Restaurant.TYPE_ENTERTAINMENT : Restaurant.TYPE_FOOD);
                allOptions.add(new Option(document.getId(), name, type));
            }
            allOptions.sort((first, second) -> first.name.compareToIgnoreCase(second.name));
            refreshOptionChoices();
            finishInitialLoad();
        }).addOnFailureListener(error -> failed());
    }

    private void finishInitialLoad() { if (creating) setSaving(false); else loadDocument(); }

    private void refreshOptionChoices() {
        visibleOptions.clear();
        List<String> names = new ArrayList<>();
        for (Option option : allOptions) {
            if (isRestaurantMode() && !selectedType.equals(option.type)) continue;
            visibleOptions.add(option); names.add(option.name);
        }
        binding.autoAdminCategory.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_dropdown_item_1line, names));
        binding.autoAdminCategory.setOnItemClickListener((parent, view, position, itemId) ->
                selectedOptionId = visibleOptions.get(position).id);
        Option selected = optionById(selectedOptionId);
        if (selected == null || (isRestaurantMode() && !selectedType.equals(selected.type))) {
            selectedOptionId = null;
            binding.autoAdminCategory.setText("", false);
        } else binding.autoAdminCategory.setText(selected.name, false);
    }

    private void loadDocument() {
        db.collection(collection()).document(id).get().addOnSuccessListener(this::bindDocument)
                .addOnFailureListener(error -> failed());
    }

    @SuppressWarnings("unchecked")
    private void bindDocument(DocumentSnapshot document) {
        if (!document.exists()) { finish(); return; }
        binding.etAdminName.setText(document.getString("name"));
        if (isRestaurantMode()) {
            selectedType = value(document.getString("placeType"), isEntertainmentMode() ? Restaurant.TYPE_ENTERTAINMENT : Restaurant.TYPE_FOOD);
            setTypeText(selectedType);
            selectedOptionId = document.getString("categoryId");
            refreshOptionChoices();
            if (selectedOptionId == null) selectOptionByName(document.getString("category"));
            binding.etAdminDescription.setText(document.getString("description"));
            binding.etAdminSecondary.setText(document.getString("address"));
            binding.etAdminFourth.setText(document.getString("openTime"));
            binding.etAdminFifth.setText(document.getString("priceRange"));
            Double latitude = document.getDouble("latitude"), longitude = document.getDouble("longitude");
            binding.etAdminSixth.setText(latitude == null ? "" : String.valueOf(latitude));
            binding.etAdminSeventh.setText(longitude == null ? "" : String.valueOf(longitude));
            existingCover = value(document.getString("imageUrl"), "");
            binding.switchAdminAvailable.setChecked(
                    !"inactive".equals(document.getString("status")));
            binding.switchAdminFeatured.setChecked(Boolean.TRUE.equals(document.getBoolean("isFeatured")));
            Long featuredOrder = document.getLong("featuredOrder");
            binding.etAdminThird.setText(String.valueOf(featuredOrder == null ? 999L : featuredOrder));
            List<String> gallery = (List<String>) document.get("imageUrls");
            existingGallery.clear(); if (gallery != null) existingGallery.addAll(gallery);
            updatePriceRangeHint();
        } else if (isCategoryMode()) {
            selectedType = value(document.getString("categoryType"), isEntertainmentMode() ? Restaurant.TYPE_ENTERTAINMENT : Restaurant.TYPE_FOOD);
            setTypeText(selectedType);
            binding.etAdminSecondary.setText(document.getString("slug"));
            Long order = document.getLong("order");
            binding.etAdminThird.setText(order == null ? "0" : String.valueOf(order));
            existingCover = value(document.getString(
                    isEntertainmentMode() ? "imageUrl" : "iconUrl"), "");
            binding.switchAdminAvailable.setChecked(
                    !Boolean.FALSE.equals(document.getBoolean("active")));
        } else {
            selectedType = value(document.getString(isEntertainmentMode() ? "serviceType" : "itemType"), isEntertainmentMode() ? "service" : "food");
            setTypeText(selectedType);
            selectedOptionId = document.getString(isEntertainmentMode() ? "entertainmentId" : "restaurantId");
            refreshOptionChoices();
            binding.etAdminDescription.setText(document.getString("description"));
            binding.etAdminSecondary.setText(document.getString("category"));
            Double price = document.getDouble("price");
            binding.etAdminThird.setText(price == null ? "" : trimNumber(price));
            binding.switchAdminAvailable.setChecked(!Boolean.FALSE.equals(document.getBoolean("available")));
            existingCover = value(document.getString("imageUrl"), "");
        }
        Glide.with(this).load(existingCover).placeholder(R.drawable.ic_food_placeholder)
                .error(R.drawable.ic_food_placeholder).centerCrop().into(binding.ivAdminEntityImage);
        updateGalleryCount(); setSaving(false);
    }

    private void setTypeText(String value) {
        if (isItemMode()) {
            String label = "food".equals(value) ? "Món ăn" : "ticket".equals(value) ? "Vé"
                    : "service".equals(value) ? "Dịch vụ" : "Hoạt động";
            binding.autoAdminType.setText(label, false);
        } else binding.autoAdminType.setText(getString(Restaurant.TYPE_ENTERTAINMENT.equals(value)
                ? R.string.place_type_entertainment : R.string.place_type_food), false);
    }

    private void selectOptionByName(String name) {
        if (name == null) return;
        for (Option option : visibleOptions) if (name.trim().equalsIgnoreCase(option.name)) {
            selectedOptionId = option.id; binding.autoAdminCategory.setText(option.name, false); return;
        }
    }

    private Option optionById(String optionId) {
        if (optionId == null) return null;
        for (Option option : allOptions) if (optionId.equals(option.id)) return option;
        return null;
    }

    private void updatePriceRangeHint() {
        binding.tilAdminFifth.setHint(Restaurant.TYPE_ENTERTAINMENT.equals(selectedType)
                ? R.string.admin_ticket_price_range : R.string.admin_price_range);
    }

    private void pickCover() {
        if (saving) return;
        images.selectSingleImage(new DeviceImageUploadCoordinator.SelectionCallback() {
            @Override public void onSelected(@NonNull Uri uri) { selectedCover = uri; binding.ivAdminEntityImage.setImageURI(uri); }
            @Override public void onCancelled() { }
            @Override public void onError(int messageResId) { Toast.makeText(AdminEditEntityActivity.this, messageResId, Toast.LENGTH_SHORT).show(); }
        });
    }

    private void pickGallery() {
        if (saving || !isRestaurantMode()) return;
        images.selectMultipleImages(new DeviceImageUploadCoordinator.MultipleSelectionCallback() {
            @Override public void onSelected(@NonNull List<Uri> uris) {
                LinkedHashSet<Uri> values = new LinkedHashSet<>(selectedGallery); values.addAll(uris);
                selectedGallery.clear(); selectedGallery.addAll(values);
                if (selectedGallery.size() > 5) selectedGallery.subList(5, selectedGallery.size()).clear();
                updateGalleryCount();
            }
            @Override public void onCancelled() { }
            @Override public void onError(int messageResId) { Toast.makeText(AdminEditEntityActivity.this, messageResId, Toast.LENGTH_SHORT).show(); }
        });
    }

    private void updateGalleryCount() {
        binding.tvAdminGalleryCount.setText(getString(R.string.admin_gallery_count,
                existingGallery.size(), selectedGallery.size()));
    }

    private void save() {
        if (saving) return;
        String name = text(binding.etAdminName);
        if (name.isEmpty()) { binding.tilAdminName.setError(getString(R.string.admin_name)); return; }
        if ((isRestaurantMode() || isItemMode()) && optionById(selectedOptionId) == null) {
            binding.tilAdminCategorySelector.setError(getString(
                    isRestaurantMode() ? R.string.admin_category : R.string.admin_item_place)); return;
        }
        binding.tilAdminName.setError(null); binding.tilAdminCategorySelector.setError(null);
        if (id == null) id = db.collection(collection()).document().getId();
        setSaving(true); uploadedGallery.clear();
        if (selectedCover != null) uploadCover(name); else uploadGallery(0, name);
    }

    private ImageUploadManager.Purpose purpose() {
        if (isCategoryMode()) return ImageUploadManager.Purpose.CATEGORY;
        if (isItemMode()) return ImageUploadManager.Purpose.PLACE_ITEM;
        return ImageUploadManager.Purpose.RESTAURANT_GALLERY;
    }

    private void uploadCover(String name) {
        images.upload(selectedCover, new ImageUploadManager.UploadRequest(purpose(), id), new ImageUploadManager.Callback() {
            @Override public void onStarted() { }
            @Override public void onProgress(int percent) { showProgress(percent); }
            @Override public void onSuccess(@NonNull String url) { existingCover = url; uploadGallery(0, name); }
            @Override public void onError(int messageResId) { setSaving(false); Toast.makeText(AdminEditEntityActivity.this, messageResId, Toast.LENGTH_LONG).show(); }
        });
    }

    private void uploadGallery(int index, String name) {
        if (!isRestaurantMode() || index >= selectedGallery.size()) { writeDocument(name); return; }
        images.upload(selectedGallery.get(index), new ImageUploadManager.UploadRequest(purpose(), id), new ImageUploadManager.Callback() {
            @Override public void onStarted() { }
            @Override public void onProgress(int percent) { showProgress(percent); }
            @Override public void onSuccess(@NonNull String url) { uploadedGallery.add(url); uploadGallery(index + 1, name); }
            @Override public void onError(int messageResId) { setSaving(false); Toast.makeText(AdminEditEntityActivity.this, messageResId, Toast.LENGTH_LONG).show(); }
        });
    }

    private void writeDocument(String name) {
        Map<String, Object> data = new HashMap<>(); data.put("name", name);
        data.put("updatedAt", FieldValue.serverTimestamp());
        if (creating) data.put("createdAt", FieldValue.serverTimestamp());
        if (isRestaurantMode()) {
            Option category = optionById(selectedOptionId);
            String address = text(binding.etAdminSecondary);
            if (!isEntertainmentMode()) data.put("placeType", selectedType);
            data.put("categoryId", category.id);
            data.put("category", category.name); data.put("description", text(binding.etAdminDescription));
            data.put("address", address); data.put("openTime", text(binding.etAdminFourth));
            data.put("priceRange", text(binding.etAdminFifth));
            data.put("searchKeywords", name + " " + address + " " + category.name + " Huế");
            Double latitude = number(binding.etAdminSixth), longitude = number(binding.etAdminSeventh);
            if (latitude != null && latitude >= -90 && latitude <= 90) data.put("latitude", latitude);
            if (longitude != null && longitude >= -180 && longitude <= 180) data.put("longitude", longitude);
            if (!existingCover.isEmpty()) data.put("imageUrl", existingCover);
            LinkedHashSet<String> gallery = new LinkedHashSet<>(existingGallery); gallery.addAll(uploadedGallery);
            if (!existingCover.isEmpty()) gallery.add(existingCover);
            data.put("imageUrls", new ArrayList<>(gallery));
            data.put("status", binding.switchAdminAvailable.isChecked() ? "active" : "inactive");
            data.put("isFeatured", binding.switchAdminFeatured.isChecked());
            Long featuredOrder = longNumber(binding.etAdminThird);
            data.put("featuredOrder", featuredOrder == null ? 999L : featuredOrder);
            if (creating) { data.put("rating", 0d); data.put("reviewCount", 0L); }
        } else if (isCategoryMode()) {
            data.put("slug", text(binding.etAdminSecondary).toLowerCase(Locale.ROOT));
            Long order = longNumber(binding.etAdminThird); data.put("order", order == null ? 0L : order);
            if (!isEntertainmentMode()) data.put("categoryType", selectedType);
            if (!existingCover.isEmpty()) data.put(
                    isEntertainmentMode() ? "imageUrl" : "iconUrl", existingCover);
            data.put("active", binding.switchAdminAvailable.isChecked());
        } else {
            data.put(isEntertainmentMode() ? "entertainmentId" : "restaurantId", selectedOptionId);
            data.put("description", text(binding.etAdminDescription));
            data.put("category", text(binding.etAdminSecondary));
            data.put(isEntertainmentMode() ? "serviceType" : "itemType", selectedType);
            data.put("price", number(binding.etAdminThird));
            data.put("available", binding.switchAdminAvailable.isChecked());
            if (!existingCover.isEmpty()) data.put("imageUrl", existingCover);
        }
        db.collection(collection()).document(id).set(data, SetOptions.merge()).addOnSuccessListener(unused -> {
            Toast.makeText(this, R.string.admin_saved, Toast.LENGTH_SHORT).show(); finish();
        }).addOnFailureListener(error -> { setSaving(false); failed(); });
    }

    private String collection() {
        if (AdminManagementActivity.ENTERTAINMENTS.equals(mode)) return "entertainments";
        if (AdminManagementActivity.ENTERTAINMENT_CATEGORIES.equals(mode)) return "entertainmentCategories";
        if (AdminManagementActivity.ENTERTAINMENT_SERVICES.equals(mode)) return "entertainmentServices";
        return isRestaurantMode() ? "Restaurants" : isCategoryMode() ? "categories" : "menuItems";
    }

    private void setSaving(boolean value) {
        saving = value; binding.btnAdminSave.setEnabled(!value); binding.btnAdminChooseCover.setEnabled(!value);
        binding.btnAdminChooseGallery.setEnabled(!value); binding.autoAdminType.setEnabled(!value);
        binding.autoAdminCategory.setEnabled(!value); binding.tvAdminEditProgress.setVisibility(value ? View.VISIBLE : View.GONE);
    }

    private void showProgress(int percent) { binding.tvAdminEditProgress.setText(getString(R.string.admin_upload_progress, percent)); }
    private void failed() { setSaving(false); Toast.makeText(this, R.string.admin_save_failed, Toast.LENGTH_LONG).show(); }
    private static String text(android.widget.EditText editText) { return editText.getText() == null ? "" : editText.getText().toString().trim(); }
    private static String value(String value, String fallback) { return value == null || value.trim().isEmpty() ? fallback : value.trim(); }
    private static Double number(android.widget.EditText editText) { try { return Double.parseDouble(text(editText)); } catch (RuntimeException ignored) { return null; } }
    private static Long longNumber(android.widget.EditText editText) { try { return Long.parseLong(text(editText)); } catch (RuntimeException ignored) { return null; } }
    private static String trimNumber(Double value) { return value != null && value == Math.rint(value) ? String.valueOf(value.longValue()) : String.valueOf(value); }

    private static final class Option {
        final String id, name, type;
        Option(String id, String name, String type) { this.id = id; this.name = name; this.type = type; }
    }
}
