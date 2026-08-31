package com.example.app_review_food;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

public class FoodFinderApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        int mode = getSharedPreferences("app_settings", MODE_PRIVATE).getInt(
                "night_mode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        AppCompatDelegate.setDefaultNightMode(mode);
    }
}
