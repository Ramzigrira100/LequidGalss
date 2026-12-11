package com.liquidglass.xposed.render;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;

import com.liquidglass.xposed.LiquidGlassConfig;

public final class TiltShimmerSensor {

    private static volatile boolean registered = false;
    private static volatile boolean enabled = true;
    private static volatile SensorManager sensorManager;
    private static volatile Sensor accelSensor;
    private static volatile LiquidGlassConfig activeConfig;
    private static volatile long lastDispatchMs = 0L;
    private static volatile float lastAngleDeg = 0f;

    private static final SensorEventListener LISTENER = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            if (!enabled || event == null || event.values == null || event.values.length < 2) return;
            long now = SystemClock.uptimeMillis();
            long minInterval = Math.max(50L, AdaptivePerformanceEngine.getGyroIntervalMs(activeConfig) * 2L);
            if ((now - lastDispatchMs) < minInterval) return;

            float gx = event.values[0];
            float gy = event.values[1];
            float angle = Math.max(-36f, Math.min(36f, (gx * 4.2f) - (gy * 1.6f)));
            float minDelta = Math.max(2.2f, AdaptivePerformanceEngine.getGyroMinAngleDelta(activeConfig));
            if (Math.abs(angle - lastAngleDeg) < minDelta) return;

            lastDispatchMs = now;
            lastAngleDeg = angle;
            GlassAttachmentHelper.updateTiltAngle(angle);
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {}
    };

    private TiltShimmerSensor() {}

    public static synchronized void ensureStarted(Context context, LiquidGlassConfig config) {
        activeConfig = config;
        enabled = config != null && config.gyroShimmer;
        if (registered || context == null) return;
        try {
            sensorManager = (SensorManager) context.getApplicationContext().getSystemService(Context.SENSOR_SERVICE);
            if (sensorManager != null) {
                accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                if (accelSensor != null && enabled) {
                    sensorManager.registerListener(LISTENER, accelSensor, SensorManager.SENSOR_DELAY_UI);
                    registered = true;
                }
            }
        } catch (Throwable ignored) {}
    }

    public static synchronized void syncEnabledState(LiquidGlassConfig config) {
        activeConfig = config;
        boolean shouldEnable = config != null && config.gyroShimmer;
        if (shouldEnable == enabled) return;
        enabled = shouldEnable;
        try {
            if (sensorManager == null || accelSensor == null) return;
            if (enabled && !registered) {
                sensorManager.registerListener(LISTENER, accelSensor, SensorManager.SENSOR_DELAY_UI);
                registered = true;
            } else if (!enabled && registered) {
                sensorManager.unregisterListener(LISTENER);
                registered = false;
                GlassAttachmentHelper.updateTiltAngle(0f);
            }
        } catch (Throwable ignored) {}
    }
}
