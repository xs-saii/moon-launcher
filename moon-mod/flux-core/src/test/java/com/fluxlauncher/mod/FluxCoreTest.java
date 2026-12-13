package com.fluxlauncher.mod;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.hud.CpsTracker;
import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxAnimationUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class FluxCoreTest {

    @Test
    void testConfigDefaults() {
        FluxConfig cfg = new FluxConfig();
        assertTrue(cfg.masterEnabled, "Master switch should be enabled by default");
        assertEquals("FLUX", cfg.theme, "Default theme should be FLUX");
        assertTrue(cfg.fps.enabled, "FPS module should be enabled by default");
        assertTrue(cfg.keystrokes.enabled, "Keystrokes module should be enabled by default");
        assertTrue(cfg.armor.enabled, "Armor HUD should be enabled by default");
    }

    @Test
    void testThemeParsingAndColors() {
        assertEquals(FluxTheme.Theme.FLUX, FluxTheme.Theme.fromString("flux"));
        assertEquals(FluxTheme.Theme.BLACK, FluxTheme.Theme.fromString("BLACK"));
        assertEquals(FluxTheme.Theme.ROSE, FluxTheme.Theme.fromString("rose"));
        assertEquals(FluxTheme.Theme.FLUX, FluxTheme.Theme.fromString("invalid"));

        int fullAlpha = FluxTheme.withAlpha(0x00FF00, 1.0f);
        assertEquals(0xFF00FF00, fullAlpha);

        int halfAlpha = FluxTheme.withAlpha(0xFF0000, 0.5f);
        assertEquals(0x7F, (halfAlpha >>> 24) & 0xFF);

        int lerped = FluxTheme.lerpColor(0.5f, 0x00000000, 0xFFFFFFFF);
        assertNotEquals(0, lerped);
    }

    @Test
    void testAnimationDamping() {
        float start = 0.0f;
        float target = 100.0f;
        float next = FluxAnimationUtils.damp(start, target, 14.0f, 0.016f);
        assertTrue(next > start, "Damped value should advance toward target");
        assertTrue(next < target, "Damped value should not overshoot exponential target");

        float atTarget = FluxAnimationUtils.damp(99.9999f, 100.0f, 14.0f, 0.016f);
        assertEquals(100.0f, atTarget, 0.001f);
    }

    @Test
    void testCpsTracker() {
        CpsTracker.recordLeftClick();
        CpsTracker.recordLeftClick();
        int cps = CpsTracker.getLeftCps();
        assertTrue(cps >= 2, "CPS should be at least 2 after two quick clicks");
    }
}
