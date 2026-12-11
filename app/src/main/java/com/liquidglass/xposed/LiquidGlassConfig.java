package com.liquidglass.xposed;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import de.robv.android.xposed.XSharedPreferences;

public class LiquidGlassConfig {
    public static final String PACKAGE_NAME = "com.liquidglass.xposed";
    public static final String PREFS_NAME = "liquid_glass_prefs";
    public static final String ACTION_CONFIG_CHANGED = "com.liquidglass.xposed.CONFIG_CHANGED";

    public static final String KEY_BLUR_RADIUS = "blur_radius";
    public static final String KEY_GLASS_OPACITY = "glass_opacity";
    public static final String KEY_SPECULAR_INTENSITY = "specular_intensity";
    public static final String KEY_CORNER_RADIUS = "corner_radius";
    public static final String KEY_REFRACTION_ENABLED = "refraction_enabled";
    public static final String KEY_HOOK_NOTIFICATIONS = "hook_notifications";
    public static final String KEY_HOOK_QS = "hook_qs";
    public static final String KEY_HOOK_LOCKSCREEN = "hook_lockscreen";
    public static final String KEY_HOOK_VOLUME = "hook_volume";
    public static final String KEY_HOOK_DIALOGS = "hook_dialogs";
    public static final String KEY_HOOK_DOCK = "hook_dock";
    public static final String KEY_HOOK_SETTINGS = "hook_settings";
    public static final String KEY_ICON_ANIMATIONS = "icon_animations";
    public static final String KEY_ICON_ANIM_STYLE = "icon_anim_style";
    public static final String KEY_GLASS_TINT = "glass_tint";
    public static final String KEY_ADAPTIVE_TINT = "adaptive_tint";
    public static final String KEY_GYRO_SHIMMER = "gyro_shimmer";
    public static final String KEY_GLASS_ICONS = "glass_icons";
    public static final String KEY_CC_LENS_BEVEL = "cc_lens_bevel";
    public static final String KEY_CC_ICON_COLOR = "cc_icon_color";
    public static final String KEY_SAFETY_WATCHDOG = "safety_watchdog";
    public static final String KEY_PRESET = "preset_style";
    public static final String KEY_CUSTOM_RGB = "custom_rgb";
    public static final String KEY_AI_ADAPTIVE_MODE = "ai_adaptive_mode";
    public static final String KEY_TARGET_FPS = "target_fps";
    public static final String KEY_DISPLAY_REFRESH_HZ = "display_refresh_hz";
    public static final String KEY_APP_LANGUAGE = "app_language";

    public int blurRadius = 44;
    public int glassOpacity = 6;
    public int specularIntensity = 94;
    public int cornerRadiusDp = 28;
    public boolean refractionEnabled = true;

    public boolean hookNotifications = true;
    public boolean hookQuickSettings = true;
    public boolean hookLockscreen = true;
    public boolean hookVolumePanel = true;
    public boolean hookDialogs = true;
    public boolean hookLauncherDock = true;
    public boolean hookSettings = true;
    public boolean iconAnimations = true;
    public String iconAnimStyle = "spring_bounce";
    public String glassTint = "crystal";
    public boolean adaptiveTint = true;
    public boolean gyroShimmer = true;
    public boolean glassIcons = true;
    public boolean ccLensBevel = true;
    public String ccIconColor = "original";
    public volatile int adaptiveColorRgb = 0;
    public int customColorRgb = Color.rgb(56, 189, 255);
    public boolean safetyWatchdog = true;
    public String presetStyle = "ios_clear";
    public boolean aiAdaptiveMode = true;
    public int targetFps = 0;
    public int displayRefreshHz = 0;
    // "auto" | "en" | "ar"
    public String appLanguage = "auto";

    private XSharedPreferences xPrefs;
    private long lastReloadMs = 0L;

    public static LiquidGlassConfig createForXposed() {
        LiquidGlassConfig config = new LiquidGlassConfig();
        try {
            config.xPrefs = new XSharedPreferences(PACKAGE_NAME, PREFS_NAME);
            config.xPrefs.makeWorldReadable();
            config.reloadIfNeeded(true);
        } catch (Throwable ignored) {
        }
        return config;
    }

    public static LiquidGlassConfig fromContext(Context context) {
        LiquidGlassConfig config = new LiquidGlassConfig();
        SharedPreferences prefs = openReadablePrefs(context);
        if (prefs != null) {
            config.readFrom(prefs);
        }
        return config;
    }

    @SuppressWarnings("deprecation")
    public static SharedPreferences openReadablePrefs(Context context) {
        try {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_WORLD_READABLE);
        } catch (SecurityException e) {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        }
    }

    public synchronized void reloadIfNeeded(boolean force) {
        if (xPrefs == null) return;
        long now = System.currentTimeMillis();
        if (!force && (now - lastReloadMs) < 2000L) return;
        lastReloadMs = now;
        try {
            if (!force && !xPrefs.hasFileChanged()) return;
            xPrefs.reload();
            readFrom(xPrefs);
        } catch (Throwable ignored) {
        }
    }

    public int configSignature() {
        int h = blurRadius;
        h = 31 * h + glassOpacity;
        h = 31 * h + specularIntensity;
        h = 31 * h + cornerRadiusDp;
        h = 31 * h + (refractionEnabled ? 1 : 0);
        h = 31 * h + (glassTint != null ? glassTint.hashCode() : 0);
        h = 31 * h + (adaptiveTint ? 1 : 0);
        h = 31 * h + (gyroShimmer ? 1 : 0);
        h = 31 * h + (glassIcons ? 1 : 0);
        h = 31 * h + (ccLensBevel ? 1 : 0);
        h = 31 * h + (ccIconColor != null ? ccIconColor.hashCode() : 0);
        h = 31 * h + (adaptiveTint ? adaptiveColorRgb : 0);
        h = 31 * h + customColorRgb;
        h = 31 * h + (presetStyle != null ? presetStyle.hashCode() : 0);
        h = 31 * h + (aiAdaptiveMode ? 1 : 0);
        h = 31 * h + targetFps;
        h = 31 * h + displayRefreshHz;
        h = 31 * h + (hookSettings ? 1 : 0);
        return h;
    }

    public void readFrom(SharedPreferences prefs) {
        blurRadius = prefs.getInt(KEY_BLUR_RADIUS, 44);
        glassOpacity = prefs.getInt(KEY_GLASS_OPACITY, 6);
        specularIntensity = prefs.getInt(KEY_SPECULAR_INTENSITY, 94);
        cornerRadiusDp = prefs.getInt(KEY_CORNER_RADIUS, 28);
        refractionEnabled = prefs.getBoolean(KEY_REFRACTION_ENABLED, true);
        hookNotifications = prefs.getBoolean(KEY_HOOK_NOTIFICATIONS, true);
        hookQuickSettings = prefs.getBoolean(KEY_HOOK_QS, true);
        hookLockscreen = prefs.getBoolean(KEY_HOOK_LOCKSCREEN, true);
        hookVolumePanel = prefs.getBoolean(KEY_HOOK_VOLUME, true);
        hookDialogs = prefs.getBoolean(KEY_HOOK_DIALOGS, true);
        hookLauncherDock = prefs.getBoolean(KEY_HOOK_DOCK, true);
        hookSettings = prefs.getBoolean(KEY_HOOK_SETTINGS, true);
        iconAnimations = prefs.getBoolean(KEY_ICON_ANIMATIONS, true);
        iconAnimStyle = prefs.getString(KEY_ICON_ANIM_STYLE, "spring_bounce");
        glassTint = prefs.getString(KEY_GLASS_TINT, "crystal");
        adaptiveTint = prefs.getBoolean(KEY_ADAPTIVE_TINT, true);
        gyroShimmer = prefs.getBoolean(KEY_GYRO_SHIMMER, true);
        glassIcons = prefs.getBoolean(KEY_GLASS_ICONS, true);
        ccLensBevel = prefs.getBoolean(KEY_CC_LENS_BEVEL, true);
        ccIconColor = prefs.getString(KEY_CC_ICON_COLOR, "original");
        customColorRgb = prefs.getInt(KEY_CUSTOM_RGB, Color.rgb(56, 189, 255));
        safetyWatchdog = prefs.getBoolean(KEY_SAFETY_WATCHDOG, true);
        presetStyle = prefs.getString(KEY_PRESET, "ios_clear");
        aiAdaptiveMode = prefs.getBoolean(KEY_AI_ADAPTIVE_MODE, true);
        targetFps = prefs.getInt(KEY_TARGET_FPS, 0);
        displayRefreshHz = prefs.getInt(KEY_DISPLAY_REFRESH_HZ, 0);
        appLanguage = prefs.getString(KEY_APP_LANGUAGE, "auto");
        if (targetFps == 144) {
            if (displayRefreshHz == 0) displayRefreshHz = 144;
            targetFps = 120;
        }
    }

    public synchronized void readFromIntent(Intent intent) {
        if (intent == null) return;
        lastReloadMs = System.currentTimeMillis();
        blurRadius = intent.getIntExtra(KEY_BLUR_RADIUS, blurRadius);
        glassOpacity = intent.getIntExtra(KEY_GLASS_OPACITY, glassOpacity);
        specularIntensity = intent.getIntExtra(KEY_SPECULAR_INTENSITY, specularIntensity);
        cornerRadiusDp = intent.getIntExtra(KEY_CORNER_RADIUS, cornerRadiusDp);
        refractionEnabled = intent.getBooleanExtra(KEY_REFRACTION_ENABLED, refractionEnabled);
        hookNotifications = intent.getBooleanExtra(KEY_HOOK_NOTIFICATIONS, hookNotifications);
        hookQuickSettings = intent.getBooleanExtra(KEY_HOOK_QS, hookQuickSettings);
        hookLockscreen = intent.getBooleanExtra(KEY_HOOK_LOCKSCREEN, hookLockscreen);
        hookVolumePanel = intent.getBooleanExtra(KEY_HOOK_VOLUME, hookVolumePanel);
        hookDialogs = intent.getBooleanExtra(KEY_HOOK_DIALOGS, hookDialogs);
        hookLauncherDock = intent.getBooleanExtra(KEY_HOOK_DOCK, hookLauncherDock);
        hookSettings = intent.getBooleanExtra(KEY_HOOK_SETTINGS, hookSettings);
        iconAnimations = intent.getBooleanExtra(KEY_ICON_ANIMATIONS, iconAnimations);
        String anim = intent.getStringExtra(KEY_ICON_ANIM_STYLE);
        if (anim != null) iconAnimStyle = anim;
        String tint = intent.getStringExtra(KEY_GLASS_TINT);
        if (tint != null) glassTint = tint;
        adaptiveTint = intent.getBooleanExtra(KEY_ADAPTIVE_TINT, adaptiveTint);
        gyroShimmer = intent.getBooleanExtra(KEY_GYRO_SHIMMER, gyroShimmer);
        glassIcons = intent.getBooleanExtra(KEY_GLASS_ICONS, glassIcons);
        ccLensBevel = intent.getBooleanExtra(KEY_CC_LENS_BEVEL, ccLensBevel);
        String iconCol = intent.getStringExtra(KEY_CC_ICON_COLOR);
        if (iconCol != null) ccIconColor = iconCol;
        customColorRgb = intent.getIntExtra(KEY_CUSTOM_RGB, customColorRgb);
        safetyWatchdog = intent.getBooleanExtra(KEY_SAFETY_WATCHDOG, safetyWatchdog);
        String preset = intent.getStringExtra(KEY_PRESET);
        if (preset != null) presetStyle = preset;
        aiAdaptiveMode = intent.getBooleanExtra(KEY_AI_ADAPTIVE_MODE, aiAdaptiveMode);
        targetFps = intent.getIntExtra(KEY_TARGET_FPS, targetFps);
        displayRefreshHz = intent.getIntExtra(KEY_DISPLAY_REFRESH_HZ, displayRefreshHz);
    }

    public Intent toIntent() {
        Intent i = new Intent(ACTION_CONFIG_CHANGED);
        i.putExtra(KEY_BLUR_RADIUS, blurRadius);
        i.putExtra(KEY_GLASS_OPACITY, glassOpacity);
        i.putExtra(KEY_SPECULAR_INTENSITY, specularIntensity);
        i.putExtra(KEY_CORNER_RADIUS, cornerRadiusDp);
        i.putExtra(KEY_REFRACTION_ENABLED, refractionEnabled);
        i.putExtra(KEY_HOOK_NOTIFICATIONS, hookNotifications);
        i.putExtra(KEY_HOOK_QS, hookQuickSettings);
        i.putExtra(KEY_HOOK_LOCKSCREEN, hookLockscreen);
        i.putExtra(KEY_HOOK_VOLUME, hookVolumePanel);
        i.putExtra(KEY_HOOK_DIALOGS, hookDialogs);
        i.putExtra(KEY_HOOK_DOCK, hookLauncherDock);
        i.putExtra(KEY_HOOK_SETTINGS, hookSettings);
        i.putExtra(KEY_ICON_ANIMATIONS, iconAnimations);
        i.putExtra(KEY_ICON_ANIM_STYLE, iconAnimStyle);
        i.putExtra(KEY_GLASS_TINT, glassTint);
        i.putExtra(KEY_ADAPTIVE_TINT, adaptiveTint);
        i.putExtra(KEY_GYRO_SHIMMER, gyroShimmer);
        i.putExtra(KEY_GLASS_ICONS, glassIcons);
        i.putExtra(KEY_CC_LENS_BEVEL, ccLensBevel);
        i.putExtra(KEY_CC_ICON_COLOR, ccIconColor);
        i.putExtra(KEY_CUSTOM_RGB, customColorRgb);
        i.putExtra(KEY_SAFETY_WATCHDOG, safetyWatchdog);
        i.putExtra(KEY_PRESET, presetStyle);
        i.putExtra(KEY_AI_ADAPTIVE_MODE, aiAdaptiveMode);
        i.putExtra(KEY_TARGET_FPS, targetFps);
        i.putExtra(KEY_DISPLAY_REFRESH_HZ, displayRefreshHz);
        return i;
    }

    public void saveTo(SharedPreferences prefs) {
        prefs.edit()
            .putInt(KEY_BLUR_RADIUS, blurRadius)
            .putInt(KEY_GLASS_OPACITY, glassOpacity)
            .putInt(KEY_SPECULAR_INTENSITY, specularIntensity)
            .putInt(KEY_CORNER_RADIUS, cornerRadiusDp)
            .putBoolean(KEY_REFRACTION_ENABLED, refractionEnabled)
            .putBoolean(KEY_HOOK_NOTIFICATIONS, hookNotifications)
            .putBoolean(KEY_HOOK_QS, hookQuickSettings)
            .putBoolean(KEY_HOOK_LOCKSCREEN, hookLockscreen)
            .putBoolean(KEY_HOOK_VOLUME, hookVolumePanel)
            .putBoolean(KEY_HOOK_DIALOGS, hookDialogs)
            .putBoolean(KEY_HOOK_DOCK, hookLauncherDock)
            .putBoolean(KEY_HOOK_SETTINGS, hookSettings)
            .putBoolean(KEY_ICON_ANIMATIONS, iconAnimations)
            .putString(KEY_ICON_ANIM_STYLE, iconAnimStyle)
            .putString(KEY_GLASS_TINT, glassTint)
            .putBoolean(KEY_ADAPTIVE_TINT, adaptiveTint)
            .putBoolean(KEY_GYRO_SHIMMER, gyroShimmer)
            .putBoolean(KEY_GLASS_ICONS, glassIcons)
            .putBoolean(KEY_CC_LENS_BEVEL, ccLensBevel)
            .putString(KEY_CC_ICON_COLOR, ccIconColor)
            .putInt(KEY_CUSTOM_RGB, customColorRgb)
            .putBoolean(KEY_SAFETY_WATCHDOG, safetyWatchdog)
            .putString(KEY_PRESET, presetStyle)
            .putBoolean(KEY_AI_ADAPTIVE_MODE, aiAdaptiveMode)
            .putInt(KEY_TARGET_FPS, targetFps)
            .putInt(KEY_DISPLAY_REFRESH_HZ, displayRefreshHz)
            .putString(KEY_APP_LANGUAGE, appLanguage)
            .apply();
    }
}
