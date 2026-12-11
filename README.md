# Liquid Glass Xposed (Android 12–15+)

Pure iOS-style Liquid Glass rendering engine (blur, specular crystal rim, 3D lens bevel, AGSL refraction shader, adaptive tinting, gyroscope shimmer, and spring physics) for Android via LSPosed / Xposed & Root.

## Highlights

- **Fixed System Settings Liquid Glass (`SettingsHook`)**:
  - Multi-depth `PreferenceGroup` / `MaterialCardView` container detection and transparent card fill clearing (`com.android.settings`, `com.transsion.settings`, `com.xos.settings`, `com.google.android.apps.settings`, `*.settings`).
  - Debounced `Fragment.onViewCreated`, `Activity.onWindowFocusChanged`, layout, and scroll listeners so dynamically loaded Settings screens and bottom search bars (`Search` / `Rechercher` / `بحث`) render cleanly without covering collapsing headers.
- **Full Bilingual Localization (English & Arabic)**:
  - Complete `values/strings.xml` (English) and `values-ar/strings.xml` (Arabic) with RTL support and in-app language switcher (`System` / `English` / `العربية`).
- **Smoothness & Performance Optimizations**:
  - Shader, gradient, and `Matrix` caching inside `LiquidGlassDrawable` and `LiquidGlassIconDrawable` (zero per-frame shader allocations).
  - Hardware-accelerated `.withLayer()` icon spring animations, cached UI button references, throttled slider previews, and passive `Choreographer` FPS monitoring synced with AI Adaptive tiers (`60 / 90 / 120 / 144 Hz`).

## Build

```bash
./gradlew assembleDebug
```

Requirements: Android SDK 34 (`minSdk 31`, `targetSdk 34`), JDK 17, LSPosed/Xposed API 82.
