package com.hellowin10.deepreboot;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.appcompat.app.AppCompatDelegate;

import com.google.android.material.color.DynamicColors;

/** Persisted Material 3 dynamic-color and light/dark settings. */
final class ThemeManager {

    private static final String PREFS = "deep_reboot_prefs";
    private static final String KEY_DYNAMIC = "dynamic_color";
    private static final String KEY_THEME_MODE = "theme_mode";

    static final String MODE_SYSTEM = "system";
    static final String MODE_LIGHT = "light";
    static final String MODE_DARK = "dark";

    private ThemeManager() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean isDynamicEnabled(Context context) {
        return Build.VERSION.SDK_INT >= 31
                && prefs(context).getBoolean(KEY_DYNAMIC, true);
    }

    static boolean isDynamicAvailable() {
        return Build.VERSION.SDK_INT >= 31 && DynamicColors.isDynamicColorAvailable();
    }

    static void setDynamicEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_DYNAMIC, enabled).apply();
    }

    static String getThemeMode(Context context) {
        String mode = prefs(context).getString(KEY_THEME_MODE, MODE_SYSTEM);
        if (MODE_LIGHT.equals(mode) || MODE_DARK.equals(mode)) {
            return mode;
        }
        return MODE_SYSTEM;
    }

    static void setThemeMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_THEME_MODE, mode).apply();
    }

    static int nightModeFor(String mode) {
        if (MODE_LIGHT.equals(mode)) {
            return AppCompatDelegate.MODE_NIGHT_NO;
        }
        if (MODE_DARK.equals(mode)) {
            return AppCompatDelegate.MODE_NIGHT_YES;
        }
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }

    /**
     * Must be called before super.onCreate() in an Activity.
     */
    static void apply(Activity activity) {
        applyNightMode(activity);
        activity.setTheme(R.style.Theme_DeepReboot);
    }

    /**
     * Dynamic color is applied after the Activity theme and AppCompat night
     * mode are initialized. When it is off or unavailable, the base blue
     * theme is used.
     */
    static void applyColors(Activity activity) {
        if (isDynamicEnabled(activity) && isDynamicAvailable()) {
            DynamicColors.applyToActivityIfAvailable(activity);
        }
    }

    private static void applyNightMode(Context context) {
        int desired = nightModeFor(getThemeMode(context));
        if (AppCompatDelegate.getDefaultNightMode() != desired) {
            AppCompatDelegate.setDefaultNightMode(desired);
        }
    }
}
