package com.liquidglass.xposed.hooks;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import com.liquidglass.xposed.LiquidGlassConfig;
import com.liquidglass.xposed.anim.IconAnimator;
import com.liquidglass.xposed.render.AdaptivePerformanceEngine;
import com.liquidglass.xposed.render.AdaptiveTintManager;
import com.liquidglass.xposed.render.GlassAttachmentHelper;
import com.liquidglass.xposed.render.TiltShimmerSensor;
import com.liquidglass.xposed.safety.SafetyWatchdog;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class LauncherHook {

    private static final int TAG_LAUNCHER_STYLED = 0x7F110301;

    private LauncherHook() {}

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam, LiquidGlassConfig config) {
        if (lpparam == null || config == null) return;
        try {
            XposedBridge.hookAllMethods(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof Activity)) return;
                    Activity act = (Activity) param.thisObject;
                    AdaptivePerformanceEngine.init(act);
                    AdaptiveTintManager.initForContext(act, config);
                    TiltShimmerSensor.ensureStarted(act, config);
                    IconAnimator.syncFromConfig(config);
                    config.reloadIfNeeded(false);
                    if (act.getWindow() != null) {
                        AdaptivePerformanceEngine.applyWindowRefreshRate(act.getWindow(), config);
                        View decor = act.getWindow().getDecorView();
                        if (decor != null) {
                            decor.postDelayed(() -> scanLauncherHierarchy(decor, config), 180L);
                        }
                    }
                }
            });

            String[] bubbleClasses = {
                "com.android.launcher3.BubbleTextView",
                "com.transsion.launcher.BubbleTextView",
                "com.miui.home.launcher.ShortcutIcon"
            };
            for (String cls : bubbleClasses) {
                Class<?> c = XposedHelpers.findClassIfExists(cls, lpparam.classLoader);
                if (c != null) {
                    XposedBridge.hookAllMethods(c, "applyFromShortcutInfo", new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            config.reloadIfNeeded(false);
                            if (param.thisObject instanceof View) {
                                View iconView = (View) param.thisObject;
                                if (config.iconAnimations) {
                                    IconAnimator.attachSpringTouch(iconView, config.iconAnimStyle);
                                }
                                if (config.glassIcons && iconView instanceof ImageView) {
                                    GlassAttachmentHelper.wrapImageViewIcon((ImageView) iconView, config, 16);
                                }
                            }
                        }
                    });
                }
            }
        } catch (Throwable t) {
            SafetyWatchdog.reportHookError("LauncherHook", t);
        }
    }

    private static void scanLauncherHierarchy(View v, LiquidGlassConfig config) {
        if (v == null || config == null || v.getVisibility() != View.VISIBLE) return;
        String resName = getResName(v);

        if (config.hookLauncherDock && (resName.contains("hotseat")
            || resName.contains("dock")
            || resName.contains("search_container")
            || resName.contains("qsb"))) {
            SystemUIHook.applyLiquidGlassToView(v, config, Math.min(30, config.cornerRadiusDp));
        }

        if (v instanceof TextView && config.iconAnimations && v.isClickable()
            && v.getClass().getSimpleName().contains("BubbleTextView")) {
            IconAnimator.attachSpringTouch(v, config.iconAnimStyle);
        } else if (v instanceof ImageView && config.glassIcons && v.isClickable()
            && v.getWidth() >= 72 && v.getHeight() >= 72 && !Boolean.TRUE.equals(v.getTag(TAG_LAUNCHER_STYLED))) {
            v.setTag(TAG_LAUNCHER_STYLED, Boolean.TRUE);
            GlassAttachmentHelper.wrapImageViewIcon((ImageView) v, config, 16);
        }

        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                scanLauncherHierarchy(vg.getChildAt(i), config);
            }
        }
    }

    private static String getResName(View v) {
        try {
            int id = v.getId();
            if (id != View.NO_ID && (id >>> 24) != 0 && v.getResources() != null) {
                return v.getResources().getResourceEntryName(id).toLowerCase(java.util.Locale.ROOT);
            }
        } catch (Throwable ignored) {}
        return "";
    }
}
