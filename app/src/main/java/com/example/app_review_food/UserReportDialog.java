package com.example.app_review_food;

import android.app.Activity;
import android.content.Intent;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import com.example.app_review_food.auth.LoginActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

final class UserReportDialog {
    private UserReportDialog() { }

    static void show(Activity activity, String targetId, String targetType) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Toast.makeText(activity, R.string.report_login_required, Toast.LENGTH_SHORT).show();
            activity.startActivity(new Intent(activity, LoginActivity.class));
            return;
        }
        String[] reasons = activity.getResources().getStringArray(R.array.report_reasons);
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.report_title)
                .setItems(reasons, (dialog, which) -> {
                    if (which == reasons.length - 1) showOther(activity, user, targetId, targetType);
                    else submit(activity, user, targetId, targetType, reasons[which]);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private static void showOther(Activity activity, FirebaseUser user,
                                  String targetId, String targetType) {
        EditText input = new EditText(activity);
        input.setHint(R.string.report_other_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.report_reason_other)
                .setView(input)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.send, (dialog, which) -> {
                    String value = input.getText() == null ? "" : input.getText().toString().trim();
                    if (value.isEmpty()) value = activity.getString(R.string.report_reason_other);
                    submit(activity, user, targetId, targetType, value);
                }).show();
    }

    private static void submit(Activity activity, FirebaseUser user,
                               String targetId, String targetType, String reason) {
        if (targetId == null || targetId.trim().isEmpty()) return;
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("reports").whereEqualTo("reporterId", user.getUid()).get()
                .addOnSuccessListener(snapshot -> {
                    for (DocumentSnapshot document : snapshot.getDocuments()) {
                        if ("pending".equals(document.getString("status"))
                                && targetId.equals(document.getString("targetId"))
                                && targetType.equals(document.getString("targetType"))) {
                            Toast.makeText(activity, R.string.report_already_pending,
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                    }
                    Map<String, Object> report = new HashMap<>();
                    report.put("reporterId", user.getUid());
                    report.put("targetId", targetId);
                    report.put("targetType", targetType);
                    report.put("reason", reason);
                    report.put("status", "pending");
                    report.put("createdAt", FieldValue.serverTimestamp());
                    report.put("updatedAt", FieldValue.serverTimestamp());
                    db.collection("reports").add(report)
                            .addOnSuccessListener(unused -> Toast.makeText(activity,
                                    R.string.report_sent, Toast.LENGTH_SHORT).show())
                            .addOnFailureListener(error -> Toast.makeText(activity,
                                    R.string.report_failed, Toast.LENGTH_SHORT).show());
                })
                .addOnFailureListener(error -> Toast.makeText(activity,
                        R.string.report_failed, Toast.LENGTH_SHORT).show());
    }
}
