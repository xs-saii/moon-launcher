package com.fluxlauncher.mod.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

public class FluxConfigTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void setup() {
        FluxConfigManager.init(tempDir);
    }

    @Test
    void testDefaultValues() {
        FluxConfig config = FluxConfigManager.get();
        assertNotNull(config);
        assertTrue(config.masterEnabled);
        assertFalse(config.antiCheatWarningAcknowledged);
        assertEquals("key.keyboard.right.shift", config.menuKeyName);
        assertEquals(0xFFFFFF, config.accentColor);

        // 1. FPS
        assertTrue(config.fps.enabled);
        assertTrue(config.fps.showFrameTime);
        assertEquals(6, config.fps.x);
        assertEquals(6, config.fps.y);

        // 2. CPS
        assertTrue(config.cps.enabled);
        assertTrue(config.cps.showRmb);

        // 3. Keystrokes
        assertTrue(config.keystrokes.enabled);
        assertTrue(config.keystrokes.showSpace);
        assertTrue(config.keystrokes.showMouseButtons);

        // 4. Coordinates
        assertTrue(config.coords.enabled);
        assertTrue(config.coords.showDirection);
        assertFalse(config.coords.showChunkCoords);

        // 5. Ping
        assertTrue(config.ping.enabled);
        assertTrue(config.ping.showServerAddress);

        // 6. Armor
        assertTrue(config.armor.enabled);
        assertFalse(config.armor.horizontal);
        assertTrue(config.armor.showDurabilityBar);

        // 7. Freelook
        assertTrue(config.freelook.enabled);
        assertEquals("key.keyboard.left.alt", config.freelook.keyName);

        // 8. Zoom
        assertTrue(config.zoom.enabled);
        assertEquals(4.0f, config.zoom.zoomFactor);
        assertEquals("key.keyboard.c", config.zoom.keyName);

        // 9. Movement
        assertTrue(config.movement.toggleSprint);
        assertFalse(config.movement.toggleSneak);

        // 10. Screenshot
        assertTrue(config.screenshot.enabled);
        assertTrue(config.screenshot.copyToClipboard);

        // 11. HUD Editor
        assertTrue(config.hudEditor.snapToGrid);

        // Optional Motion Blur
        assertFalse(config.motionBlur.enabled);
        assertEquals(60, config.motionBlur.autoDisableBelowFps);
    }

    @Test
    void testSaveAndReload() {
        FluxConfig config = FluxConfigManager.get();
        config.fps.enabled = false;
        config.fps.x = 120;
        config.zoom.zoomFactor = 6.5f;
        FluxConfigManager.save();

        // Simulate reload
        FluxConfigManager.init(tempDir);
        FluxConfig reloaded = FluxConfigManager.get();
        assertFalse(reloaded.fps.enabled);
        assertEquals(120, reloaded.fps.x);
        assertEquals(6.5f, reloaded.zoom.zoomFactor);
    }

    @Test
    void testCorruptConfigRecovery() throws IOException {
        Path configFile = tempDir.resolve("fluxmod.json");
        // Write invalid JSON
        Files.writeString(configFile, "{ invalid json content !!! @#$@%#^& }");

        // Reload should catch exception, backup the corrupt file, and regenerate defaults
        FluxConfigManager.init(tempDir);
        FluxConfig recovered = FluxConfigManager.get();
        assertNotNull(recovered);
        assertTrue(recovered.fps.enabled);

        // Check that a corrupt backup file was created
        File[] files = tempDir.toFile().listFiles((dir, name) -> name.startsWith("fluxmod.json.corrupt_"));
        assertNotNull(files);
        assertTrue(files.length > 0, "Expected a corrupt backup file to exist");
    }

    @Test
    void testResetToDefaults() {
        FluxConfig config = FluxConfigManager.get();
        config.zoom.zoomFactor = 9.9f;
        config.masterEnabled = false;
        FluxConfigManager.save();

        FluxConfigManager.resetToDefaults();
        FluxConfig reset = FluxConfigManager.get();
        assertTrue(reset.masterEnabled);
        assertEquals(4.0f, reset.zoom.zoomFactor);
    }

    @Test
    void testAntiCheatWarningText() {
        assertNotNull(FluxConfig.ANTI_CHEAT_WARNING);
        assertTrue(FluxConfig.ANTI_CHEAT_WARNING.contains("competitive servers"));
    }
}
