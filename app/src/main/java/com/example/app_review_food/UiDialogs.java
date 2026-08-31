package com.example.app_review_food;

import android.app.Activity;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public final class UiDialogs {
    private UiDialogs() { }

    public static void showDestructive(Activity activity, int title, int message,
                                       int positiveLabel, Runnable action) {
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(positiveLabel, (ignored, which) -> action.run())
                .create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setTextColor(activity.getColor(R.color.error)));
        dialog.show();
    }
}
