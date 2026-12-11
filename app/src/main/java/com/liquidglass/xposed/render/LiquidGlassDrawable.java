package com.liquidglass.xposed.render;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.os.Build;

import com.liquidglass.xposed.LiquidGlassConfig;

public class LiquidGlassDrawable extends Drawable {

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint causticPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF boundsF = new RectF();
    private final RectF insetBoundsF = new RectF();
    private final Path clipPath = new Path();
    private final Matrix tiltMatrix = new Matrix();

    private float cornerRadiusPx;
    private int customCornerDp;
    private boolean lensBevel;
    private boolean foregroundRimOnly = false;
    private float density = 3f;

    private int blurRadius = 44;
    private int glassOpacity = 6;
    private int specularIntensity = 94;
    private boolean refractionEnabled = true;
    private boolean agslAllowed = true;
    private boolean lensBevelAllowed = true;
    private int tintRgb = Color.WHITE;
    private boolean isObsidian = false;
    private boolean isMilk = false;
    private boolean isRgbPrism = false;
    private float tiltDeg = 0f;

    private int cachedW = -1;
    private int cachedH = -1;
    private int cachedConfigSig = 0;
    private Shader cachedFillShader;
    private Shader cachedRimShader;
    private Shader cachedLensShader;
    private Shader cachedCausticShader;
    private RuntimeShader cachedAgslShader;

    public LiquidGlassDrawable(LiquidGlassConfig config, int cornerDp, boolean lensBevel) {
        this.customCornerDp = cornerDp;
        this.lensBevel = lensBevel;
        borderPaint.setStyle(Paint.Style.STROKE);
        innerShadowPaint.setStyle(Paint.Style.STROKE);
        causticPaint.setStyle(Paint.Style.STROKE);
        updateFromConfig(config, 3f);
    }

    public void setDensity(float density) {
        if (density > 0.5f && Math.abs(this.density - density) > 0.05f) {
            this.density = density;
            this.cornerRadiusPx = Math.max(2f, customCornerDp * density);
            invalidateShaderCache();
        }
    }

    public void setCornerDp(int cornerDp) {
        if (this.customCornerDp != cornerDp) {
            this.customCornerDp = cornerDp;
            this.cornerRadiusPx = Math.max(2f, cornerDp * density);
            invalidateShaderCache();
            invalidateSelf();
        }
    }

    public void setLensBevel(boolean lensBevel) {
        if (this.lensBevel != lensBevel) {
            this.lensBevel = lensBevel;
            invalidateShaderCache();
            invalidateSelf();
        }
    }

    public void setForegroundRimOnly(boolean foregroundRimOnly) {
        if (this.foregroundRimOnly != foregroundRimOnly) {
            this.foregroundRimOnly = foregroundRimOnly;
            invalidateSelf();
        }
    }

    public void setTiltAngle(float angleDeg) {
        if (Math.abs(this.tiltDeg - angleDeg) >= 0.4f) {
            this.tiltDeg = angleDeg;
            updateTiltTransform();
            invalidateSelf();
        }
    }

    public void updateFromConfig(LiquidGlassConfig config, float viewDensity) {
        if (viewDensity > 0.5f) {
            this.density = viewDensity;
        }
        if (config == null) return;

        int sig = config.configSignature();
        if (sig == cachedConfigSig && cachedW > 0) {
            return;
        }
        cachedConfigSig = sig;

        this.blurRadius = AdaptivePerformanceEngine.getEffectiveBlurRadius(config);
        this.glassOpacity = config.glassOpacity;
        this.specularIntensity = config.specularIntensity;
        int effCornerDp = customCornerDp > 0 ? customCornerDp : config.cornerRadiusDp;
        this.cornerRadiusPx = Math.max(2f, effCornerDp * this.density);
        this.refractionEnabled = config.refractionEnabled;
        this.agslAllowed = AdaptivePerformanceEngine.isAgslAllowed(config);
        this.lensBevelAllowed = AdaptivePerformanceEngine.isLensBevelAllowed(config, lensBevel);

        String preset = config.presetStyle != null ? config.presetStyle : "ios_clear";
        this.isObsidian = "obsidian".equals(preset) || "obsidian".equals(config.glassTint);
        this.isMilk = "milk".equals(preset);
        this.isRgbPrism = "rgb_prism".equals(config.glassTint);
        this.tintRgb = resolveTintRgb(config);

        invalidateShaderCache();
        invalidateSelf();
    }

    public static int resolveTintRgb(LiquidGlassConfig config) {
        if (config == null) return Color.rgb(220, 240, 255);
        if (config.adaptiveTint && config.adaptiveColorRgb != 0 && "crystal".equals(config.glassTint)) {
            return config.adaptiveColorRgb;
        }
        String t = config.glassTint != null ? config.glassTint : "crystal";
        switch (t) {
            case "adaptive":
                return config.adaptiveColorRgb != 0 ? config.adaptiveColorRgb : Color.rgb(56, 189, 255);
            case "custom_rgb":
                return config.customColorRgb;
            case "rgb_prism":
                return Color.rgb(56, 189, 255);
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
            case "obsidian":
                return Color.rgb(18, 22, 34);
            case "crystal":
            default:
                return Color.rgb(225, 242, 255);
        }
    }

    private void invalidateShaderCache() {
        cachedW = -1;
        cachedH = -1;
        cachedFillShader = null;
        cachedRimShader = null;
        cachedLensShader = null;
        cachedCausticShader = null;
        cachedAgslShader = null;
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        boundsF.set(bounds);
        clipPath.reset();
        float r = Math.min(cornerRadiusPx, Math.min(boundsF.width(), boundsF.height()) * 0.5f);
        clipPath.addRoundRect(boundsF, r, r, Path.Direction.CW);
        ensureShaders();
    }

    private void ensureShaders() {
        int w = Math.round(boundsF.width());
        int h = Math.round(boundsF.height());
        if (w <= 0 || h <= 0) return;
        if (w == cachedW && h == cachedH && cachedFillShader != null) return;

        cachedW = w;
        cachedH = h;

        float op = Math.max(0.02f, Math.min(0.65f, glassOpacity / 100f));
        float spec = Math.max(0.05f, Math.min(1.0f, specularIntensity / 100f));

        int r = Color.red(tintRgb);
        int g = Color.green(tintRgb);
        int b = Color.blue(tintRgb);

        int topAlpha = Math.round(Math.min(220, (op * 255f) + (isMilk ? 52f : 16f)));
        int midAlpha = Math.round(Math.min(180, op * 210f));
        int botAlpha = Math.round(Math.min(200, (op * 235f) + 12f));

        int topCol = isObsidian
            ? Color.argb(Math.max(46, topAlpha), 28, 34, 48)
            : Color.argb(topAlpha, Math.min(255, r + 30), Math.min(255, g + 30), Math.min(255, b + 30));
        int midCol = isObsidian
            ? Color.argb(Math.max(36, midAlpha), 14, 18, 28)
            : Color.argb(midAlpha, r, g, b);
        int botCol = isObsidian
            ? Color.argb(Math.max(54, botAlpha), 22, 26, 40)
            : Color.argb(botAlpha, Math.max(0, r - 12), Math.max(0, g - 8), Math.min(255, b + 14));

        cachedFillShader = new LinearGradient(
            0f, 0f, w * 0.35f, h,
            new int[]{topCol, midCol, botCol},
            new float[]{0f, 0.52f, 1f},
            Shader.TileMode.CLAMP
        );
        fillPaint.setShader(cachedFillShader);

        if (lensBevelAllowed) {
            int bevelTop = Color.argb(Math.round(54 * spec), 255, 255, 255);
            int bevelMid = Color.argb(0, 255, 255, 255);
            int bevelBot = Color.argb(Math.round(28 * spec), 185, 230, 255);
            cachedLensShader = new LinearGradient(
                0f, 0f, 0f, h,
                new int[]{bevelTop, bevelMid, bevelBot},
                new float[]{0f, 0.42f, 1f},
                Shader.TileMode.CLAMP
            );
            lensPaint.setShader(cachedLensShader);
        } else {
            cachedLensShader = null;
            lensPaint.setShader(null);
        }

        int brightRim = Color.argb(Math.round(165 * spec), 255, 255, 255);
        int softRim = Color.argb(Math.round(38 * spec), r, g, b);
        int midRim = Color.argb(Math.round(92 * spec), 210, 240, 255);
        if (isRgbPrism) {
            cachedRimShader = new SweepGradient(
                w * 0.5f, h * 0.5f,
                new int[]{
                    Color.argb(Math.round(175 * spec), 56, 189, 255),
                    Color.argb(Math.round(175 * spec), 168, 85, 247),
                    Color.argb(Math.round(175 * spec), 244, 114, 182),
                    Color.argb(Math.round(175 * spec), 52, 211, 153),
                    Color.argb(Math.round(175 * spec), 56, 189, 255)
                },
                null
            );
        } else {
            cachedRimShader = new LinearGradient(
                0f, 0f, w, h,
                new int[]{brightRim, softRim, midRim, brightRim},
                new float[]{0f, 0.36f, 0.72f, 1f},
                Shader.TileMode.CLAMP
            );
        }
        borderPaint.setShader(cachedRimShader);

        cachedCausticShader = new LinearGradient(
            0f, 0f, w * 0.85f, h * 0.65f,
            new int[]{
                Color.argb(Math.round(78 * spec), 255, 255, 255),
                Color.argb(Math.round(28 * spec), 125, 211, 252),
                Color.argb(0, 255, 255, 255)
            },
            new float[]{0f, 0.35f, 1f},
            Shader.TileMode.CLAMP
        );
        causticPaint.setShader(cachedCausticShader);

        if (refractionEnabled && agslAllowed && LiquidGlassShaders.isAgslSupported()
            && w >= Math.round(180 * density) && h >= Math.round(90 * density)) {
            float rPx = Math.min(cornerRadiusPx, Math.min(w, h) * 0.5f);
            cachedAgslShader = LiquidGlassShaders.createLiquidShader(
                w, h, rPx,
                Math.max(0.35f, spec),
                tiltDeg,
                tintRgb
            );
            shaderPaint.setShader(cachedAgslShader);
        } else {
            cachedAgslShader = null;
            shaderPaint.setShader(null);
        }

        updateTiltTransform();
    }

    private void updateTiltTransform() {
        int w = cachedW;
        int h = cachedH;
        if (w <= 0 || h <= 0) return;

        if (cachedRimShader != null) {
            tiltMatrix.reset();
            tiltMatrix.setRotate(tiltDeg * 0.7f, w * 0.5f, h * 0.5f);
            cachedRimShader.setLocalMatrix(tiltMatrix);
        }
        if (cachedCausticShader != null) {
            tiltMatrix.reset();
            tiltMatrix.setTranslate(tiltDeg * 1.4f, Math.abs(tiltDeg) * 0.5f);
            cachedCausticShader.setLocalMatrix(tiltMatrix);
        }
        if (cachedAgslShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            float rPx = Math.min(cornerRadiusPx, Math.min(w, h) * 0.5f);
            float spec = Math.max(0.35f, specularIntensity / 100f);
            LiquidGlassShaders.updateLiquidShader(cachedAgslShader, w, h, rPx, spec, tiltDeg, tintRgb);
        }
    }

    @Override
    public void draw(Canvas canvas) {
        if (boundsF.isEmpty()) return;
        ensureShaders();

        float r = Math.min(cornerRadiusPx, Math.min(boundsF.width(), boundsF.height()) * 0.5f);

        if (!foregroundRimOnly) {
            canvas.drawRoundRect(boundsF, r, r, fillPaint);
            if (cachedAgslShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                canvas.drawRoundRect(boundsF, r, r, shaderPaint);
            }
        }

        if (cachedLensShader != null && lensBevelAllowed) {
            canvas.drawRoundRect(boundsF, r, r, lensPaint);
        }

        float strokeW = Math.max(1.2f, 1.15f * density);
        float inset = strokeW * 1.05f;
        insetBoundsF.set(
            boundsF.left + inset,
            boundsF.top + inset,
            boundsF.right - inset,
            boundsF.bottom - inset
        );
        float insetR = Math.max(1f, r - inset);

        if (lensBevelAllowed) {
            innerShadowPaint.setStrokeWidth(strokeW * 1.6f);
            innerShadowPaint.setColor(Color.argb(isObsidian ? 70 : 34, 0, 12, 28));
            canvas.drawRoundRect(insetBoundsF, insetR, insetR, innerShadowPaint);
        }

        causticPaint.setStrokeWidth(strokeW * 1.1f);
        canvas.drawRoundRect(insetBoundsF, insetR, insetR, causticPaint);

        borderPaint.setStrokeWidth(strokeW);
        canvas.drawRoundRect(insetBoundsF, insetR, insetR, borderPaint);
    }

    public int getBlurRadius() {
        return blurRadius;
    }

    @Override
    public void setAlpha(int alpha) {
        fillPaint.setAlpha(alpha);
        borderPaint.setAlpha(alpha);
        lensPaint.setAlpha(alpha);
        causticPaint.setAlpha(alpha);
        shaderPaint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        fillPaint.setColorFilter(colorFilter);
        borderPaint.setColorFilter(colorFilter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
