package com.example.app_review_food;

import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/** Single source of truth for edge-to-edge and safe system/IME insets. */
public abstract class HueFoodActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarContrastEnforced(false);

        boolean darkMode = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(
                getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(!darkMode);
        controller.setAppearanceLightNavigationBars(!darkMode);
        super.onCreate(savedInstanceState);
    }

    @Override
    public void setContentView(int layoutResID) {
        super.setContentView(layoutResID);
        applyInsetsToContentRoot();
    }

    @Override
    public void setContentView(View view) {
        super.setContentView(view);
        applySafeInsets(view);
    }

    @Override
    public void setContentView(View view, ViewGroup.LayoutParams params) {
        super.setContentView(view, params);
        applySafeInsets(view);
    }

    private void applyInsetsToContentRoot() {
        ViewGroup content = findViewById(android.R.id.content);
        if (content != null && content.getChildCount() > 0) {
            applySafeInsets(content.getChildAt(0));
        }
    }

    public static void applySafeInsets(View root) {
        final int initialLeft = root.getPaddingLeft();
        final int initialTop = root.getPaddingTop();
        final int initialRight = root.getPaddingRight();
        final int initialBottom = root.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets systemBars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            int safeBottom = Math.max(systemBars.bottom, ime.bottom);
            // Padding keeps the root/background full-screen. Applying these insets as root
            // margins shrinks the whole window and exposes a bottom gap on gesture-nav devices.
            view.setPadding(
                    initialLeft + systemBars.left,
                    initialTop + systemBars.top,
                    initialRight + systemBars.right,
                    initialBottom + safeBottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    /**
     * Keeps the final scroll item above an overlay bottom navigation bar and removes the
     * navigation bar while the IME is visible. The root already owns system-bar insets;
     * this method only adds the measured app navigation height and a small breathing space.
     */
    protected final void protectScrollableContentFromBottomNavigation(
            View scrollableContent, View bottomNavigation) {
        final int left = scrollableContent.getPaddingLeft();
        final int top = scrollableContent.getPaddingTop();
        final int right = scrollableContent.getPaddingRight();
        final int bottom = scrollableContent.getPaddingBottom();
        final int navLeft = bottomNavigation.getPaddingLeft();
        final int navTop = bottomNavigation.getPaddingTop();
        final int navRight = bottomNavigation.getPaddingRight();
        final int navBottom = bottomNavigation.getPaddingBottom();
        final int spacing = Math.round(8f * getResources().getDisplayMetrics().density);
        ViewGroup activityContent = findViewById(android.R.id.content);
        final View contentRoot = activityContent != null && activityContent.getChildCount() > 0
                ? activityContent.getChildAt(0) : null;
        final int rootInitialBottom = contentRoot == null ? 0 : contentRoot.getPaddingBottom();
        boolean constrainedAboveNavigation = false;
        if (scrollableContent.getLayoutParams()
                instanceof androidx.constraintlayout.widget.ConstraintLayout.LayoutParams) {
            androidx.constraintlayout.widget.ConstraintLayout.LayoutParams params =
                    (androidx.constraintlayout.widget.ConstraintLayout.LayoutParams)
                            scrollableContent.getLayoutParams();
            constrainedAboveNavigation = params.bottomToTop == bottomNavigation.getId();
        }
        final boolean contentAlreadyAboveNavigation = constrainedAboveNavigation;

        ViewCompat.setOnApplyWindowInsetsListener(scrollableContent, (view, insets) -> {
            boolean imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
            bottomNavigation.setVisibility(imeVisible ? View.GONE : View.VISIBLE);
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            bottomNavigation.setPadding(navLeft, navTop, navRight,
                    navBottom + (imeVisible ? 0 : systemBars.bottom));
            if (!imeVisible && contentRoot != null) {
                contentRoot.setPadding(contentRoot.getPaddingLeft(), contentRoot.getPaddingTop(),
                        contentRoot.getPaddingRight(), rootInitialBottom);
            }
            int navigationHeight = imeVisible || contentAlreadyAboveNavigation
                    ? 0 : bottomNavigation.getHeight();
            view.setPadding(left, top, right, bottom + navigationHeight + spacing);
            return insets;
        });
        bottomNavigation.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (b - t != oldB - oldT) ViewCompat.requestApplyInsets(scrollableContent);
        });
        ViewCompat.requestApplyInsets(scrollableContent);
    }
}
