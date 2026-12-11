package com.liquidglass.xposed.render;

import android.graphics.Color;
import android.graphics.RuntimeShader;
import android.os.Build;

public final class LiquidGlassShaders {

    private static final String AGSL_LIQUID_GLASS = ""
        + "uniform float2 uResolution;\n"
        + "uniform float uCornerRadius;\n"
        + "uniform float uIntensity;\n"
        + "uniform float uTiltDeg;\n"
        + "uniform float4 uTint;\n"
        + "float roundedBoxSdf(float2 p, float2 b, float r) {\n"
        + "    float2 q = abs(p) - b + float2(r);\n"
        + "    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;\n"
        + "}\n"
        + "half4 main(float2 fragCoord) {\n"
        + "    float2 res = max(uResolution, float2(1.0));\n"
        + "    float2 halfSize = res * 0.5;\n"
        + "    float2 p = fragCoord - halfSize;\n"
        + "    float r = min(uCornerRadius, min(halfSize.x, halfSize.y));\n"
        + "    float d = roundedBoxSdf(p, halfSize, r);\n"
        + "    if (d > 0.5) return half4(0.0);\n"
        + "    float edgeBand = clamp(1.0 - abs(d) / max(6.0, r * 0.48), 0.0, 1.0);\n"
        + "    float2 uv = fragCoord / res;\n"
        + "    float tiltRad = radians(uTiltDeg);\n"
        + "    float2 lightDir = normalize(float2(cos(tiltRad - 0.9), sin(tiltRad - 0.9)));\n"
        + "    float2 grad = normalize(p + float2(0.0001));\n"
        + "    float fresnel = pow(edgeBand, 1.75);\n"
        + "    float spec = pow(max(0.0, dot(grad, lightDir)), 3.0) * fresnel;\n"
        + "    float caustic = 0.5 + 0.5 * sin((uv.x * 7.5 + uv.y * 5.0) + tiltRad * 2.2);\n"
        + "    float prismR = fresnel * (0.16 + 0.14 * caustic);\n"
        + "    float prismG = fresnel * (0.18 + 0.10 * (1.0 - caustic));\n"
        + "    float prismB = fresnel * (0.24 + 0.16 * sin(uv.y * 6.0 - tiltRad));\n"
        + "    float3 base = uTint.rgb * (0.12 + 0.22 * edgeBand) + float3(prismR, prismG, prismB) * 0.55;\n"
        + "    base += float3(1.0) * spec * 0.65 * uIntensity;\n"
        + "    float alpha = clamp((0.05 + fresnel * 0.24 + spec * 0.34) * uIntensity, 0.0, 0.72);\n"
        + "    return half4(base * alpha, alpha);\n"
        + "}\n";

    private LiquidGlassShaders() {}

    public static boolean isAgslSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU;
    }

    public static RuntimeShader createLiquidShader(
        float width,
        float height,
        float cornerPx,
        float intensity,
        float tiltDeg,
        int tintArgb
    ) {
        if (!isAgslSupported()) return null;
        try {
            RuntimeShader shader = new RuntimeShader(AGSL_LIQUID_GLASS);
            updateLiquidShader(shader, width, height, cornerPx, intensity, tiltDeg, tintArgb);
            return shader;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void updateLiquidShader(
        RuntimeShader shader,
        float width,
        float height,
        float cornerPx,
        float intensity,
        float tiltDeg,
        int tintArgb
    ) {
        if (shader == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return;
        try {
            shader.setFloatUniform("uResolution", Math.max(1f, width), Math.max(1f, height));
            shader.setFloatUniform("uCornerRadius", Math.max(0f, cornerPx));
            shader.setFloatUniform("uIntensity", Math.max(0f, Math.min(1.5f, intensity)));
            shader.setFloatUniform("uTiltDeg", tiltDeg);
            shader.setFloatUniform(
                "uTint",
                Color.red(tintArgb) / 255f,
                Color.green(tintArgb) / 255f,
                Color.blue(tintArgb) / 255f,
                1.0f
            );
        } catch (Throwable ignored) {}
    }
}
