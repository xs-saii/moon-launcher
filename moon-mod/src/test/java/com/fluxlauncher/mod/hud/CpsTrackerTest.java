package com.fluxlauncher.mod.hud;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class CpsTrackerTest {

    @BeforeEach
    void setup() {
        CpsTracker.reset();
    }

    @Test
    void testClickCounting() {
        assertEquals(0, CpsTracker.getLeftCps());
        assertEquals(0, CpsTracker.getRightCps());

        CpsTracker.recordLeftClick();
        CpsTracker.recordLeftClick();
        CpsTracker.recordLeftClick();

        CpsTracker.recordRightClick();

        assertEquals(3, CpsTracker.getLeftCps());
        assertEquals(1, CpsTracker.getRightCps());
    }

    @Test
    void testTimestampEviction() {
        long[] buffer = new long[128];
        long now = 10000L;

        // 3 clicks within 1000ms (9100, 9500, 9900)
        buffer[0] = 9100L;
        buffer[1] = 9500L;
        buffer[2] = 9900L;
        assertEquals(3, CpsTracker.calculateCps(buffer, 3, 3, now));

        // 1 click older than 1000ms (8900)
        long[] olderBuffer = new long[128];
        olderBuffer[0] = 8900L;
        olderBuffer[1] = 9500L;
        assertEquals(1, CpsTracker.calculateCps(olderBuffer, 2, 2, now));
    }
}
