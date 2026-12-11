package com.liquidglass.xposed.hooks;

import android.app.Activity;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.SeekBar;

import com.liquidglass.xposed.LiquidGlassConfig;
import com.liquidglass.xposed.anim.IconAnimator;
import com.liquidglass.xposed.render.AdaptivePerformanceEngine;
import com.liquidglass.xposed.render.AdaptiveTintManager;
import com.liquidglass.xposed.render.GlassAttachmentHelper;
import com.liquidglass.xposed.render.TiltShimmerSensor;
import com.liquidglass.xposed.safety.SafetyWatchdog;

import java.lang.reflect.Field;
import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class SystemUIHook {

    private static final int TAG_VIEW_STYLED = 0x7F110201;
    private static final int TAG_ROOT_WATCHED = 0x7F110202;
    private static final int TAG_LAST_SCAN_MS = 0x7F110203;
    private static volatile boolean receiverRegistered = false;

    private SystemUIHook() {}

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam, LiquidGlassConfig config) {
        if (lpparam == null || config == null) return;
        try {
            hookAppStartup(lpparam, config);
            hookNotificationShadeTransparency(lpparam, config);
            hookQuickSettingsTiles(lpparam, config);
            hookVolumeDialog(lpparam, config);
            hookLockscreenShortcuts(lpparam, config);
            hookMediaArtworkTint(lpparam, config);
            attachOverlayWatcher(lpparam, config);
        } catch (Throwable t) {
            SafetyWatchdog.reportHookError("SystemUIHook", t);
        }
    }

    public static void hookSidebarPackage(XC_LoadPackage.LoadPackageParam lpparam, LiquidGlassConfig config) {
        if (lpparam == null || config == null) return;
        try {
            hookAppStartup(lpparam, config);
            attachOverlayWatcher(lpparam, config);
        } catch (Throwable t) {
            SafetyWatchdog.reportHookError("SidebarHook", t);
        }
    }

    private static void hookAppStartup(XC_LoadPackage.LoadPackageParam lpparam, LiquidGlassConfig config) {
        try {
            XposedHelpers.findAndHookMethod(
                "android.app.Application",
                lpparam.classLoader,
                "onCreate",
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Context ctx = (Context) param.thisObject;
                        initRuntimeServices(ctx, config);
                    }
                }
            );
        } catch (Throwable ignored) {}
    }

    @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag")
    private static void initRuntimeServices(Context ctx, LiquidGlassConfig config) {
        if (ctx == null) return;
        AdaptivePerformanceEngine.init(ctx);
        AdaptiveTintManager.initForContext(ctx, config);
        TiltShimmerSensor.ensureStarted(ctx, config);
        IconAnimator.syncFromConfig(config);

        if (!receiverRegistered) {
            receiverRegistered = true;
            try {
                IntentFilter filter = new IntentFilter(LiquidGlassConfig.ACTION_CONFIG_CHANGED);
                BroadcastReceiver receiver = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context context, Intent intent) {
                        config.readFromIntent(intent);
                        IconAnimator.syncFromConfig(config);
                        TiltShimmerSensor.syncEnabledState(config);
                        AdaptiveTintManager.syncToConfigAndRefresh(config);
                    }
                };
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ctx.getApplicationContext().registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
                } else {
                    ctx.getApplicationContext().registerReceiver(receiver, filter);
                }
            } catch (Throwable ignored) {}
        }
    }

    private static void hookNotificationShadeTransparency(
        XC_LoadPackage.LoadPackageParam lpparam,
        LiquidGlassConfig config
    ) {
        try {
            Class<?> bgClass = XposedHelpers.findClassIfExists(
                "com.android.systemui.statusbar.notification.row.NotificationBackgroundView",
                lpparam.classLoader
            );
            if (bgClass != null) {
                XposedBridge.hookAllMethods(bgClass, "onFinishInflate", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        config.reloadIfNeeded(false);
                        if (!config.hookNotifications) return;
                        if (param.thisObject instanceof View) {
                            View v = (View) param.thisObject;
                            applyLiquidGlassToView(v, config, Math.min(22, config.cornerRadiusDp));
                        }
                    }
                });
            }
        } catch (Throwable t) {
            SafetyWatchdog.reportHookError("NotificationsHook", t);
        }
    }

    private static void hookQuickSettingsTiles(
        XC_LoadPackage.LoadPackageParam lpparam,
        LiquidGlassConfig config
    ) {
        String[] tileClasses = {
            "com.android.systemui.qs.tileimpl.QSTileViewImpl",
            "com.transsion.systemui.qs.XosQSTileView"
        };

        for (String cls : tileClasses) {
            try {
                Class<?> c = XposedHelpers.findClassIfExists(cls, lpparam.classLoader);
                if (c == null) continue;
                XposedBridge.hookAllConstructors(c, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        config.reloadIfNeeded(false);
                        if (!config.hookQuickSettings) return;
                        if (param.thisObject instanceof View) {
                            View v = (View) param.thisObject;
                            v.post(() -> styleXosOrQsTile(v, config, 0));
                        }
                    }
                });
            } catch (Throwable t) {
                SafetyWatchdog.reportHookError("QSTileHook", t);
            }
        }
    }

    private static void hookVolumeDialog(
        XC_LoadPackage.LoadPackageParam lpparam,
        LiquidGlassConfig config
    ) {
        String[] volumeClasses = {
            "com.android.systemui.volume.VolumeDialogImpl",
            "com.transsion.systemui.volume.XosVolumeDialogImpl"
        };
        for (String cls : volumeClasses) {
            try {
                Class<?> c = XposedHelpers.findClassIfExists(cls, lpparam.classLoader);
                if (c == null) continue;
                XposedBridge.hookAllMethods(c, "showH", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        config.reloadIfNeeded(false);
                        if (!config.hookVolumePanel) return;
                        try {
                            Object dialogObj = XposedHelpers.getObjectField(param.thisObject, "mDialog");
                            if (dialogObj instanceof Dialog) {
                                Window w = ((Dialog) dialogObj).getWindow();
                                if (w != null) {
                                    applyWindowBlur(w, config);
                                    View decor = w.getDecorView();
                                    stylePanelHierarchy(decor, config);
                                }
                            }
                        } catch (Throwable ignored) {}
                    }
                });
            } catch (Throwable t) {
                SafetyWatchdog.reportHookError("VolumeHook", t);
            }
        }
    }

    private static void hookLockscreenShortcuts(
        XC_LoadPackage.LoadPackageParam lpparam,
        LiquidGlassConfig config
    ) {
        String[] lockClasses = {
            "com.android.systemui.statusbar.phone.KeyguardBottomAreaView",
            "com.android.systemui.keyguard.ui.binder.KeyguardBottomAreaViewBinder"
        };
        for (String cls : lockClasses) {
            try {
                Class<?> c = XposedHelpers.findClassIfExists(cls, lpparam.classLoader);
                if (c == null) continue;
                XposedBridge.hookAllMethods(c, "onFinishInflate", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        config.reloadIfNeeded(false);
                        if (!config.hookLockscreen) return;
                        if (param.thisObject instanceof View) {
                            styleLockscreenTree((View) param.thisObject, config);
                        }
                    }
                });
            } catch (Throwable t) {
                SafetyWatchdog.reportHookError("LockscreenHook", t);
            }
        }
    }

    private static void hookMediaArtworkTint(
        XC_LoadPackage.LoadPackageParam lpparam,
        LiquidGlassConfig config
    ) {
        try {
            Class<?> mediaPanel = XposedHelpers.findClassIfExists(
                "com.android.systemui.media.controls.ui.controller.MediaControlPanel",
                lpparam.classLoader
            );
            if (mediaPanel == null) {
                mediaPanel = XposedHelpers.findClassIfExists(
                    "com.android.systemui.media.MediaControlPanel",
                    lpparam.classLoader
                );
            }
            if (mediaPanel != null) {
                XposedBridge.hookAllMethods(mediaPanel, "bindPlayer", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (!config.adaptiveTint) return;
                        try {
                            Object viewHolder = XposedHelpers.getObjectField(param.thisObject, "mMediaViewHolder");
                            if (viewHolder != null) {
                                Object albumView = XposedHelpers.getObjectField(viewHolder, "albumView");
                                if (albumView instanceof ImageView) {
                                    Drawable d = ((ImageView) albumView).getDrawable();
                                    if (d != null) {
                                        AdaptiveTintManager.updateFromMediaDrawable(d, config);
                                    }
                                }
                            }
                        } catch (Throwable ignored) {}
                    }
                });
            }
        } catch (Throwable ignored) {}
    }

    private static void attachOverlayWatcher(
        XC_LoadPackage.LoadPackageParam lpparam,
        LiquidGlassConfig config
    ) {
        try {
            Class<?> wmg = XposedHelpers.findClassIfExists("android.view.WindowManagerGlobal", lpparam.classLoader);
            if (wmg == null) return;
            XposedBridge.hookAllMethods(wmg, "addView", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args == null || param.args.length == 0 || !(param.args[0] instanceof View)) {
                        return;
                    }
                    View root = (View) param.args[0];
                    initRuntimeServices(root.getContext(), config);
                    config.reloadIfNeeded(false);

                    if (param.args.length > 1 && param.args[1] instanceof WindowManager.LayoutParams) {
                        WindowManager.LayoutParams lp = (WindowManager.LayoutParams) param.args[1];
                        AdaptivePerformanceEngine.applyLayoutParamsRefreshRate(root.getContext(), lp, config);
                    }

                    if (!Boolean.TRUE.equals(root.getTag(TAG_ROOT_WATCHED))) {
                        root.setTag(TAG_ROOT_WATCHED, Boolean.TRUE);
                        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                            long now = SystemClock.uptimeMillis();
                            Object lastObj = root.getTag(TAG_LAST_SCAN_MS);
                            long last = lastObj instanceof Long ? (Long) lastObj : 0L;
                            if ((now - last) < 750L) return;
                            root.setTag(TAG_LAST_SCAN_MS, now);
                            if (root.getWidth() > 0 && root.getHeight() > 0) {
                                stylePanelHierarchy(root, config, 0);
                            }
                        });
                    }
                    root.post(() -> stylePanelHierarchy(root, config, 0));
                }
            });
        } catch (Throwable ignored) {}
    }

    private static void stylePanelHierarchy(View view, LiquidGlassConfig config) {
        stylePanelHierarchy(view, config, 0);
    }

    private static void stylePanelHierarchy(View view, LiquidGlassConfig config, int depth) {
        if (view == null || config == null || depth > 12 || view.getVisibility() != View.VISIBLE) return;

        // Never apply glass backgrounds to text labels, switches, seekbars, or small icons
        if (view instanceof android.widget.TextView
            || view instanceof android.widget.Switch
            || view instanceof SeekBar
            || view instanceof android.widget.ProgressBar) {
            return;
        }

        String resName = getResEntryNameSafe(view);
        String clsName = view.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT);

        // Protect status bar, navigation bar, battery, signal, carrier pills
        if (resName.contains("status_bar")
            || resName.contains("navigation_bar")
            || resName.contains("carrier")
            || resName.contains("battery")
            || resName.contains("signal")
            || resName.contains("clock")
            || resName.contains("network_speed")
            || resName.contains("footer")) {
            return;
        }

        int w = view.getWidth();
        int h = view.getHeight();
        float density = view.getContext() != null
            ? view.getContext().getResources().getDisplayMetrics().density
            : 3f;
        int screenW = view.getContext() != null
            ? view.getContext().getResources().getDisplayMetrics().widthPixels
            : 1080;
        int screenH = view.getContext() != null
            ? view.getContext().getResources().getDisplayMetrics().heightPixels
            : 2400;

        boolean isFullScreenWrapper = (w >= Math.round(screenW * 0.94f) && h >= Math.round(screenH * 0.80f))
            || clsName.contains("decorview")
            || clsName.contains("scrollview")
            || clsName.contains("recyclerview")
            || resName.contains("panel_view")
            || resName.contains("panel_container")
            || resName.contains("stack_scroller")
            || resName.contains("quick_settings_panel");

        if (!isFullScreenWrapper
            && !GlassAttachmentHelper.hasGlassAncestor(view, 3)
            && w >= Math.round(36 * density)
            && h >= Math.round(36 * density)
            && h <= Math.round(screenH * 0.48f)) {

            // Top Edit / Settings / Bluetooth / Airplane circular action buttons
            boolean isCircleActionBtn = view.isClickable()
                && w <= Math.round(72 * density)
                && h <= Math.round(72 * density)
                && Math.abs(w - h) <= Math.round(10 * density)
                && (resName.contains("edit")
                    || resName.contains("setting")
                    || resName.contains("bluetooth")
                    || resName.contains("airplane")
                    || resName.contains("flight")
                    || resName.contains("air_mode"));

            // Vertical Brightness & Volume capsules -> foreground glass rim preserves native white/gradient fill
            boolean isVerticalSliderCapsule = (view instanceof ViewGroup)
                && w >= Math.round(48 * density)
                && w <= Math.round(120 * density)
                && h >= Math.round(110 * density)
                && h <= Math.round(260 * density)
                && h >= Math.round(w * 1.35f)
                && (resName.contains("brightness") || resName.contains("volume") || resName.contains("slider"));

            boolean isMediaCard = (resName.contains("media_card")
                || resName.contains("media_control")
                || resName.contains("media_player")
                || clsName.contains("mediacontrol"))
                && w >= Math.round(160 * density)
                && h >= Math.round(88 * density);

            boolean isTileOrSlider = (clsName.contains("qstile")
                || clsName.contains("tileview")
                || resName.endsWith("_tile")
                || resName.contains("tile_item")
                || resName.contains("tile_container"))
                && !resName.contains("label")
                && !resName.contains("text")
                && !resName.contains("title")
                && !resName.contains("icon_container");

            boolean isNotificationCard = resName.contains("notification_background")
                || clsName.contains("notificationbackgroundview");

            boolean isVolumeContainer = (resName.contains("volume_dialog")
                || resName.contains("volume_row")
                || clsName.contains("volumedialog"))
                && !resName.contains("icon")
                && !resName.contains("button")
                && !(h > w * 1.4f);

            if (config.hookQuickSettings && isVerticalSliderCapsule) {
                GlassAttachmentHelper.attachForegroundGlass(view, config, 30);
                if (config.iconAnimations && view.isClickable()) {
                    IconAnimator.attachSpringTouch(view, config.iconAnimStyle);
                }
                return;
            } else if (config.hookQuickSettings && isCircleActionBtn) {
                GlassAttachmentHelper.attachControlCenterGlass(view, config, 36, false);
                if (config.iconAnimations) {
                    IconAnimator.attachSpringTouch(view, config.iconAnimStyle);
                }
                applyControlCenterIconColor(view, config, depth);
                return;
            } else if (config.hookQuickSettings && isMediaCard) {
                applyLiquidGlassToView(view, config, Math.min(24, config.cornerRadiusDp));
                return;
            } else if (config.hookQuickSettings && isTileOrSlider) {
                styleXosOrQsTile(view, config, depth);
                return;
            } else if (config.hookNotifications && isNotificationCard) {
                applyLiquidGlassToView(view, config, Math.min(22, config.cornerRadiusDp));
                return;
            } else if (config.hookVolumePanel && isVolumeContainer) {
                applyLiquidGlassToView(view, config, Math.min(24, config.cornerRadiusDp));
                return;
            }
        }

        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                stylePanelHierarchy(vg.getChildAt(i), config, depth + 1);
            }
        }
    }

    private static void styleXosOrQsTile(View v, LiquidGlassConfig config, int indexOffset) {
        if (v == null || config == null) return;
        if (v instanceof android.widget.TextView) return;
        int w = v.getWidth();
        int h = v.getHeight();
        if (w > 0 && h > 0) {
            applyTileGlassByShape(v, config, w, h);
        } else if (!Boolean.TRUE.equals(v.getTag(TAG_VIEW_STYLED))) {
            v.setTag(TAG_VIEW_STYLED, Boolean.TRUE);
            v.post(() -> {
                int vw = v.getWidth();
                int vh = v.getHeight();
                if (vw > 0 && vh > 0 && !GlassAttachmentHelper.hasGlassAncestor(v, 3)) {
                    applyTileGlassByShape(v, config, vw, vh);
                }
            });
        }

        if (config.iconAnimations && v.isClickable()) {
            IconAnimator.attachSpringTouch(v, config.iconAnimStyle);
        }
        applyControlCenterIconColor(v, config, indexOffset);
    }

    private static void applyTileGlassByShape(View tile, LiquidGlassConfig config, int w, int h) {
        float density = tile.getContext() != null
            ? tile.getContext().getResources().getDisplayMetrics().density
            : 3f;

        // Wide 2x1 pill tiles (e.g., Wi-Fi, Mobile Data, Joy Connect) -> pill glass on tile itself
        if (w >= Math.round(h * 1.35f)) {
            GlassAttachmentHelper.attachControlCenterGlass(tile, config, Math.min(config.cornerRadiusDp, 24), false);
            return;
        }

        // 1x1 QS tiles: restore original outer rounded glass card + glowing inner circular icon ring
        GlassAttachmentHelper.attachControlCenterGlass(tile, config, Math.min(config.cornerRadiusDp, 20), false);
        View iconCircle = findCircularIconTarget(tile, density, 0);
        if (iconCircle != null && iconCircle != tile) {
            GlassAttachmentHelper.attachControlCenterGlass(iconCircle, config, 40, false);
        }
    }

    private static View findCircularIconTarget(View view, float density, int depth) {
        if (view == null || depth > 4) return null;
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            int minPx = Math.round(38 * density);
            int maxPx = Math.round(68 * density);
            int tolPx = Math.round(10 * density);
            for (int i = 0; i < vg.getChildCount(); i++) {
                View child = vg.getChildAt(i);
                if (child == null || child instanceof android.widget.TextView) continue;
                int cw = child.getWidth();
                int ch = child.getHeight();
                if (cw >= minPx && cw <= maxPx && ch >= minPx && ch <= maxPx && Math.abs(cw - ch) <= tolPx) {
                    return child;
                }
                View nested = findCircularIconTarget(child, density, depth + 1);
                if (nested != null) return nested;
            }
        }
        return null;
    }

    private static void applyControlCenterIconColor(View root, LiquidGlassConfig config, int indexOffset) {
        if (root instanceof ImageView) {
            ImageView iv = (ImageView) root;
            GlassAttachmentHelper.applyIconTintIfConfigured(iv, config, indexOffset);
        } else if (root instanceof SeekBar) {
            int color = GlassAttachmentHelper.resolveControlCenterIconColor(config, indexOffset);
            if (color != 0 && ((SeekBar) root).getProgressDrawable() != null) {
                ((SeekBar) root).getProgressDrawable().setTint(color);
            }
        } else if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                applyControlCenterIconColor(vg.getChildAt(i), config, indexOffset + i);
            }
        }
    }

    private static void styleLockscreenTree(View view, LiquidGlassConfig config) {
        if (view == null || config == null) return;
        String name = getResEntryNameSafe(view);
        if (view instanceof ImageView && (name.contains("start") || name.contains("end") || name.contains("button"))) {
            GlassAttachmentHelper.attachControlCenterGlass(view, config, 24, false);
            if (config.iconAnimations) {
                IconAnimator.attachSpringTouch(view, config.iconAnimStyle);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                styleLockscreenTree(vg.getChildAt(i), config);
            }
        }
    }

    public static void applyLiquidGlassToView(View v, LiquidGlassConfig config, int cornerDp) {
        if (v == null || config == null || v instanceof android.widget.TextView) return;
        GlassAttachmentHelper.attachGlass(v, config, cornerDp, false, config.ccLensBevel);
        if (config.iconAnimations && v.isClickable()) {
            IconAnimator.attachSpringTouch(v, config.iconAnimStyle);
        }
    }

    public static void applyWindowBlur(Window window, LiquidGlassConfig config) {
        if (window == null || config == null) return;
        try {
            AdaptivePerformanceEngine.applyWindowRefreshRate(window, config);
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            WindowManager.LayoutParams lp = window.getAttributes();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                int blurPx = AdaptivePerformanceEngine.getEffectiveBlurRadius(config);
                lp.setBlurBehindRadius(Math.max(12, Math.min(90, blurPx)));
                window.setAttributes(lp);
            }
            View decor = window.getDecorView();
            if (decor != null) {
                decor.setBackgroundColor(Color.TRANSPARENT);
            }
        } catch (Throwable ignored) {}
    }

    private static String getResEntryNameSafe(View v) {
        try {
            int id = v.getId();
            if (id != View.NO_ID && (id >>> 24) != 0 && v.getResources() != null) {
                return v.getResources().getResourceEntryName(id).toLowerCase(java.util.Locale.ROOT);
            }
        } catch (Throwable ignored) {}
        return "";
    }
}
