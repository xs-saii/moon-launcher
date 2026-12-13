package com.fluxlauncher.mod.util;

/**
 * High-performance, frame-rate independent animation and easing engine for Flux Client.
 * Eliminates refresh-rate dependency and discrete stepping stutter.
 */
public final class FluxAnimationUtils {

    private FluxAnimationUtils() {}

    /**
     * Frame-rate independent exponential smoothing towards a target.
     * 
     * @param current Current animated value.
     * @param target  Target value.
     * @param speed   Responsiveness factor (e.g. 14.0f for smooth UI, 20.0f for snappy switches).
     * @param dt      Delta time in seconds (e.g. 0.016s for 60fps).
     * @return The smoothly updated value.
     */
    public static float damp(float current, float target, float speed, float dt) {
        if (Math.abs(target - current) < 0.0005f) {
            return target;
        }
        float clampedDt = Math.max(0.0f, Math.min(0.1f, dt));
        float factor = 1.0f - (float) Math.exp(-speed * clampedDt);
        return current + (target - current) * factor;
    }

    /**
     * Smooth cubic ease-out curve.
     */
    public static float easeOutCubic(float t) {
        float f = Math.max(0.0f, Math.min(1.0f, t)) - 1.0f;
        return f * f * f + 1.0f;
    }

    /**
     * Smooth overshoot ease-out back curve for tactile modal pops.
     */
    public static float easeOutBack(float t) {
        float c1 = 1.70158f;
        float c3 = c1 + 1.0f;
        float f = Math.max(0.0f, Math.min(1.0f, t)) - 1.0f;
        return 1.0f + c3 * f * f * f + c1 * f * f;
    }

    /**
     * Smooth quad ease-out curve.
     */
    public static float easeOutQuad(float t) {
        float clamped = Math.max(0.0f, Math.min(1.0f, t));
        return clamped * (2.0f - clamped);
    }

    /**
     * Linear interpolation.
     */
    public static float lerp(float a, float b, float t) {
        return a + (b - a) * Math.max(0.0f, Math.min(1.0f, t));
    }
}
