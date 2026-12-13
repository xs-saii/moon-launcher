package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FluxHudLayoutTest {
    @Test
    void positionsScaleAcrossViewportWhileStayingWithinBounds() {
        assertEquals(650, FluxHudLayout.position(400, 100, 900, 1400));
        assertEquals(0, FluxHudLayout.position(0, 100, 900, 1400));
        assertEquals(1_300, FluxHudLayout.position(800, 100, 900, 1400));
    }

    @Test
    void autoAnchorsAndCollapsedViewportsAreSafe() {
        assertEquals(-1, FluxHudLayout.position(-1, 100, 900, 1400));
        assertEquals(0, FluxHudLayout.position(40, 100, 80, 1400));
        assertEquals(0, FluxHudLayout.position(200, 100, 900, 80));
    }

    @Test
    void resolvingFullscreenAndWindowedPositionsDoesNotMutateSavedCoordinates() {
        FluxConfig config = new FluxConfig();
        config.hudLayoutWidth = 960;
        config.hudLayoutHeight = 540;
        config.fps.x = 420;
        config.fps.y = 240;

        int fullscreenX = FluxHudLayout.resolveX(config, config.fps.x, 130, 1920);
        int fullscreenY = FluxHudLayout.resolveY(config, config.fps.y, 22, 1080);
        assertEquals(config.fps.x, FluxHudLayout.resolveX(config, config.fps.x, 130, 960));
        assertEquals(config.fps.y, FluxHudLayout.resolveY(config, config.fps.y, 22, 540));
        assertEquals(420, config.fps.x);
        assertEquals(240, config.fps.y);
        assertEquals(420, FluxHudLayout.storeX(config, fullscreenX, 130, 1920));
        assertEquals(240, FluxHudLayout.storeY(config, fullscreenY, 22, 1080));
    }
}
