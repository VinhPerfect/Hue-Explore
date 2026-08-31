package com.example.app_review_food;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.example.app_review_food.databinding.ActivityAboutBinding;

public class AboutActivity extends HueFoodActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ActivityAboutBinding binding = ActivityAboutBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.toolbarAbout.setNavigationOnClickListener(v -> finish());
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            binding.tvAboutVersion.setText(getString(R.string.about_version, info.versionName));
        } catch (PackageManager.NameNotFoundException error) {
            binding.tvAboutVersion.setText("");
        }
    }
}
