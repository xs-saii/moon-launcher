package com.fluxlauncher.mod.theme;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class FluxThemeTest {

    @Test
    void testLerpColor() {
        int black = 0xFF000000;
        int white = 0xFFFFFFFF;

        // t = 0 -> start
        assertEquals(black, FluxTheme.lerpColor(0.0f, black, white));
        // t = 1 -> end
        assertEquals(white, FluxTheme.lerpColor(1.0f, black, white));

        // t = 0.5 -> midpoint grey
        int mid = FluxTheme.lerpColor(0.5f, black, white);
        int r = (mid >> 16) & 0xFF;
        assertTrue(r >= 127 && r <= 128);
    }

    @Test
    void testWithAlpha() {
        int base = 0x0038BDF8;
        int withFullAlpha = FluxTheme.withAlpha(base, 1.0f);
        assertEquals(0xFF38BDF8, withFullAlpha);

        int withHalfAlpha = FluxTheme.withAlpha(base, 0.5f);
        int a = (withHalfAlpha >> 24) & 0xFF;
        assertTrue(a >= 127 && a <= 128);
    }
}
