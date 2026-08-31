package com.example.app_review_food;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.app_review_food.databinding.ActivityProfileListBinding;
import com.example.app_review_food.model.Restaurant;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ViewHistoryActivity extends HueFoodActivity {
    private static final String TAG = "ViewHistoryActivity";
    private ActivityProfileListBinding binding;
    private RestaurantAdapter adapter;
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private List<DocumentSnapshot> historyDocuments = new ArrayList<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); binding = ActivityProfileListBinding.inflate(getLayoutInflater()); setContentView(binding.getRoot());
        binding.toolbar.setTitle(R.string.drawer_history); binding.toolbar.setNavigationOnClickListener(v -> finish());
        binding.toolbar.inflateMenu(R.menu.menu_history);
        binding.ivEmptyState.setImageResource(R.drawable.ic_schedule);
        binding.tvEmptySubtitle.setText(R.string.history_empty_subtitle);
        binding.toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.actionClearHistory) { confirmClearHistory(); return true; }
            return false;
        });
        adapter = new RestaurantAdapter(restaurant -> {
            Intent intent = new Intent(this, RestaurantDetailActivity.class);
            intent.putExtra(RestaurantDetailActivity.EXTRA_RESTAURANT, restaurant); startActivity(intent);
        });
        binding.rvItems.setLayoutManager(new LinearLayoutManager(this)); binding.rvItems.setAdapter(adapter);
    }

    @Override protected void onStart() { super.onStart(); loadHistory(); }

    private void loadHistory() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser(); if (user == null) { finish(); return; }
        binding.progressList.setVisibility(View.VISIBLE); binding.layoutEmpty.setVisibility(View.GONE);
        db.collection("viewHistory").whereEqualTo("userId", user.getUid()).get()
                .addOnSuccessListener(snapshot -> {
                    historyDocuments = new ArrayList<>(snapshot.getDocuments());
                    historyDocuments.sort(Comparator.comparing(this::viewedAt,
                            Comparator.nullsLast(Comparator.reverseOrder())));
                    if (historyDocuments.isEmpty()) { showEmpty(); return; }
                    List<String> restaurantIds = new ArrayList<>();
                    List<String> entertainmentIds = new ArrayList<>();
                    for (DocumentSnapshot item : historyDocuments) {
                        String type = item.getString("targetType");
                        String id = item.getString("targetId");
                        if (id == null) id = item.getString("restaurantId");
                        if (id == null) continue;
                        if (Restaurant.TYPE_ENTERTAINMENT.equals(type)) {
                            if (!entertainmentIds.contains(id)) entertainmentIds.add(id);
                        } else if (Restaurant.TYPE_FOOD.equals(type)) {
                            if (!restaurantIds.contains(id)) restaurantIds.add(id);
                        } else {
                            // Older history documents only stored restaurantId. Query both sources,
                            // then prefer Entertainment when reconstructing the row.
                            if (!restaurantIds.contains(id)) restaurantIds.add(id);
                            if (!entertainmentIds.contains(id)) entertainmentIds.add(id);
                        }
                    }
                    if (restaurantIds.isEmpty() && entertainmentIds.isEmpty()) { showEmpty(); return; }
                    List<HistoryQuery> queries = new ArrayList<>();
                    addHistoryQueries(queries, "Restaurants", restaurantIds, Restaurant.TYPE_FOOD);
                    addHistoryQueries(queries, "entertainments", entertainmentIds,
                            Restaurant.TYPE_ENTERTAINMENT);
                    List<Task<QuerySnapshot>> tasks = new ArrayList<>();
                    for (HistoryQuery query : queries) tasks.add(query.task);
                    Tasks.whenAllSuccess(tasks).addOnSuccessListener(results -> {
                        Map<String, Restaurant> byId = new HashMap<>();
                        for (int index = 0; index < results.size(); index++) {
                            Object result = results.get(index);
                            HistoryQuery query = queries.get(index);
                            QuerySnapshot restaurants = (QuerySnapshot) result;
                            for (DocumentSnapshot doc : restaurants.getDocuments()) {
                                Restaurant restaurant = doc.toObject(Restaurant.class);
                                if (restaurant != null) {
                                    restaurant.setId(doc.getId());
                                    restaurant.setPlaceType(query.placeType);
                                    byId.put(query.placeType + "|" + doc.getId(), restaurant);
                                }
                            }
                        }
                        List<Restaurant> ordered = new ArrayList<>();
                        for (DocumentSnapshot history : historyDocuments) {
                            String type = history.getString("targetType");
                            String id = history.getString("targetId");
                            if (id == null) id = history.getString("restaurantId");
                            Restaurant restaurant;
                            if (Restaurant.TYPE_ENTERTAINMENT.equals(type)) {
                                restaurant = byId.get(Restaurant.TYPE_ENTERTAINMENT + "|" + id);
                            } else if (Restaurant.TYPE_FOOD.equals(type)) {
                                restaurant = byId.get(Restaurant.TYPE_FOOD + "|" + id);
                            } else {
                                restaurant = byId.get(Restaurant.TYPE_ENTERTAINMENT + "|" + id);
                                if (restaurant == null) {
                                    restaurant = byId.get(Restaurant.TYPE_FOOD + "|" + id);
                                }
                            }
                            if (restaurant != null) ordered.add(restaurant);
                        }
                        binding.progressList.setVisibility(View.GONE); adapter.submitList(ordered);
                        if (ordered.isEmpty()) showEmpty();
                    }).addOnFailureListener(this::showError);
                }).addOnFailureListener(this::showError);
    }

    private void addHistoryQueries(List<HistoryQuery> queries, String collection,
                                   List<String> ids, String placeType) {
        for (int start = 0; start < ids.size(); start += 30) {
            int end = Math.min(start + 30, ids.size());
            queries.add(new HistoryQuery(placeType, db.collection(collection)
                    .whereIn(FieldPath.documentId(), ids.subList(start, end)).get()));
        }
    }

    private static final class HistoryQuery {
        final String placeType;
        final Task<QuerySnapshot> task;
        HistoryQuery(String placeType, Task<QuerySnapshot> task) {
            this.placeType = placeType;
            this.task = task;
        }
    }

    private Timestamp viewedAt(DocumentSnapshot doc) { return doc.getTimestamp("viewedAt"); }
    private void confirmClearHistory() {
        if (historyDocuments.isEmpty()) return;
        UiDialogs.showDestructive(this, R.string.history_clear, R.string.history_clear_confirm,
                R.string.history_clear, this::clearHistory);
    }
    private void clearHistory() {
        com.google.firebase.firestore.WriteBatch batch = db.batch();
        for (DocumentSnapshot doc : historyDocuments) batch.delete(doc.getReference());
        batch.commit().addOnSuccessListener(unused -> { historyDocuments.clear(); adapter.submitList(new ArrayList<>()); showEmpty(); })
                .addOnFailureListener(this::showError);
    }
    private void showEmpty() { binding.progressList.setVisibility(View.GONE); binding.tvEmpty.setText(R.string.history_empty); binding.tvEmptySubtitle.setText(R.string.history_empty_subtitle); binding.layoutEmpty.setVisibility(View.VISIBLE); }
    private void showError(Exception error) { Log.e(TAG, "History error", error); binding.progressList.setVisibility(View.GONE); binding.tvEmpty.setText(R.string.history_error); binding.tvEmptySubtitle.setText(R.string.common_try_again_later); binding.layoutEmpty.setVisibility(View.VISIBLE); Toast.makeText(this, R.string.history_error, Toast.LENGTH_LONG).show(); }
}
