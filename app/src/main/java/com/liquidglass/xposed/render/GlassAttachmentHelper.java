package com.liquidglass.xposed.render;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;

import com.liquidglass.xposed.LiquidGlassConfig;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

public final class GlassAttachmentHelper {

    private static final int TAG_GLASS_ATTACHED = 0x7F110101;
    private static final int TAG_ICON_WRAPPED = 0x7F110102;
    private static final int TAG_LAST_TINT_COLOR = 0x7F110103;

    private static final Map<View, LiquidGlassDrawable> TRACKED_VIEWS =
        Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<ImageView, LiquidGlassIconDrawable> TRACKED_ICONS =
        Collections.synchronizedMap(new WeakHashMap<>());

    private GlassAttachmentHelper() {}

    public static void attachGlass(
        View view,
        LiquidGlassConfig config,
        int cornerDp,
        boolean useHwBlur,
        boolean isLensBevel
    ) {
        if (view == null || config == null) return;
        try {
            Context ctx = view.getContext();
            float density = ctx != null ? ctx.getResources().getDisplayMetrics().density : 3f;
            int effectiveCornerDp = cornerDp > 0 ? cornerDp : config.cornerRadiusDp;

            LiquidGlassDrawable existing = TRACKED_VIEWS.get(view);
            if (existing != null) {
                existing.setCornerDp(effectiveCornerDp);
                existing.setLensBevel(isLensBevel);
                existing.updateFromConfig(config, density);
                if (view.getBackground() != existing) {
                    view.setBackground(existing);
                }
                applyOutlineAndBlur(view, config, effectiveCornerDp * density, useHwBlur);
                return;
            }

            LiquidGlassDrawable glass = new LiquidGlassDrawable(config, effectiveCornerDp, isLensBevel);
            glass.setDensity(density);
            TRACKED_VIEWS.put(view, glass);
            view.setTag(TAG_GLASS_ATTACHED, Boolean.TRUE);
            view.setBackground(glass);

            applyOutlineAndBlur(view, config, effectiveCornerDp * density, useHwBlur);
        } catch (Throwable ignored) {}
    }

    public static void attachControlCenterGlass(
        View view,
        LiquidGlassConfig config,
        int cornerDp,
        boolean useHwBlur
    ) {
        attachGlass(view, config, cornerDp, useHwBlur, true);
    }

    public static void attachForegroundGlass(
        View view,
        LiquidGlassConfig config,
        int cornerDp
    ) {
        if (view == null || config == null) return;
        try {
            Context ctx = view.getContext();
            float density = ctx != null ? ctx.getResources().getDisplayMetrics().density : 3f;
            int effectiveCornerDp = cornerDp > 0 ? cornerDp : config.cornerRadiusDp;

            LiquidGlassDrawable existing = TRACKED_VIEWS.get(view);
            if (existing != null) {
                existing.setCornerDp(effectiveCornerDp);
                existing.setLensBevel(true);
                existing.setForegroundRimOnly(true);
                existing.updateFromConfig(config, density);
                if (view.getForeground() != existing) {
                    view.setForeground(existing);
                }
                applyOutlineAndBlur(view, config, effectiveCornerDp * density, false);
                return;
            }

            LiquidGlassDrawable glass = new LiquidGlassDrawable(config, effectiveCornerDp, true);
            glass.setDensity(density);
            glass.setForegroundRimOnly(true);
            TRACKED_VIEWS.put(view, glass);
            view.setTag(TAG_GLASS_ATTACHED, Boolean.TRUE);
            view.setForeground(glass);
            applyOutlineAndBlur(view, config, effectiveCornerDp * density, false);
        } catch (Throwable ignored) {}
    }

    public static void wrapImageViewIcon(ImageView iv, LiquidGlassConfig config, int cornerDp) {
        if (iv == null || config == null) return;
        try {
            if (!config.glassIcons) return;
            Drawable current = iv.getDrawable();
            if (current == null) return;

            float density = iv.getContext() != null
                ? iv.getContext().getResources().getDisplayMetrics().density
                : 3f;

            if (current instanceof LiquidGlassIconDrawable) {
                ((LiquidGlassIconDrawable) current).updateFromConfig(config, density);
                return;
            }
            if (Boolean.TRUE.equals(iv.getTag(TAG_ICON_WRAPPED))) return;

            LiquidGlassIconDrawable wrapped = new LiquidGlassIconDrawable(current, config, cornerDp);
            iv.setTag(TAG_ICON_WRAPPED, Boolean.TRUE);
            iv.setImageDrawable(wrapped);
            TRACKED_ICONS.put(iv, wrapped);
        } catch (Throwable ignored) {}
    }

    public static boolean hasGlass(View view) {
        return view != null && (Boolean.TRUE.equals(view.getTag(TAG_GLASS_ATTACHED)) || TRACKED_VIEWS.containsKey(view));
    }

    public static boolean hasGlassAncestor(View view, int maxLevels) {
        if (view == null) return false;
        android.view.ViewParent p = view.getParent();
        int lvl = 0;
        while (p instanceof View && lvl < maxLevels) {
            if (hasGlass((View) p)) return true;
            p = p.getParent();
            lvl++;
        }
        return false;
    }

    public static void updateTiltAngle(float angleDeg) {
        int updated = 0;
        synchronized (TRACKED_VIEWS) {
            for (Map.Entry<View, LiquidGlassDrawable> entry : TRACKED_VIEWS.entrySet()) {
                View v = entry.getKey();
                LiquidGlassDrawable d = entry.getValue();
                if (v != null && d != null && v.isAttachedToWindow() && v.isShown()) {
                    d.setTiltAngle(angleDeg);
                    if (++updated >= 16) break;
                }
            }
        }
        updated = 0;
        synchronized (TRACKED_ICONS) {
            for (Map.Entry<ImageView, LiquidGlassIconDrawable> entry : TRACKED_ICONS.entrySet()) {
                ImageView iv = entry.getKey();
                LiquidGlassIconDrawable ic = entry.getValue();
                if (iv != null && ic != null && iv.isAttachedToWindow() && iv.isShown()) {
                    ic.setTiltAngle(angleDeg);
                    if (++updated >= 16) break;
                }
            }
        }
    }

    public static void refreshAllAttached(LiquidGlassConfig config) {
        if (config == null) return;
        synchronized (TRACKED_VIEWS) {
            for (Map.Entry<View, LiquidGlassDrawable> entry : TRACKED_VIEWS.entrySet()) {
                View v = entry.getKey();
                LiquidGlassDrawable d = entry.getValue();
                if (v != null && d != null) {
                    float density = v.getContext() != null
                        ? v.getContext().getResources().getDisplayMetrics().density
                        : 3f;
                    d.updateFromConfig(config, density);
                }
            }
        }
        synchronized (TRACKED_ICONS) {
            for (Map.Entry<ImageView, LiquidGlassIconDrawable> entry : TRACKED_ICONS.entrySet()) {
                ImageView iv = entry.getKey();
                LiquidGlassIconDrawable ic = entry.getValue();
                if (iv != null && ic != null) {
                    float density = iv.getContext() != null
                        ? iv.getContext().getResources().getDisplayMetrics().density
                        : 3f;
                    ic.updateFromConfig(config, density);
                }
            }
        }
    }

    public static int resolveControlCenterIconColor(LiquidGlassConfig config, int indexOffset) {
        if (config == null || config.ccIconColor == null || "original".equals(config.ccIconColor)) {
            return 0;
        }
        switch (config.ccIconColor) {
            case "adaptive":
                return config.adaptiveColorRgb != 0 ? config.adaptiveColorRgb : Color.rgb(56, 189, 255);
            case "custom_rgb":
                return config.customColorRgb;
            case "rgb_prism": {
                int[] palette = {
                    Color.rgb(56, 189, 255),
                    Color.rgb(168, 85, 247),
                    Color.rgb(244, 114, 182),
                    Color.rgb(52, 211, 153),
                    Color.rgb(245, 158, 11)
                };
                return palette[Math.abs(indexOffset) % palette.length];
            }
            case "white":
                return Color.WHITE;
            case "crimson":
                return Color.rgb(239, 68, 68);
            case "coral":
                return Color.rgb(251, 113, 133);
            case "rose":
                return Color.rgb(244, 114, 182);
            case "amber":
                return Color.rgb(245, 158, 11);
            case "emerald":
                return Color.rgb(16, 185, 129);
            case "mint":
                return Color.rgb(52, 211, 153);
            case "cyan":
                return Color.rgb(34, 211, 238);
            case "azure":
                return Color.rgb(56, 189, 248);
            case "cobalt":
                return Color.rgb(59, 130, 246);
            case "indigo":
                return Color.rgb(99, 102, 241);
            case "amethyst":
                return Color.rgb(168, 85, 247);
            default:
                return 0;
        }
    }

    public static void applyIconTintIfConfigured(ImageView iv, LiquidGlassConfig config, int indexOffset) {
        if (iv == null || config == null) return;
        int color = resolveControlCenterIconColor(config, indexOffset);
        Object prev = iv.getTag(TAG_LAST_TINT_COLOR);
        if (prev instanceof Integer && ((Integer) prev) == color) return;
        iv.setTag(TAG_LAST_TINT_COLOR, color);
        if (color == 0) {
            iv.clearColorFilter();
        } else {
            iv.setColorFilter(color);
        }
    }

    private static void applyOutlineAndBlur(
        View view,
        LiquidGlassConfig config,
        float cornerPx,
        boolean useHwBlur
    ) {
        try {
            view.setClipToOutline(true);
            view.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View v, Outline outline) {
                    int w = v.getWidth();
                    int h = v.getHeight();
                    if (w > 0 && h > 0) {
                        float r = Math.min(cornerPx, Math.min(w, h) * 0.5f);
                        outline.setRoundRect(0, 0, w, h, r);
                    }
                }
            });
        } catch (Throwable ignored) {}

        if (AdaptivePerformanceEngine.isHardwareBlurAllowed(config, useHwBlur)) {
            tryEnableViewRootBlur(view, AdaptivePerformanceEngine.getEffectiveBlurRadius(config), cornerPx);
        }
    }

    private static void tryEnableViewRootBlur(View view, int blurRadius, float cornerPx) {
        try {
            Object vri = View.class.getMethod("getViewRootImpl").invoke(view);
            if (vri == null) return;
            Method createBlur = vri.getClass().getMethod("createBackgroundBlurDrawable");
            Object blurDrawable = createBlur.invoke(vri);
            if (blurDrawable instanceof Drawable) {
                Method setBlurRadius = blurDrawable.getClass().getMethod("setBlurRadius", int.class);
                setBlurRadius.invoke(blurDrawable, Math.max(8, Math.min(96, blurRadius)));
                try {
                    Method setCornerRadius = blurDrawable.getClass().getMethod("setCornerRadius", float.class);
                    setCornerRadius.invoke(blurDrawable, cornerPx);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }
}
