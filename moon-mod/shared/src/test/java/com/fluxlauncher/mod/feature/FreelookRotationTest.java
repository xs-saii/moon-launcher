package com.fluxlauncher.mod.feature;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class FreelookRotationTest {

    @Test
    void testPitchClampingMath() {
        float minPitch = -90.0f;
        float maxPitch = 90.0f;

        float clampedHigh = Math.min(maxPitch, Math.max(minPitch, 120.0f));
        float clampedLow = Math.min(maxPitch, Math.max(minPitch, -110.0f));
        float clampedNormal = Math.min(maxPitch, Math.max(minPitch, 45.0f));

        assertTrue(clampedHigh <= 90.0f);
        assertTrue(clampedLow >= -90.0f);
        assertTrue(clampedNormal == 45.0f);
    }

    @Test
    void testDefaultState() {
        assertFalse(FreelookManager.isActive());
    }
}
