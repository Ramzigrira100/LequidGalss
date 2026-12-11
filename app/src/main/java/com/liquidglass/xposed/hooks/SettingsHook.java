package com.liquidglass.xposed.hooks;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;

import com.liquidglass.xposed.LiquidGlassConfig;
import com.liquidglass.xposed.anim.IconAnimator;
import com.liquidglass.xposed.render.AdaptivePerformanceEngine;
import com.liquidglass.xposed.render.AdaptiveTintManager;
import com.liquidglass.xposed.render.GlassAttachmentHelper;
import com.liquidglass.xposed.render.TiltShimmerSensor;
import com.liquidglass.xposed.safety.SafetyWatchdog;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class SettingsHook {

    private static final int TAG_SETTINGS_GLASS_STYLED = 0x7F110401;
    private static final int TAG_SETTINGS_WATCHER = 0x7F110402;
    private static final int TAG_SETTINGS_LAST_SCAN = 0x7F110403;
    private static volatile boolean receiverRegistered = false;
    private static volatile WeakReference<View> activeRootRef = new WeakReference<>(null);

    private SettingsHook() {}

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam, LiquidGlassConfig config) {
        if (lpparam == null || config == null) return;
        try {
            XposedBridge.hookAllMethods(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof Activity)) return;
                    attachToSettingsActivity((Activity) param.thisObject, config);
                }
            });

            XposedBridge.hookAllMethods(Activity.class, "onWindowFocusChanged", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof Activity)) return;
                    boolean hasFocus = param.args != null && param.args.length > 0 && Boolean.TRUE.equals(param.args[0]);
                    if (hasFocus) {
                        attachToSettingsActivity((Activity) param.thisObject, config);
                    }
                }
            });

            hookFragmentInflate(lpparam, "androidx.fragment.app.Fragment", config);
            hookFragmentInflate(lpparam, "android.app.Fragment", config);
        } catch (Throwable t) {
            SafetyWatchdog.reportHookError("SettingsHook", t);
        }
    }

    private static void hookFragmentInflate(
        XC_LoadPackage.LoadPackageParam lpparam,
        String fragmentClassName,
        LiquidGlassConfig config
    ) {
        try {
            Class<?> fragClass = XposedHelpers.findClassIfExists(fragmentClassName, lpparam.classLoader);
            if (fragClass == null) return;
            XposedBridge.hookAllMethods(fragClass, "onViewCreated", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.args != null && param.args.length > 0 && param.args[0] instanceof View) {
                        View fragmentRoot = (View) param.args[0];
                        fragmentRoot.post(() -> scheduleScan(fragmentRoot, config, true));
                    }
                }
            });
        } catch (Throwable ignored) {}
    }

    private static void attachToSettingsActivity(Activity act, LiquidGlassConfig config) {
        if (act == null || config == null) return;
        AdaptivePerformanceEngine.init(act);
        AdaptiveTintManager.initForContext(act, config);
        TiltShimmerSensor.ensureStarted(act, config);
        IconAnimator.syncFromConfig(config);
        registerConfigReceiver(act.getApplicationContext(), config);

        config.reloadIfNeeded(false);
        if (!config.hookSettings) return;

        if (act.getWindow() != null) {
            AdaptivePerformanceEngine.applyWindowRefreshRate(act.getWindow(), config);
            View decor = act.getWindow().getDecorView();
            if (decor != null) {
                activeRootRef = new WeakReference<>(decor);
                installLayoutObserver(decor, config);
                decor.post(() -> scheduleScan(decor, config, true));
                decor.postDelayed(() -> scheduleScan(decor, config, true), 260L);
            }
        }
    }

    @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag")
    private static void registerConfigReceiver(Context ctx, LiquidGlassConfig config) {
        if (ctx == null || receiverRegistered) return;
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
                    View root = activeRootRef.get();
                    if (root != null && config.hookSettings) {
                        root.post(() -> scheduleScan(root, config, true));
                    }
                }
            };
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(receiver, filter);
            }
        } catch (Throwable ignored) {}
    }

    private static void installLayoutObserver(View root, LiquidGlassConfig config) {
        if (root == null || Boolean.TRUE.equals(root.getTag(TAG_SETTINGS_WATCHER))) return;
        root.setTag(TAG_SETTINGS_WATCHER, Boolean.TRUE);

        root.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                scheduleScan(root, config, false);
            }
        });
    }

    private static void scheduleScan(View root, LiquidGlassConfig config, boolean force) {
        if (root == null || config == null || !config.hookSettings) return;
        if (root.getWidth() <= 0 || root.getHeight() <= 0) return;

        long now = SystemClock.uptimeMillis();
        Object lastObj = root.getTag(TAG_SETTINGS_LAST_SCAN);
        long last = lastObj instanceof Long ? (Long) lastObj : 0L;
        if (!force && (now - last) < 600L) return;
        root.setTag(TAG_SETTINGS_LAST_SCAN, now);

        float density = root.getContext() != null
            ? root.getContext().getResources().getDisplayMetrics().density
            : 3f;
        int screenH = root.getContext() != null
            ? root.getContext().getResources().getDisplayMetrics().heightPixels
            : 2400;
        scanSettingsTree(root, config, density, screenH, 0);
    }

    private static void scanSettingsTree(
        View view,
        LiquidGlassConfig config,
        float density,
        int screenH,
        int depth
    ) {
        if (view == null || depth > 12 || view.getVisibility() != View.VISIBLE) return;

        String clsName = view.getClass().getName().toLowerCase(Locale.US);
        String resName = getResEntryNameSafe(view);

        // Protect status bar, nav bar, and top collapsing headers ("Settings" / "Paramètres") from overlap
        if (resName.contains("status_bar")
            || resName.contains("navigation_bar")
            || resName.contains("collapsing_toolbar")
            || resName.contains("appbar")
            || clsName.contains("collapsingtoolbarlayout")
            || clsName.contains("appbarlayout")
            || clsName.contains("toolbar")
            || clsName.contains("actionbar")) {
            return;
        }

        int w = view.getWidth();
        int h = view.getHeight();
        int minCardW = Math.round(180 * density);
        int minCardH = Math.round(48 * density);
        int maxPillH = Math.round(80 * density);
        int maxGroupCardH = Math.round(screenH * 0.62f);

        boolean isRootOrScrollWrapper = clsName.contains("decorview")
            || clsName.contains("contentframelayout")
            || clsName.contains("recyclerview")
            || clsName.contains("scrollview")
            || clsName.contains("listview")
            || clsName.contains("coordinatorlayout")
            || clsName.contains("viewpager")
            || resName.equals("content")
            || resName.contains("main_content")
            || resName.contains("list_container")
            || hasScrollingChild(view);

        if (view instanceof ViewGroup
            && !isRootOrScrollWrapper
            && !GlassAttachmentHelper.hasGlass(view)
            && !GlassAttachmentHelper.hasGlassAncestor(view, 4)
            && w >= minCardW
            && h >= minCardH
            && h <= maxGroupCardH) {

            boolean isCardClass = clsName.contains("cardview")
                || clsName.contains("preferencecard")
                || resName.contains("card")
                || resName.contains("group")
                || resName.contains("category_container")
                || resName.contains("preference_container");

            boolean isSearchPill = (h <= maxPillH) && (
                resName.contains("search_bar")
                || resName.contains("search_box")
                || resName.contains("search_plate")
                || clsName.contains("search")
                || hasSearchHintChild(view, 0)
            );

            boolean isGroupedContainer = isCardClass
                || (hasStyledContainerBackground(view) && containsRowIconAndText(view, 0));

            if (isSearchPill) {
                applyGlassToSettingsContainer(view, config, Math.min(28, config.cornerRadiusDp), true);
                return;
            } else if (isGroupedContainer && containsRowIconAndText(view, 0)) {
                applyGlassToSettingsContainer(view, config, Math.min(24, config.cornerRadiusDp), false);
            }
        }

        // Only wrap leading colorful category icons (skip trailing chevron '>' arrows & switches)
        if (view instanceof ImageView && !(view instanceof Switch)) {
            int minIconPx = Math.round(26 * density);
            int maxIconPx = Math.round(56 * density);
            boolean isLeadingIcon = isLeadingRowIcon((ImageView) view, resName);
            if (config.glassIcons
                && isLeadingIcon
                && w >= minIconPx && h >= minIconPx
                && w <= maxIconPx && h <= maxIconPx) {
                GlassAttachmentHelper.wrapImageViewIcon((ImageView) view, config, 12);
            }
        }

        // Tactile spring press animation on clickable Settings rows
        if (config.iconAnimations && view.isClickable() && !(view instanceof Switch)
            && w >= minCardW && h >= minCardH && h <= Math.round(112 * density)) {
            IconAnimator.attachSpringTouch(view, config.iconAnimStyle);
        }

        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                scanSettingsTree(vg.getChildAt(i), config, density, screenH, depth + 1);
            }
        }
    }

    private static boolean hasScrollingChild(View view) {
        if (!(view instanceof ViewGroup)) return false;
        ViewGroup vg = (ViewGroup) view;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (child == null) continue;
            String n = child.getClass().getName().toLowerCase(Locale.US);
            if (n.contains("recyclerview") || n.contains("scrollview") || n.contains("listview")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isLeadingRowIcon(ImageView iv, String resName) {
        if (iv == null) return false;
        if (resName.contains("arrow")
            || resName.contains("chevron")
            || resName.contains("indicator")
            || resName.contains("right")
            || resName.contains("more")
            || resName.contains("next")
            || resName.contains("end")
            || resName.contains("expand")
            || resName.contains("divider")
            || resName.contains("mic")
            || resName.contains("voice")
            || resName.contains("clear")
            || resName.contains("search")) {
            return false;
        }
        if (iv.getParent() instanceof View) {
            View parent = (View) iv.getParent();
            String pRes = getResEntryNameSafe(parent);
            if (pRes.contains("widget_frame")) return false;

            // Check horizontal position within row/ancestor to filter out trailing chevrons '>'
            View row = parent;
            if (row.getParent() instanceof View && row.getWidth() < Math.round(140 * iv.getResources().getDisplayMetrics().density)) {
                row = (View) row.getParent();
            }
            int rowW = row.getWidth();
            if (rowW > 0) {
                float centerInParent = iv.getX() + (iv.getWidth() * 0.5f);
                if (row != parent) {
                    centerInParent += parent.getX();
                }
                boolean isRtl = row.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                if (!isRtl && centerInParent > rowW * 0.45f) return false;
                if (isRtl && centerInParent < rowW * 0.55f) return false;
            }
        }
        return true;
    }

    private static void applyGlassToSettingsContainer(
        View view,
        LiquidGlassConfig config,
        int cornerDp,
        boolean isSearchPill
    ) {
        if (view == null) return;
        try {
            clearCardSurfaceFill(view);

            if (view instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) view;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View child = vg.getChildAt(i);
                    if (child != null && hasOpaqueColorBackground(child) && !isSearchPill) {
                        child.setBackgroundColor(Color.TRANSPARENT);
                    }
                }
            }

            GlassAttachmentHelper.attachControlCenterGlass(view, config, cornerDp, false);
            view.setTag(TAG_SETTINGS_GLASS_STYLED, Boolean.TRUE);
        } catch (Throwable ignored) {}
    }

    private static void clearCardSurfaceFill(View view) {
        try {
            Class<?> cls = view.getClass();
            String name = cls.getName().toLowerCase(Locale.US);
            if (name.contains("cardview")) {
                try {
                    Method setCardBg = cls.getMethod("setCardBackgroundColor", int.class);
                    setCardBg.invoke(view, Color.TRANSPARENT);
                } catch (Throwable ignored) {}
                try {
                    Method setElevation = cls.getMethod("setCardElevation", float.class);
                    setElevation.invoke(view, 0f);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    private static boolean hasOpaqueColorBackground(View v) {
        Drawable bg = v.getBackground();
        if (bg instanceof ColorDrawable) {
            return Color.alpha(((ColorDrawable) bg).getColor()) > 40;
        }
        return false;
    }

    private static boolean hasStyledContainerBackground(View v) {
        Drawable bg = v.getBackground();
        if (bg == null) return false;
        if (bg instanceof GradientDrawable || bg instanceof RippleDrawable) {
            return true;
        }
        if (bg instanceof ColorDrawable) {
            return Color.alpha(((ColorDrawable) bg).getColor()) > 25;
        }
        return v.getClass().getName().toLowerCase(Locale.US).contains("card");
    }

    private static boolean containsRowIconAndText(View view, int depth) {
        if (view == null || depth > 5) return false;
        boolean[] flags = new boolean[2]; // [hasImage, hasText]
        collectIconAndTextFlags(view, depth, flags);
        return flags[0] && flags[1];
    }

    private static void collectIconAndTextFlags(View view, int depth, boolean[] flags) {
        if (view == null || depth > 5 || (flags[0] && flags[1])) return;
        if (view instanceof ImageView && view.getVisibility() == View.VISIBLE) {
            if (view.getWidth() >= 36 && view.getHeight() >= 36) {
                flags[0] = true;
            }
        } else if (view instanceof TextView && view.getVisibility() == View.VISIBLE) {
            CharSequence txt = ((TextView) view).getText();
            if (txt != null && txt.length() > 0) {
                flags[1] = true;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectIconAndTextFlags(vg.getChildAt(i), depth + 1, flags);
                if (flags[0] && flags[1]) return;
            }
        }
    }

    private static boolean hasSearchHintChild(View view, int depth) {
        if (view == null || depth > 4) return false;
        if (view instanceof EditText) return true;
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            String text = tv.getText() != null ? tv.getText().toString().toLowerCase(Locale.US) : "";
            String hint = tv.getHint() != null ? tv.getHint().toString().toLowerCase(Locale.US) : "";
            String combined = text + " " + hint;
            if (combined.contains("search")
                || combined.contains("rechercher")
                || combined.contains("بحث")
                || combined.contains("buscar")
                || combined.contains("suchen")) {
                return true;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) view;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (hasSearchHintChild(vg.getChildAt(i), depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String getResEntryNameSafe(View v) {
        try {
            int id = v.getId();
            if (id != View.NO_ID && (id >>> 24) != 0 && v.getResources() != null) {
                return v.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
            }
        } catch (Throwable ignored) {}
        return "";
    }
}
