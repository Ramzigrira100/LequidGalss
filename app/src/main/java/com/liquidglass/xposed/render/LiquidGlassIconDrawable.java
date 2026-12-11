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
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;

import com.liquidglass.xposed.LiquidGlassConfig;

public class LiquidGlassIconDrawable extends Drawable {

    private final Drawable wrappedIcon;
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF boundsF = new RectF();
    private final RectF insetF = new RectF();
    private final RectF glossF = new RectF();
    private final Path clipPath = new Path();
    private final Matrix tiltMatrix = new Matrix();

    private int cornerDp;
    private float density = 3f;
    private int tintRgb = Color.rgb(56, 189, 255);
    private float specular = 0.94f;
    private float tiltDeg = 0f;
    private int cachedSize = -1;
    private int cachedSig = 0;

    private Shader cachedRimShader;

    public LiquidGlassIconDrawable(Drawable inner, LiquidGlassConfig config, int cornerDp) {
        this.wrappedIcon = inner;
        this.cornerDp = cornerDp;
        rimPaint.setStyle(Paint.Style.STROKE);
        innerRimPaint.setStyle(Paint.Style.STROKE);
        updateFromConfig(config, 3f);
    }

    public Drawable getWrappedIcon() {
        return wrappedIcon;
    }

    public void setTiltAngle(float angleDeg) {
        if (Math.abs(this.tiltDeg - angleDeg) >= 0.5f) {
            this.tiltDeg = angleDeg;
            if (cachedRimShader != null && !boundsF.isEmpty()) {
                tiltMatrix.reset();
                tiltMatrix.setRotate(tiltDeg, boundsF.centerX(), boundsF.centerY());
                cachedRimShader.setLocalMatrix(tiltMatrix);
            }
            invalidateSelf();
        }
    }

    public void updateFromConfig(LiquidGlassConfig config, float density) {
        if (density > 0.5f) this.density = density;
        if (config == null) return;
        int sig = config.configSignature();
        if (sig == cachedSig && cachedSize > 0) return;
        cachedSig = sig;
        this.specular = Math.max(0.2f, Math.min(1.0f, config.specularIntensity / 100f));
        this.tintRgb = LiquidGlassDrawable.resolveTintRgb(config);
        cachedSize = -1;
        invalidateSelf();
    }

    @Override
    protected void onBoundsChange(Rect bounds) {
        super.onBoundsChange(bounds);
        boundsF.set(bounds);
        rebuildShaders();
    }

    private void rebuildShaders() {
        int w = Math.round(boundsF.width());
        int h = Math.round(boundsF.height());
        if (w <= 0 || h <= 0) return;
        int sizeKey = (w << 16) ^ h;
        if (sizeKey == cachedSize) return;
        cachedSize = sizeKey;

        float r = Math.min(cornerDp * density, Math.min(w, h) * 0.34f);
        clipPath.reset();
        clipPath.addRoundRect(boundsF, r, r, Path.Direction.CW);

        int tr = Color.red(tintRgb);
        int tg = Color.green(tintRgb);
        int tb = Color.blue(tintRgb);

        bgPaint.setShader(new LinearGradient(
            0f, 0f, w * 0.4f, h,
            new int[]{
                Color.argb(95, Math.min(255, tr + 35), Math.min(255, tg + 35), Math.min(255, tb + 35)),
                Color.argb(46, tr, tg, tb),
                Color.argb(72, Math.max(0, tr - 20), Math.max(0, tg - 10), Math.min(255, tb + 25))
            },
            new float[]{0f, 0.55f, 1f},
            Shader.TileMode.CLAMP
        ));

        glossF.set(
            boundsF.left + w * 0.1f,
            boundsF.top + h * 0.05f,
            boundsF.right - w * 0.1f,
            boundsF.top + h * 0.46f
        );
        glossPaint.setShader(new LinearGradient(
            0f, glossF.top, 0f, glossF.bottom,
            new int[]{
                Color.argb(Math.round(145 * specular), 255, 255, 255),
                Color.argb(Math.round(28 * specular), 255, 255, 255),
                Color.argb(0, 255, 255, 255)
            },
            new float[]{0f, 0.55f, 1f},
            Shader.TileMode.CLAMP
        ));

        cachedRimShader = new SweepGradient(
            boundsF.centerX(), boundsF.centerY(),
            new int[]{
                Color.argb(Math.round(200 * specular), 255, 255, 255),
                Color.argb(Math.round(140 * specular), 56, 189, 255),
                Color.argb(Math.round(150 * specular), 192, 132, 252),
                Color.argb(Math.round(180 * specular), 255, 255, 255),
                Color.argb(Math.round(130 * specular), 52, 211, 153),
                Color.argb(Math.round(200 * specular), 255, 255, 255)
            },
            null
        );
        rimPaint.setShader(cachedRimShader);

        if (wrappedIcon != null) {
            int pad = Math.round(Math.min(w, h) * 0.14f);
            wrappedIcon.setBounds(
                Math.round(boundsF.left) + pad,
                Math.round(boundsF.top) + pad,
                Math.round(boundsF.right) - pad,
                Math.round(boundsF.bottom) - pad
            );
        }
    }

    @Override
    public void draw(Canvas canvas) {
        if (boundsF.isEmpty()) return;
        rebuildShaders();

        float w = boundsF.width();
        float h = boundsF.height();
        float r = Math.min(cornerDp * density, Math.min(w, h) * 0.34f);

        int save = canvas.save();
        canvas.clipPath(clipPath);
        canvas.drawRoundRect(boundsF, r, r, bgPaint);

        if (wrappedIcon != null) {
            wrappedIcon.draw(canvas);
        }

        canvas.drawRoundRect(glossF, r * 0.7f, r * 0.7f, glossPaint);
        canvas.restoreToCount(save);

        float stroke = Math.max(1.2f, 1.1f * density);
        float half = stroke * 0.5f;
        insetF.set(boundsF.left + half, boundsF.top + half, boundsF.right - half, boundsF.bottom - half);
        float ir = Math.max(1f, r - half);

        innerRimPaint.setStrokeWidth(stroke * 1.4f);
        innerRimPaint.setColor(Color.argb(38, 0, 10, 25));
        canvas.drawRoundRect(insetF, ir, ir, innerRimPaint);

        rimPaint.setStrokeWidth(stroke);
        canvas.drawRoundRect(insetF, ir, ir, rimPaint);
    }

    @Override
    public void setAlpha(int alpha) {
        bgPaint.setAlpha(alpha);
        glossPaint.setAlpha(alpha);
        rimPaint.setAlpha(alpha);
        if (wrappedIcon != null) wrappedIcon.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        if (wrappedIcon != null) wrappedIcon.setColorFilter(colorFilter);
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
