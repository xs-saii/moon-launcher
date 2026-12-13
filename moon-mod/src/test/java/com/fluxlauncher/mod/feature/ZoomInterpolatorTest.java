package com.fluxlauncher.mod.feature;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ZoomInterpolatorTest {

    @Test
    void testFovMultiplier() {
        ZoomManager.reset();
        assertEquals(1.0f, ZoomManager.getFovMultiplier(), 0.001f);
        assertEquals(1.0f, ZoomManager.getCurrentZoom(), 0.001f);
    }

    @Test
    void testLerpMathematicalBounds() {
        float start = 1.0f;
        float target = 4.0f;
        float speed = 0.2f;

        // Simulate 10 lerp steps
        float current = start;
        for (int i = 0; i < 10; i++) {
            current = current + speed * (target - current);
            assertTrue(current >= 1.0f && current <= 4.0f, "Zoom value exceeded bounds: " + current);
        }
        assertTrue(current > 3.0f, "Zoom failed to converge towards target: " + current);
    }
}
