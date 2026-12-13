package com.fluxlauncher.mod.config;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AnimationsConfigTest {

    @Test
    void testLegacyDefaultsPreserved() {
        FluxConfig.AnimationsConfig anim = new FluxConfig.AnimationsConfig();
        assertTrue(anim.enabled);
        assertEquals(1, anim.mode);
        assertTrue(anim.oldReequip);
        assertTrue(anim.swordBlocking);
        assertTrue(anim.smallSpear);
        assertEquals(0.88f, anim.mainScale);
        assertEquals(0.88f, anim.offScale);
    }

    @Test
    void testLrcParserAndSyncLookup() {
        String sample = "[00:12.50]First line\n[00:16.200]Second line\n[01:02.00]Chorus";
        var lines = com.fluxlauncher.mod.music.FluxLyricsService.parseLrc(sample);
        assertEquals(3, lines.size());
        assertEquals(12500L, lines.get(0).timeMs);
        assertEquals("First line", lines.get(0).text);
        assertEquals(16200L, lines.get(1).timeMs);
        assertEquals(62000L, lines.get(2).timeMs);
        assertEquals(-1, com.fluxlauncher.mod.music.FluxLyricsService.findActiveLineIndex(lines, 10000L));
        assertEquals(0, com.fluxlauncher.mod.music.FluxLyricsService.findActiveLineIndex(lines, 14000L));
        assertEquals(1, com.fluxlauncher.mod.music.FluxLyricsService.findActiveLineIndex(lines, 16200L));
        assertEquals(2, com.fluxlauncher.mod.music.FluxLyricsService.findActiveLineIndex(lines, 63000L));
        assertEquals(-1, com.fluxlauncher.mod.music.FluxLyricsService.findActiveLineIndex(lines, 70000L));
    }

    @Test
    void testPresetsApplyCleanly() {
        FluxConfig.AnimationsConfig anim = new FluxConfig.AnimationsConfig();

        anim.applyPreset("COMPETITIVE");
        assertEquals("COMPETITIVE", anim.preset);
        assertTrue(anim.mainScale < 0.9f);
        assertTrue(anim.swayIntensity < 0.4f);
        assertFalse(anim.smoothEquip);

        anim.applyPreset("MODERN");
        assertEquals("MODERN", anim.preset);
        assertEquals(2, anim.mode);
        assertTrue(anim.smoothEquip);

        anim.applyPreset("CINEMATIC");
        assertEquals("CINEMATIC", anim.preset);
        assertTrue(anim.swayIntensity > 1.0f);
        assertTrue(anim.inertiaIntensity > 1.0f);

        anim.applyPreset("CLASSIC");
        assertEquals("CLASSIC", anim.preset);
        assertEquals(1, anim.mode);
        assertEquals(0.0f, anim.swayIntensity);
        assertEquals(0.0f, anim.inertiaIntensity);
        assertEquals(0.0f, anim.movementIntensity);
    }
}
