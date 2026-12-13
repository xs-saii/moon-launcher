package com.fluxlauncher.mod.vector;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Pure-Java motion controller coordinating screen open transitions,
 * smooth list scrolling, and spring-smoothed UI interactions.
 */
public final class FluxMenuMotion {
    private static final float SCREEN_OPEN_SPEED = 14.0f;
    private static final float SCROLL_SMOOTH_SPEED = 18.0f;
    private static final float MAX_DT = 0.033f;

    private static Object activeScreen;
    private static float screenOpenProgress = 1.0f;
    private static long lastScreenNanos = 0L;
    private static boolean screenJustOpened = false;

    public static final class ScrollState {
        public double targetScrollY;
        public double visualScrollY;
        public long lastNanos;
        public boolean initialized;
    }

    private static final Map<Object, ScrollState> SCROLL_STATES = new WeakHashMap<>();
    private static final ThreadLocal<Boolean> APPLYING_SCROLL = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private FluxMenuMotion() {}

    public static void reset() {
        activeScreen = null;
        screenOpenProgress = 1.0f;
        lastScreenNanos = 0L;
        screenJustOpened = false;
        SCROLL_STATES.clear();
        APPLYING_SCROLL.set(Boolean.FALSE);
    }

    public static float stepValue(float cur, float target, float dt, float speed) {
        if (dt <= 0f) return cur;
        float clampedDt = Math.min(MAX_DT, dt);
        float factor = 1.0f - (float) Math.exp(-speed * clampedDt);
        float next = cur + (target - cur) * factor;
        if (Math.abs(target - next) < 0.001f) return target;
        return next;
    }

    public static float easeOutCubic(float t) {
        float c = Math.max(0f, Math.min(1f, t));
        float inv = 1f - c;
        return 1f - inv * inv * inv;
    }

    public static float stepScreen(Object screen) {
        return stepScreen(screen, System.nanoTime());
    }

    public static float stepScreen(Object screen, long nowNanos) {
        if (screen == null) {
            activeScreen = null;
            screenOpenProgress = 1.0f;
            lastScreenNanos = nowNanos;
            screenJustOpened = false;
            return 1.0f;
        }
        if (screen != activeScreen) {
            activeScreen = screen;
            screenOpenProgress = 0.0f;
            lastScreenNanos = nowNanos;
            screenJustOpened = true;
            return 0.0f;
        }
        if (lastScreenNanos == 0L) {
            lastScreenNanos = nowNanos;
            return screenOpenProgress;
        }
        float dt = (nowNanos - lastScreenNanos) / 1_000_000_000.0f;
        if (dt > 0.0002f) {
            lastScreenNanos = nowNanos;
            if (screenJustOpened) {
                screenJustOpened = false;
                dt = Math.min(dt, 0.016f);
            }
            screenOpenProgress = stepValue(screenOpenProgress, 1.0f, dt, SCREEN_OPEN_SPEED);
        }
        return screenOpenProgress;
    }

    public static float stepScreenWithDt(Object screen, float dt) {
        if (screen == null) {
            activeScreen = null;
            screenOpenProgress = 1.0f;
            return 1.0f;
        }
        if (screen != activeScreen) {
            activeScreen = screen;
            screenOpenProgress = 0.0f;
            return 0.0f;
        }
        screenOpenProgress = stepValue(screenOpenProgress, 1.0f, Math.max(0f, dt), SCREEN_OPEN_SPEED);
        return screenOpenProgress;
    }

    public static float getScreenProgress(Object screen) {
        if (screen == null || screen != activeScreen) {
            return 1.0f;
        }
        return easeOutCubic(screenOpenProgress);
    }

    public static float getScreenScale(Object screen) {
        float eased = getScreenProgress(screen);
        return 0.955f + 0.045f * eased;
    }

    public static float getScreenOffsetY(Object screen) {
        float eased = getScreenProgress(screen);
        return (1.0f - eased) * 14.0f;
    }

    public static float getScreenAlpha(Object screen) {
        float eased = getScreenProgress(screen);
        return Math.max(0f, Math.min(1f, 0.25f + 0.75f * eased));
    }

    public static boolean isApplyingScroll() {
        return Boolean.TRUE.equals(APPLYING_SCROLL.get());
    }

    public static void runApplyingScroll(Runnable action) {
        APPLYING_SCROLL.set(Boolean.TRUE);
        try {
            action.run();
        } finally {
            APPLYING_SCROLL.set(Boolean.FALSE);
        }
    }

    public static void onWheelScroll(Object list, double currentScrollY, double deltaPixels, double maxScrollY) {
        if (list == null) return;
        double clampedMax = Math.max(0.0, maxScrollY);
        ScrollState state = SCROLL_STATES.computeIfAbsent(list, k -> new ScrollState());
        if (!state.initialized) {
            double clampedCur = Math.max(0.0, Math.min(clampedMax, currentScrollY));
            state.targetScrollY = clampedCur;
            state.visualScrollY = clampedCur;
            state.lastNanos = System.nanoTime();
            state.initialized = true;
        }
        state.targetScrollY = Math.max(0.0, Math.min(clampedMax, state.targetScrollY + deltaPixels));
    }

    public static void onExternalSetScroll(Object list, double scrollY, double maxScrollY) {
        if (list == null || isApplyingScroll()) return;
        double clampedMax = Math.max(0.0, maxScrollY);
        double clamped = Math.max(0.0, Math.min(clampedMax, scrollY));
        ScrollState state = SCROLL_STATES.computeIfAbsent(list, k -> new ScrollState());
        state.targetScrollY = clamped;
        state.visualScrollY = clamped;
        state.lastNanos = System.nanoTime();
        state.initialized = true;
    }

    public static double stepScroll(Object list, double currentScrollY, double maxScrollY) {
        long now = System.nanoTime();
        if (list == null) return Math.max(0.0, Math.min(Math.max(0.0, maxScrollY), currentScrollY));
        ScrollState state = SCROLL_STATES.get(list);
        float dt = 0.016f;
        if (state != null && state.initialized && state.lastNanos != 0L) {
            dt = Math.max(0f, Math.min(MAX_DT, (now - state.lastNanos) / 1_000_000_000.0f));
        }
        double next = stepScroll(list, currentScrollY, maxScrollY, dt);
        ScrollState after = SCROLL_STATES.get(list);
        if (after != null) {
            after.lastNanos = now;
        }
        return next;
    }

    public static double stepScroll(Object list, double currentScrollY, double maxScrollY, float dt) {
        double clampedMax = Math.max(0.0, maxScrollY);
        double clampedCur = Math.max(0.0, Math.min(clampedMax, currentScrollY));
        if (list == null) return clampedCur;
        ScrollState state = SCROLL_STATES.computeIfAbsent(list, k -> new ScrollState());
        if (!state.initialized) {
            state.targetScrollY = clampedCur;
            state.visualScrollY = clampedCur;
            state.lastNanos = System.nanoTime();
            state.initialized = true;
            return clampedCur;
        }
        state.targetScrollY = Math.max(0.0, Math.min(clampedMax, state.targetScrollY));
        float clampedDt = Math.max(0f, Math.min(MAX_DT, dt));
        if (clampedDt > 0f) {
            double factor = 1.0 - Math.exp(-SCROLL_SMOOTH_SPEED * clampedDt);
            state.visualScrollY += (state.targetScrollY - state.visualScrollY) * factor;
            if (Math.abs(state.targetScrollY - state.visualScrollY) < 0.05) {
                state.visualScrollY = state.targetScrollY;
            }
        }
        state.visualScrollY = Math.max(0.0, Math.min(clampedMax, state.visualScrollY));
        return state.visualScrollY;
    }

    public static ScrollState peekScrollState(Object list) {
        return list == null ? null : SCROLL_STATES.get(list);
    }
}
