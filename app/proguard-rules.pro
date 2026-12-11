-keep class com.liquidglass.xposed.LiquidGlassHook { *; }
-keep class com.liquidglass.xposed.ui.MainActivity {
    public static boolean isModuleActive();
}
