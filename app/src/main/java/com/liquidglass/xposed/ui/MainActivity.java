package com.liquidglass.xposed.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Choreographer;
import android.view.View;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.liquidglass.xposed.LiquidGlassConfig;
import com.liquidglass.xposed.R;
import com.liquidglass.xposed.anim.IconAnimator;
import com.liquidglass.xposed.render.AdaptivePerformanceEngine;
import com.liquidglass.xposed.render.AdaptiveTintManager;
import com.liquidglass.xposed.render.GlassAttachmentHelper;
import com.liquidglass.xposed.render.TiltShimmerSensor;
import com.liquidglass.xposed.root.RootHelper;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private LiquidGlassConfig config;
    private SharedPreferences prefs;

    private TextView tvLsposedStatus;
    private TextView tvRootStatus;
    private TextView tvBlurStatus;
    private TextView tvAiTierStatus;
    private TextView tvAiHwMetrics;
    private TextView tvHzLabel;
    private TextView tvFpsLabel;

    private TextView tvBlurVal;
    private TextView tvOpacityVal;
    private TextView tvSpecularVal;
    private TextView tvCornerVal;
    private TextView tvRgbHex;
    private View viewRgbSwatch;

    private View previewBackdrop;
    private View previewGlassCard;
    private ImageView previewIcon;

    private SeekBar seekBlur;
    private SeekBar seekOpacity;
    private SeekBar seekSpecular;
    private SeekBar seekCorner;
    private SeekBar seekRgbR;
    private SeekBar seekRgbG;
    private SeekBar seekRgbB;

    private MaterialSwitch swRefraction;
    private MaterialSwitch swAiAdaptive;
    private MaterialSwitch swCcLensBevel;
    private MaterialSwitch swGlassIcons;
    private MaterialSwitch swAdaptiveTint;
    private MaterialSwitch swGyroShimmer;
    private MaterialSwitch swSafetyWatchdog;
    private MaterialSwitch swIconAnimations;
    private MaterialSwitch swNotifications;
    private MaterialSwitch swQs;
    private MaterialSwitch swLockscreen;
    private MaterialSwitch swVolume;
    private MaterialSwitch swDock;
    private MaterialSwitch swDialogs;
    private MaterialSwitch swSettings;

    private MaterialButton btnQuickCcLens;
    private MaterialButton btnQuickGlassIcons;
    private MaterialButton btnQuickAdaptiveTint;
    private MaterialButton btnQuickGyroShimmer;

    private final Map<String, MaterialButton> langButtons = new LinkedHashMap<>();
    private final Map<Integer, MaterialButton> hzButtons = new LinkedHashMap<>();
    private final Map<Integer, MaterialButton> fpsButtons = new LinkedHashMap<>();
    private final Map<String, MaterialButton> presetButtons = new LinkedHashMap<>();
    private final Map<String, MaterialButton> tintButtons = new LinkedHashMap<>();
    private final Map<String, MaterialButton> ccIconColorButtons = new LinkedHashMap<>();
    private final Map<String, MaterialButton> animButtons = new LinkedHashMap<>();

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private boolean bindingUi = false;
    private long lastPreviewUpdateMs = 0L;
    private long lastFrameNs = 0L;
    private int frameCount = 0;
    private int measuredFps = 60;
    private boolean isResumedState = false;

    private final Runnable deferredSaveRunnable = this::saveAndBroadcast;

    private final Choreographer.FrameCallback fpsFrameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!isResumedState) return;
            if (lastFrameNs == 0L) {
                lastFrameNs = frameTimeNanos;
            }
            frameCount++;
            long elapsedNs = frameTimeNanos - lastFrameNs;
            if (elapsedNs >= 1_200_000_000L) {
                measuredFps = Math.max(1, Math.round((frameCount * 1_000_000_000f) / elapsedNs));
                frameCount = 0;
                lastFrameNs = frameTimeNanos;
                refreshTelemetryUi();
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

    public static boolean isModuleActive() {
        return false;
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        LiquidGlassConfig bootCfg = LiquidGlassConfig.fromContext(newBase);
        Locale targetLocale = resolveLocaleForCode(bootCfg.appLanguage);
        Locale.setDefault(targetLocale);
        Configuration conf = new Configuration(newBase.getResources().getConfiguration());
        conf.setLocale(targetLocale);
        conf.setLayoutDirection(targetLocale);
        super.attachBaseContext(newBase.createConfigurationContext(conf));
    }

    private static Locale resolveLocaleForCode(String lang) {
        if ("en".equals(lang)) {
            return Locale.ENGLISH;
        }
        if ("ar".equals(lang)) {
            return new Locale("ar");
        }
        Configuration sysConf = Resources.getSystem().getConfiguration();
        Locale sysLocale = sysConf.getLocales().size() > 0 ? sysConf.getLocales().get(0) : Locale.ENGLISH;
        return sysLocale != null ? sysLocale : Locale.ENGLISH;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = LiquidGlassConfig.openReadablePrefs(this);
        config = LiquidGlassConfig.fromContext(this);
        syncAppCompatLocaleIfMismatched(config.appLanguage);

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        AdaptivePerformanceEngine.init(this);
        AdaptiveTintManager.initForContext(this, config);
        TiltShimmerSensor.ensureStarted(this, config);
        IconAnimator.syncFromConfig(config);

        bindViews();
        setupPreviewBackdrop();
        populateUiFromConfig();
        bindListeners();
        checkSystemStates();
        refreshPreview();
        refreshTelemetryUi();
    }

    private static void syncAppCompatLocaleIfMismatched(String lang) {
        LocaleListCompat desired;
        if ("en".equals(lang)) {
            desired = LocaleListCompat.forLanguageTags("en");
        } else if ("ar".equals(lang)) {
            desired = LocaleListCompat.forLanguageTags("ar");
        } else {
            desired = LocaleListCompat.getEmptyLocaleList();
        }
        if (!desired.equals(AppCompatDelegate.getApplicationLocales())) {
            AppCompatDelegate.setApplicationLocales(desired);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        isResumedState = true;
        lastFrameNs = 0L;
        frameCount = 0;
        AdaptivePerformanceEngine.applyWindowRefreshRate(getWindow(), config);
        Choreographer.getInstance().postFrameCallback(fpsFrameCallback);
        refreshTelemetryUi();
    }

    @Override
    protected void onPause() {
        isResumedState = false;
        Choreographer.getInstance().removeFrameCallback(fpsFrameCallback);
        uiHandler.removeCallbacks(deferredSaveRunnable);
        saveAndBroadcast();
        super.onPause();
    }

    private void bindViews() {
        tvLsposedStatus = findViewById(R.id.tv_lsposed_status);
        tvRootStatus = findViewById(R.id.tv_root_status);
        tvBlurStatus = findViewById(R.id.tv_blur_status);
        tvAiTierStatus = findViewById(R.id.tv_ai_tier_status);
        tvAiHwMetrics = findViewById(R.id.tv_ai_hw_metrics);
        tvHzLabel = findViewById(R.id.tv_hz_label);
        tvFpsLabel = findViewById(R.id.tv_fps_label);

        tvBlurVal = findViewById(R.id.tv_blur_val);
        tvOpacityVal = findViewById(R.id.tv_opacity_val);
        tvSpecularVal = findViewById(R.id.tv_specular_val);
        tvCornerVal = findViewById(R.id.tv_corner_val);
        tvRgbHex = findViewById(R.id.tv_rgb_hex);
        viewRgbSwatch = findViewById(R.id.view_rgb_swatch);

        previewBackdrop = findViewById(R.id.preview_backdrop);
        previewGlassCard = findViewById(R.id.preview_glass_card);
        previewIcon = findViewById(R.id.preview_icon);

        seekBlur = findViewById(R.id.seek_blur);
        seekOpacity = findViewById(R.id.seek_opacity);
        seekSpecular = findViewById(R.id.seek_specular);
        seekCorner = findViewById(R.id.seek_corner);
        seekRgbR = findViewById(R.id.seek_rgb_r);
        seekRgbG = findViewById(R.id.seek_rgb_g);
        seekRgbB = findViewById(R.id.seek_rgb_b);

        swRefraction = findViewById(R.id.sw_refraction);
        swAiAdaptive = findViewById(R.id.sw_ai_adaptive);
        swCcLensBevel = findViewById(R.id.sw_cc_lens_bevel);
        swGlassIcons = findViewById(R.id.sw_glass_icons);
        swAdaptiveTint = findViewById(R.id.sw_adaptive_tint);
        swGyroShimmer = findViewById(R.id.sw_gyro_shimmer);
        swSafetyWatchdog = findViewById(R.id.sw_safety_watchdog);
        swIconAnimations = findViewById(R.id.sw_icon_animations);
        swNotifications = findViewById(R.id.sw_notifications);
        swQs = findViewById(R.id.sw_qs);
        swLockscreen = findViewById(R.id.sw_lockscreen);
        swVolume = findViewById(R.id.sw_volume);
        swDock = findViewById(R.id.sw_dock);
        swDialogs = findViewById(R.id.sw_dialogs);
        swSettings = findViewById(R.id.sw_settings);

        btnQuickCcLens = findViewById(R.id.btn_quick_cc_lens);
        btnQuickGlassIcons = findViewById(R.id.btn_quick_glass_icons);
        btnQuickAdaptiveTint = findViewById(R.id.btn_quick_adaptive_tint);
        btnQuickGyroShimmer = findViewById(R.id.btn_quick_gyro_shimmer);

        langButtons.put("auto", findViewById(R.id.btn_lang_auto));
        langButtons.put("en", findViewById(R.id.btn_lang_en));
        langButtons.put("ar", findViewById(R.id.btn_lang_ar));

        hzButtons.put(0, findViewById(R.id.btn_hz_auto));
        hzButtons.put(60, findViewById(R.id.btn_hz_60));
        hzButtons.put(90, findViewById(R.id.btn_hz_90));
        hzButtons.put(120, findViewById(R.id.btn_hz_120));
        hzButtons.put(144, findViewById(R.id.btn_hz_144));

        fpsButtons.put(0, findViewById(R.id.btn_fps_auto));
        fpsButtons.put(60, findViewById(R.id.btn_fps_60));
        fpsButtons.put(90, findViewById(R.id.btn_fps_90));
        fpsButtons.put(120, findViewById(R.id.btn_fps_120));

        presetButtons.put("ios_clear", findViewById(R.id.btn_preset_clear));
        presetButtons.put("milk", findViewById(R.id.btn_preset_milk));
        presetButtons.put("obsidian", findViewById(R.id.btn_preset_obsidian));

        tintButtons.put("crystal", findViewById(R.id.btn_tint_crystal));
        tintButtons.put("rgb_prism", findViewById(R.id.btn_tint_rgb_prism));
        tintButtons.put("custom_rgb", findViewById(R.id.btn_tint_custom_rgb));
        tintButtons.put("crimson", findViewById(R.id.btn_tint_crimson));
        tintButtons.put("coral", findViewById(R.id.btn_tint_coral));
        tintButtons.put("rose", findViewById(R.id.btn_tint_rose));
        tintButtons.put("amber", findViewById(R.id.btn_tint_amber));
        tintButtons.put("emerald", findViewById(R.id.btn_tint_emerald));
        tintButtons.put("mint", findViewById(R.id.btn_tint_mint));
        tintButtons.put("cyan", findViewById(R.id.btn_tint_cyan));
        tintButtons.put("azure", findViewById(R.id.btn_tint_azure));
        tintButtons.put("cobalt", findViewById(R.id.btn_tint_cobalt));
        tintButtons.put("indigo", findViewById(R.id.btn_tint_indigo));
        tintButtons.put("amethyst", findViewById(R.id.btn_tint_amethyst));
        tintButtons.put("obsidian", findViewById(R.id.btn_tint_obsidian));

        ccIconColorButtons.put("original", findViewById(R.id.btn_cc_icon_original));
        ccIconColorButtons.put("adaptive", findViewById(R.id.btn_cc_icon_adaptive));
        ccIconColorButtons.put("rgb_prism", findViewById(R.id.btn_cc_icon_rgb_prism));
        ccIconColorButtons.put("custom_rgb", findViewById(R.id.btn_cc_icon_custom_rgb));
        ccIconColorButtons.put("white", findViewById(R.id.btn_cc_icon_white));
        ccIconColorButtons.put("crimson", findViewById(R.id.btn_cc_icon_crimson));
        ccIconColorButtons.put("coral", findViewById(R.id.btn_cc_icon_coral));
        ccIconColorButtons.put("rose", findViewById(R.id.btn_cc_icon_rose));
        ccIconColorButtons.put("amber", findViewById(R.id.btn_cc_icon_amber));
        ccIconColorButtons.put("emerald", findViewById(R.id.btn_cc_icon_emerald));
        ccIconColorButtons.put("mint", findViewById(R.id.btn_cc_icon_mint));
        ccIconColorButtons.put("cyan", findViewById(R.id.btn_cc_icon_cyan));
        ccIconColorButtons.put("azure", findViewById(R.id.btn_cc_icon_azure));
        ccIconColorButtons.put("cobalt", findViewById(R.id.btn_cc_icon_cobalt));
        ccIconColorButtons.put("indigo", findViewById(R.id.btn_cc_icon_indigo));
        ccIconColorButtons.put("amethyst", findViewById(R.id.btn_cc_icon_amethyst));

        animButtons.put("spring_bounce", findViewById(R.id.btn_anim_spring));
        animButtons.put("elastic_pop", findViewById(R.id.btn_anim_elastic));
        animButtons.put("fluid_pulse", findViewById(R.id.btn_anim_pulse));
    }

    private void setupPreviewBackdrop() {
        GradientDrawable bg = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            new int[]{Color.rgb(14, 116, 144), Color.rgb(30, 64, 175), Color.rgb(109, 40, 217)}
        );
        bg.setCornerRadius(24f * getResources().getDisplayMetrics().density);
        previewBackdrop.setBackground(bg);

        previewGlassCard.setOnClickListener(v -> {
            IconAnimator.animatePressDown(previewIcon, config.iconAnimStyle);
            v.postDelayed(() -> IconAnimator.animateSpringRelease(previewIcon, config.iconAnimStyle), 110L);
        });
    }

    private void populateUiFromConfig() {
        bindingUi = true;
        try {
            seekBlur.setProgress(config.blurRadius);
            seekOpacity.setProgress(config.glassOpacity);
            seekSpecular.setProgress(config.specularIntensity);
            seekCorner.setProgress(config.cornerRadiusDp);

            int r = Color.red(config.customColorRgb);
            int g = Color.green(config.customColorRgb);
            int b = Color.blue(config.customColorRgb);
            seekRgbR.setProgress(r);
            seekRgbG.setProgress(g);
            seekRgbB.setProgress(b);

            swRefraction.setChecked(config.refractionEnabled);
            swAiAdaptive.setChecked(config.aiAdaptiveMode);
            swCcLensBevel.setChecked(config.ccLensBevel);
            swGlassIcons.setChecked(config.glassIcons);
            swAdaptiveTint.setChecked(config.adaptiveTint);
            swGyroShimmer.setChecked(config.gyroShimmer);
            swSafetyWatchdog.setChecked(config.safetyWatchdog);
            swIconAnimations.setChecked(config.iconAnimations);
            swNotifications.setChecked(config.hookNotifications);
            swQs.setChecked(config.hookQuickSettings);
            swLockscreen.setChecked(config.hookLockscreen);
            swVolume.setChecked(config.hookVolumePanel);
            swDock.setChecked(config.hookLauncherDock);
            swDialogs.setChecked(config.hookDialogs);
            swSettings.setChecked(config.hookSettings);

            updateSliderLabels();
            updateRgbSwatch();
            updateButtonSelections();
        } finally {
            bindingUi = false;
        }
    }

    private void bindListeners() {
        for (Map.Entry<String, MaterialButton> entry : langButtons.entrySet()) {
            final String code = entry.getKey();
            entry.getValue().setOnClickListener(v -> {
                if (code.equals(config.appLanguage)) return;
                config.appLanguage = code;
                if (prefs != null) {
                    prefs.edit().putString(LiquidGlassConfig.KEY_APP_LANGUAGE, code).commit();
                }
                saveAndBroadcast();
                syncAppCompatLocaleIfMismatched(code);
                recreate();
            });
        }

        btnQuickCcLens.setOnClickListener(v -> {
            config.ccLensBevel = !config.ccLensBevel;
            swCcLensBevel.setChecked(config.ccLensBevel);
            applyInstantVisualChange();
        });
        btnQuickGlassIcons.setOnClickListener(v -> {
            config.glassIcons = !config.glassIcons;
            swGlassIcons.setChecked(config.glassIcons);
            applyInstantVisualChange();
        });
        btnQuickAdaptiveTint.setOnClickListener(v -> {
            config.adaptiveTint = !config.adaptiveTint;
            swAdaptiveTint.setChecked(config.adaptiveTint);
            applyInstantVisualChange();
        });
        btnQuickGyroShimmer.setOnClickListener(v -> {
            config.gyroShimmer = !config.gyroShimmer;
            swGyroShimmer.setChecked(config.gyroShimmer);
            TiltShimmerSensor.syncEnabledState(config);
            applyInstantVisualChange();
        });

        for (Map.Entry<Integer, MaterialButton> entry : hzButtons.entrySet()) {
            final int hz = entry.getKey();
            entry.getValue().setOnClickListener(v -> {
                int maxPanelHz = AdaptivePerformanceEngine.getMaxDisplayHz();
                if (hz > maxPanelHz) {
                    Toast.makeText(this, getString(R.string.hz_cap_toast, maxPanelHz), Toast.LENGTH_SHORT).show();
                }
                config.displayRefreshHz = hz;
                AdaptivePerformanceEngine.applyWindowRefreshRate(getWindow(), config);
                updateButtonSelections();
                refreshTelemetryUi();
                saveAndBroadcast();
            });
        }

        for (Map.Entry<Integer, MaterialButton> entry : fpsButtons.entrySet()) {
            final int fps = entry.getKey();
            entry.getValue().setOnClickListener(v -> {
                config.targetFps = fps;
                IconAnimator.syncFromConfig(config);
                updateButtonSelections();
                refreshTelemetryUi();
                saveAndBroadcast();
            });
        }

        for (Map.Entry<String, MaterialButton> entry : presetButtons.entrySet()) {
            final String preset = entry.getKey();
            entry.getValue().setOnClickListener(v -> applyPreset(preset));
        }

        for (Map.Entry<String, MaterialButton> entry : tintButtons.entrySet()) {
            final String tint = entry.getKey();
            entry.getValue().setOnClickListener(v -> {
                config.glassTint = tint;
                applyInstantVisualChange();
            });
        }

        for (Map.Entry<String, MaterialButton> entry : ccIconColorButtons.entrySet()) {
            final String colorKey = entry.getKey();
            entry.getValue().setOnClickListener(v -> {
                config.ccIconColor = colorKey;
                applyInstantVisualChange();
            });
        }

        for (Map.Entry<String, MaterialButton> entry : animButtons.entrySet()) {
            final String anim = entry.getKey();
            entry.getValue().setOnClickListener(v -> {
                config.iconAnimStyle = anim;
                applyInstantVisualChange();
            });
        }

        SeekBar.OnSeekBarChangeListener sliderListener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (bindingUi || !fromUser) return;
                int id = seekBar.getId();
                if (id == R.id.seek_blur) {
                    config.blurRadius = Math.max(4, progress);
                } else if (id == R.id.seek_opacity) {
                    config.glassOpacity = progress;
                } else if (id == R.id.seek_specular) {
                    config.specularIntensity = progress;
                } else if (id == R.id.seek_corner) {
                    config.cornerRadiusDp = Math.max(4, progress);
                } else if (id == R.id.seek_rgb_r || id == R.id.seek_rgb_g || id == R.id.seek_rgb_b) {
                    config.customColorRgb = Color.rgb(
                        seekRgbR.getProgress(),
                        seekRgbG.getProgress(),
                        seekRgbB.getProgress()
                    );
                    updateRgbSwatch();
                }
                updateSliderLabels();
                long now = SystemClock.uptimeMillis();
                if ((now - lastPreviewUpdateMs) >= 16L) {
                    lastPreviewUpdateMs = now;
                    refreshPreview();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                refreshPreview();
                scheduleDeferredSave();
            }
        };

        seekBlur.setOnSeekBarChangeListener(sliderListener);
        seekOpacity.setOnSeekBarChangeListener(sliderListener);
        seekSpecular.setOnSeekBarChangeListener(sliderListener);
        seekCorner.setOnSeekBarChangeListener(sliderListener);
        seekRgbR.setOnSeekBarChangeListener(sliderListener);
        seekRgbG.setOnSeekBarChangeListener(sliderListener);
        seekRgbB.setOnSeekBarChangeListener(sliderListener);

        findViewById(R.id.btn_apply_rgb_glass).setOnClickListener(v -> {
            config.glassTint = "custom_rgb";
            applyInstantVisualChange();
        });
        findViewById(R.id.btn_apply_rgb_icons).setOnClickListener(v -> {
            config.ccIconColor = "custom_rgb";
            applyInstantVisualChange();
        });

        bindSwitch(swRefraction, checked -> config.refractionEnabled = checked);
        bindSwitch(swAiAdaptive, checked -> {
            config.aiAdaptiveMode = checked;
            AdaptivePerformanceEngine.applyWindowRefreshRate(getWindow(), config);
            refreshTelemetryUi();
        });
        bindSwitch(swCcLensBevel, checked -> config.ccLensBevel = checked);
        bindSwitch(swGlassIcons, checked -> config.glassIcons = checked);
        bindSwitch(swAdaptiveTint, checked -> config.adaptiveTint = checked);
        bindSwitch(swGyroShimmer, checked -> {
            config.gyroShimmer = checked;
            TiltShimmerSensor.syncEnabledState(config);
        });
        bindSwitch(swSafetyWatchdog, checked -> config.safetyWatchdog = checked);
        bindSwitch(swIconAnimations, checked -> config.iconAnimations = checked);
        bindSwitch(swNotifications, checked -> config.hookNotifications = checked);
        bindSwitch(swQs, checked -> config.hookQuickSettings = checked);
        bindSwitch(swLockscreen, checked -> config.hookLockscreen = checked);
        bindSwitch(swVolume, checked -> config.hookVolumePanel = checked);
        bindSwitch(swDock, checked -> config.hookLauncherDock = checked);
        bindSwitch(swDialogs, checked -> config.hookDialogs = checked);
        bindSwitch(swSettings, checked -> config.hookSettings = checked);

        findViewById(R.id.btn_enable_blur).setOnClickListener(v ->
            RootHelper.enableWindowBlurAsync((ok, msg) -> runOnUiThread(() -> {
                Toast.makeText(
                    this,
                    ok ? getString(R.string.toast_blur_ok) : getString(R.string.toast_failed_fmt, msg),
                    Toast.LENGTH_SHORT
                ).show();
                checkSystemStates();
            }))
        );

        findViewById(R.id.btn_restart_systemui).setOnClickListener(v ->
            RootHelper.restartSystemUIAsync((ok, msg) -> runOnUiThread(() ->
                Toast.makeText(
                    this,
                    ok ? getString(R.string.toast_sysui_ok) : getString(R.string.toast_failed_fmt, msg),
                    Toast.LENGTH_SHORT
                ).show()
            ))
        );
    }

    private interface SwitchConsumer {
        void accept(boolean checked);
    }

    private void bindSwitch(MaterialSwitch sw, SwitchConsumer consumer) {
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (bindingUi) return;
            consumer.accept(isChecked);
            applyInstantVisualChange();
        });
    }

    private void applyPreset(String preset) {
        config.presetStyle = preset;
        if ("milk".equals(preset)) {
            config.blurRadius = 56;
            config.glassOpacity = 22;
            config.specularIntensity = 82;
            config.glassTint = "crystal";
        } else if ("obsidian".equals(preset)) {
            config.blurRadius = 48;
            config.glassOpacity = 28;
            config.specularIntensity = 88;
            config.glassTint = "obsidian";
        } else {
            config.blurRadius = 44;
            config.glassOpacity = 6;
            config.specularIntensity = 94;
            config.glassTint = "crystal";
        }
        populateUiFromConfig();
        applyInstantVisualChange();
    }

    private void applyInstantVisualChange() {
        IconAnimator.syncFromConfig(config);
        updateButtonSelections();
        refreshPreview();
        scheduleDeferredSave();
    }

    private void scheduleDeferredSave() {
        uiHandler.removeCallbacks(deferredSaveRunnable);
        uiHandler.postDelayed(deferredSaveRunnable, 120L);
    }

    private void saveAndBroadcast() {
        if (prefs != null && config != null) {
            config.saveTo(prefs);
            try {
                sendBroadcast(config.toIntent());
            } catch (Throwable ignored) {}
        }
    }

    private void refreshPreview() {
        if (previewGlassCard == null || config == null) return;
        GlassAttachmentHelper.attachGlass(
            previewGlassCard,
            config,
            config.cornerRadiusDp,
            false,
            config.ccLensBevel
        );
        if (config.glassIcons) {
            GlassAttachmentHelper.wrapImageViewIcon(previewIcon, config, 14);
        }
        if (config.iconAnimations) {
            IconAnimator.attachSpringTouch(previewIcon, config.iconAnimStyle);
        }
        GlassAttachmentHelper.refreshAllAttached(config);
    }

    private void updateSliderLabels() {
        tvBlurVal.setText(getString(R.string.blur_val_fmt, config.blurRadius));
        tvOpacityVal.setText(getString(R.string.opacity_val_fmt, config.glassOpacity));
        tvSpecularVal.setText(getString(R.string.specular_val_fmt, config.specularIntensity));
        tvCornerVal.setText(getString(R.string.corner_val_fmt, config.cornerRadiusDp));
    }

    private void updateRgbSwatch() {
        int r = Color.red(config.customColorRgb);
        int g = Color.green(config.customColorRgb);
        int b = Color.blue(config.customColorRgb);
        tvRgbHex.setText(getString(R.string.rgb_hex_fmt, r, g, b, r, g, b));

        GradientDrawable swatch = new GradientDrawable();
        swatch.setShape(GradientDrawable.OVAL);
        swatch.setColor(config.customColorRgb);
        swatch.setStroke(3, Color.argb(140, 255, 255, 255));
        viewRgbSwatch.setBackground(swatch);
    }

    private void updateButtonSelections() {
        int activeStroke = Color.rgb(56, 189, 248);
        int activeFill = Color.argb(46, 56, 189, 248);
        int idleStroke = Color.argb(56, 148, 163, 184);
        int idleFill = Color.TRANSPARENT;

        styleToggleButton(btnQuickCcLens, config.ccLensBevel, activeFill, activeStroke, idleFill, idleStroke);
        styleToggleButton(btnQuickGlassIcons, config.glassIcons, activeFill, activeStroke, idleFill, idleStroke);
        styleToggleButton(btnQuickAdaptiveTint, config.adaptiveTint, activeFill, activeStroke, idleFill, idleStroke);
        styleToggleButton(btnQuickGyroShimmer, config.gyroShimmer, activeFill, activeStroke, idleFill, idleStroke);

        for (Map.Entry<String, MaterialButton> e : langButtons.entrySet()) {
            styleToggleButton(e.getValue(), e.getKey().equals(config.appLanguage), activeFill, activeStroke, idleFill, idleStroke);
        }
        for (Map.Entry<Integer, MaterialButton> e : hzButtons.entrySet()) {
            styleToggleButton(e.getValue(), e.getKey() == config.displayRefreshHz, activeFill, activeStroke, idleFill, idleStroke);
        }
        for (Map.Entry<Integer, MaterialButton> e : fpsButtons.entrySet()) {
            styleToggleButton(e.getValue(), e.getKey() == config.targetFps, activeFill, activeStroke, idleFill, idleStroke);
        }
        for (Map.Entry<String, MaterialButton> e : presetButtons.entrySet()) {
            styleToggleButton(e.getValue(), e.getKey().equals(config.presetStyle), activeFill, activeStroke, idleFill, idleStroke);
        }
        for (Map.Entry<String, MaterialButton> e : tintButtons.entrySet()) {
            styleToggleButton(e.getValue(), e.getKey().equals(config.glassTint), activeFill, activeStroke, idleFill, idleStroke);
        }
        for (Map.Entry<String, MaterialButton> e : ccIconColorButtons.entrySet()) {
            styleToggleButton(e.getValue(), e.getKey().equals(config.ccIconColor), activeFill, activeStroke, idleFill, idleStroke);
        }
        for (Map.Entry<String, MaterialButton> e : animButtons.entrySet()) {
            styleToggleButton(e.getValue(), e.getKey().equals(config.iconAnimStyle), activeFill, activeStroke, idleFill, idleStroke);
        }
    }

    private void styleToggleButton(
        MaterialButton btn,
        boolean selected,
        int activeFill,
        int activeStroke,
        int idleFill,
        int idleStroke
    ) {
        if (btn == null) return;
        btn.setBackgroundTintList(ColorStateList.valueOf(selected ? activeFill : idleFill));
        btn.setStrokeColor(ColorStateList.valueOf(selected ? activeStroke : idleStroke));
        btn.setStrokeWidth(selected ? 3 : 2);
    }

    private void checkSystemStates() {
        boolean active = isModuleActive();
        tvLsposedStatus.setText(active ? R.string.lsposed_active : R.string.lsposed_inactive);
        tvLsposedStatus.setTextColor(active ? Color.rgb(52, 211, 153) : Color.rgb(251, 191, 36));

        boolean blurOk = RootHelper.isWindowBlurEnabled(this);
        tvBlurStatus.setText(blurOk ? R.string.blur_supported : R.string.blur_disabled);

        RootHelper.checkRootAsync((ok, msg) -> runOnUiThread(() -> {
            tvRootStatus.setText(ok ? R.string.root_granted : R.string.root_denied);
            tvRootStatus.setTextColor(ok ? Color.rgb(52, 211, 153) : Color.rgb(248, 113, 113));
        }));
    }

    private void refreshTelemetryUi() {
        AdaptivePerformanceEngine.TelemetrySnapshot snap = AdaptivePerformanceEngine.getSnapshot(this, config);

        String tierName;
        if (!config.aiAdaptiveMode) {
            tierName = getString(R.string.ai_tier_manual);
        } else {
            switch (snap.tier) {
                case AdaptivePerformanceEngine.TIER_ECO_BOOST:
                    tierName = getString(R.string.ai_tier_eco);
                    break;
                case AdaptivePerformanceEngine.TIER_EFFICIENT:
                    tierName = getString(R.string.ai_tier_efficient);
                    break;
                case AdaptivePerformanceEngine.TIER_BALANCED:
                    tierName = getString(R.string.ai_tier_balanced);
                    break;
                default:
                    tierName = getString(R.string.ai_tier_ultra);
                    break;
            }
        }

        int blurPct = Math.round(snap.blurScale * 100f);
        tvAiTierStatus.setText(getString(
            R.string.ai_summary_fmt,
            tierName,
            snap.effectiveRefreshHz,
            snap.effectiveFps,
            blurPct,
            snap.aiScore
        ));

        String powerLabel = snap.isCharging
            ? getString(R.string.ai_charge_charging)
            : (snap.powerSaveMode ? getString(R.string.ai_charge_powersave) : getString(R.string.ai_charge_battery));

        tvAiHwMetrics.setText(getString(
            R.string.ai_hw_fmt,
            snap.cpuCores,
            snap.cpuLoadPct,
            snap.ramUsedPct,
            snap.availRamMb,
            powerLabel,
            snap.batteryPct,
            snap.batteryTempC,
            snap.currentDisplayHz,
            snap.maxDisplayHz,
            measuredFps
        ));

        tvHzLabel.setText(getString(R.string.hz_label_fmt, snap.maxDisplayHz));
        tvFpsLabel.setText(getString(R.string.fps_label_fmt, snap.effectiveRefreshHz));
    }
}
