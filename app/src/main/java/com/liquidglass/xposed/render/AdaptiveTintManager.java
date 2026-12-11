package com.liquidglass.xposed.render;

import android.app.WallpaperColors;
import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;

import com.liquidglass.xposed.LiquidGlassConfig;

public final class AdaptiveTintManager {

    private static volatile int wallpaperColorRgb = 0;
    private static volatile int mediaColorRgb = 0;
    private static volatile boolean wallpaperInitialized = false;

    private AdaptiveTintManager() {}

    public static void initForContext(Context context, LiquidGlassConfig config) {
        if (context == null || config == null) return;
        if (!wallpaperInitialized && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            wallpaperInitialized = true;
            try {
                WallpaperManager wm = WallpaperManager.getInstance(context.getApplicationContext());
                if (wm != null) {
                    WallpaperColors colors = wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM);
                    if (colors != null) {
                        Color primary = colors.getPrimaryColor();
                        if (primary != null) {
                            wallpaperColorRgb = primary.toArgb();
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        syncToConfig(config);
    }

    public static void updateFromMediaDrawable(Drawable drawable, LiquidGlassConfig config) {
        if (drawable == null || config == null) return;
        try {
            Bitmap bmp;
            if (drawable instanceof BitmapDrawable && ((BitmapDrawable) drawable).getBitmap() != null) {
                bmp = ((BitmapDrawable) drawable).getBitmap();
            } else {
                bmp = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bmp);
                drawable.setBounds(0, 0, 12, 12);
                drawable.draw(c);
            }
            Bitmap scaled = Bitmap.createScaledBitmap(bmp, 8, 8, true);
            long rSum = 0, gSum = 0, bSum = 0;
            int count = 0;
            for (int y = 0; y < scaled.getHeight(); y++) {
                for (int x = 0; x < scaled.getWidth(); x++) {
                    int px = scaled.getPixel(x, y);
                    if (Color.alpha(px) > 60) {
                        rSum += Color.red(px);
                        gSum += Color.green(px);
                        bSum += Color.blue(px);
                        count++;
                    }
                }
            }
            if (count > 0) {
                mediaColorRgb = Color.rgb((int) (rSum / count), (int) (gSum / count), (int) (bSum / count));
                syncToConfigAndRefresh(config);
            }
        } catch (Throwable ignored) {}
    }

    public static void clearMediaTint(LiquidGlassConfig config) {
        mediaColorRgb = 0;
        syncToConfigAndRefresh(config);
    }

    public static void syncToConfig(LiquidGlassConfig config) {
        if (config == null) return;
        if (mediaColorRgb != 0) {
            config.adaptiveColorRgb = mediaColorRgb;
        } else if (wallpaperColorRgb != 0) {
            config.adaptiveColorRgb = wallpaperColorRgb;
        }
    }

    public static void syncToConfigAndRefresh(LiquidGlassConfig config) {
        syncToConfig(config);
        GlassAttachmentHelper.refreshAllAttached(config);
    }
}
