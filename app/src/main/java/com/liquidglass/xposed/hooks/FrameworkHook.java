package com.liquidglass.xposed.hooks;

import android.app.Dialog;
import android.view.View;
import android.view.Window;

import com.liquidglass.xposed.LiquidGlassConfig;
import com.liquidglass.xposed.render.GlassAttachmentHelper;
import com.liquidglass.xposed.safety.SafetyWatchdog;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class FrameworkHook {

    private FrameworkHook() {}

    public static void hook(XC_LoadPackage.LoadPackageParam lpparam, LiquidGlassConfig config) {
        if (lpparam == null || config == null) return;
        try {
            XposedBridge.hookAllMethods(Dialog.class, "show", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    config.reloadIfNeeded(false);
                    if (!config.hookDialogs) return;
                    Dialog dialog = (Dialog) param.thisObject;
                    Window window = dialog.getWindow();
                    if (window == null) return;
                    SystemUIHook.applyWindowBlur(window, config);
                    View content = window.findViewById(android.R.id.content);
                    if (content != null) {
                        GlassAttachmentHelper.attachControlCenterGlass(
                            content,
                            config,
                            Math.min(28, config.cornerRadiusDp),
                            true
                        );
                    }
                }
            });

            Class<?> alertController = XposedHelpers.findClassIfExists(
                "com.android.internal.app.AlertController",
                lpparam.classLoader
            );
            if (alertController != null) {
                XposedBridge.hookAllMethods(alertController, "setupView", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        config.reloadIfNeeded(false);
                        if (!config.hookDialogs) return;
                        try {
                            Object mWindow = XposedHelpers.getObjectField(param.thisObject, "mWindow");
                            if (mWindow instanceof Window) {
                                SystemUIHook.applyWindowBlur((Window) mWindow, config);
                            }
                            Object parentPanel = XposedHelpers.getObjectField(param.thisObject, "mParentPanel");
                            if (parentPanel instanceof View) {
                                GlassAttachmentHelper.attachControlCenterGlass(
                                    (View) parentPanel,
                                    config,
                                    Math.min(28, config.cornerRadiusDp),
                                    true
                                );
                            }
                        } catch (Throwable ignored) {}
                    }
                });
            }
        } catch (Throwable t) {
            SafetyWatchdog.reportHookError("FrameworkHook", t);
        }
    }
}
