package com.example.app_review_food;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertEquals;

import android.content.Context;
import android.content.Intent;
import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ContextThemeWrapper;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicReference;

/** Guards the Admin dashboard against runtime-only theme/animator inflation failures. */
@RunWith(AndroidJUnit4.class)
public class AdminLayoutInflationTest {
    @Test
    public void activityAdminLayoutInflatesOnDevice() {
        Context context = new ContextThemeWrapper(
                InstrumentationRegistry.getInstrumentation().getTargetContext(),
                R.style.Theme_AppReviewFood);
        AtomicReference<View> root = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() ->
                root.set(LayoutInflater.from(context).inflate(R.layout.activity_admin, null, false)));
        assertNotNull(root.get());
        assertEquals(View.VISIBLE, root.get().findViewById(R.id.cardManageRestaurants).getVisibility());
        assertEquals(View.VISIBLE, root.get().findViewById(R.id.cardManageEntertainments).getVisibility());
        assertEquals(View.GONE, root.get().findViewById(R.id.cardManageItems).getVisibility());
        assertEquals(View.GONE, root.get().findViewById(R.id.cardManageEntertainmentServices).getVisibility());
    }

    @Test
    public void adminActivityStartsWithoutInflateCrash() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent intent = new Intent(context, AdminActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity activity = InstrumentationRegistry.getInstrumentation().startActivitySync(intent);
        assertNotNull(activity);
        activity.finish();
    }

    @Test
    public void adminSectionLayoutsInflateOnDevice() {
        Context context = new ContextThemeWrapper(
                InstrumentationRegistry.getInstrumentation().getTargetContext(),
                R.style.Theme_AppReviewFood);
        AtomicReference<View> section = new AtomicReference<>();
        AtomicReference<View> item = new AtomicReference<>();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            section.set(LayoutInflater.from(context).inflate(
                    R.layout.activity_admin_management, null, false));
            item.set(LayoutInflater.from(context).inflate(
                    R.layout.item_admin_section, null, false));
        });
        assertNotNull(section.get());
        assertNotNull(item.get());
    }

    @Test
    public void bothAdminSectionModesStartWithoutCrash() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Activity food = InstrumentationRegistry.getInstrumentation().startActivitySync(
                AdminSectionActivity.intent(context, AdminSectionActivity.TYPE_FOOD)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        assertNotNull(food);
        food.finish();
        Activity entertainment = InstrumentationRegistry.getInstrumentation().startActivitySync(
                AdminSectionActivity.intent(context, AdminSectionActivity.TYPE_ENTERTAINMENT)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        assertNotNull(entertainment);
        entertainment.finish();
    }
}
