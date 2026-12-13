package com.fluxlauncher.mod.vector;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class MenuMotionTest {

    @BeforeEach
    void setUp() {
        FluxMenuMotion.reset();
    }

    @Test
    void screenTransitionResetsOnScreenSwitchAndConverges() {
        Object multiplayer = new Object();
        Object options = new Object();

        float start = FluxMenuMotion.stepScreenWithDt(multiplayer, 0.016f);
        assertEquals(0.0f, start, 1e-4f);
        assertEquals(0.955f, FluxMenuMotion.getScreenScale(multiplayer), 1e-3f);
        assertEquals(14.0f, FluxMenuMotion.getScreenOffsetY(multiplayer), 1e-2f);
        assertEquals(0.25f, FluxMenuMotion.getScreenAlpha(multiplayer), 1e-3f);

        for (int i = 0; i < 40; i++) {
            FluxMenuMotion.stepScreenWithDt(multiplayer, 0.016f);
        }
        assertEquals(1.0f, FluxMenuMotion.getScreenProgress(multiplayer), 1e-3f);
        assertEquals(1.0f, FluxMenuMotion.getScreenScale(multiplayer), 1e-3f);
        assertEquals(0.0f, FluxMenuMotion.getScreenOffsetY(multiplayer), 1e-2f);
        assertEquals(1.0f, FluxMenuMotion.getScreenAlpha(multiplayer), 1e-3f);

        // Switching screens starts a fresh transition
        float switched = FluxMenuMotion.stepScreenWithDt(options, 0.016f);
        assertEquals(0.0f, switched, 1e-4f);
        assertEquals(0.955f, FluxMenuMotion.getScreenScale(options), 1e-3f);
        assertEquals(1.0f, FluxMenuMotion.getScreenProgress(multiplayer), 1e-4f);
    }

    @Test
    void nanoTimeStepAdvancesSmoothlyOverFrames() {
        Object keybinds = new Object();
        long t0 = 1_000_000_000L;
        assertEquals(0.0f, FluxMenuMotion.stepScreen(keybinds, t0), 1e-4f);

        // Within same sub-millisecond frame, does not advance prematurely
        float sameFrame = FluxMenuMotion.stepScreen(keybinds, t0 + 100_000L);
        assertEquals(0.0f, sameFrame, 1e-4f);

        // First frame after heavy Screen.init() caps dt to 16ms so transition never snaps past 50%
        float nextFrame = FluxMenuMotion.stepScreen(keybinds, t0 + 120_000_000L);
        assertTrue(nextFrame > 0.1f && nextFrame < 0.35f, "expected partial progress, got " + nextFrame);
    }

    @Test
    void smoothScrollAccumulatesClampsAndConverges() {
        Object list = new Object();
        FluxMenuMotion.onWheelScroll(list, 0.0, 60.0, 200.0);
        FluxMenuMotion.onWheelScroll(list, 0.0, 60.0, 200.0);
        FluxMenuMotion.onWheelScroll(list, 0.0, 500.0, 200.0);

        FluxMenuMotion.ScrollState st = FluxMenuMotion.peekScrollState(list);
        assertNotNull(st);
        assertEquals(200.0, st.targetScrollY, 1e-4);

        double first = FluxMenuMotion.stepScroll(list, 0.0, 200.0, 0.016f);
        assertTrue(first > 20.0 && first < 120.0, "expected eased first step, got " + first);

        double pos = first;
        for (int i = 0; i < 45; i++) {
            pos = FluxMenuMotion.stepScroll(list, pos, 200.0, 0.016f);
        }
        assertEquals(200.0, pos, 0.1);
    }

    @Test
    void externalScrollSyncsExceptDuringInternalApply() {
        Object list = new Object();
        FluxMenuMotion.onWheelScroll(list, 0.0, 120.0, 300.0);

        // Internal apply should NOT overwrite targetScrollY
        FluxMenuMotion.runApplyingScroll(() -> FluxMenuMotion.onExternalSetScroll(list, 35.0, 300.0));
        assertEquals(120.0, FluxMenuMotion.peekScrollState(list).targetScrollY, 1e-4);

        // External thumb drag / programmatic reset DOES sync target and visual scroll
        FluxMenuMotion.onExternalSetScroll(list, 80.0, 300.0);
        assertEquals(80.0, FluxMenuMotion.peekScrollState(list).targetScrollY, 1e-4);
        assertEquals(80.0, FluxMenuMotion.peekScrollState(list).visualScrollY, 1e-4);
    }

    @Test
    void stepValueClampsLargeDeltaTime() {
        float val = FluxMenuMotion.stepValue(0f, 1f, 5.0f, 15f);
        float expectedClamped = FluxMenuMotion.stepValue(0f, 1f, 0.033f, 15f);
        assertEquals(expectedClamped, val, 1e-5f);
    }
}
