package com.fluxlauncher.mod.vector;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FluxMenuLayoutTest {
    @Test
    void canvasFitsWindowAndHitboxesRoundTripDuringAnimation() {
        int[][] windows = {{320, 240}, {854, 480}, {1280, 720}, {1920, 1080}, {3840, 2160}};
        // GUI scale changes logical dimensions; framebuffer-space menu math stays identical.
        for (int[] window : windows) {
            for (int guiScale : new int[]{1, 2, 3, 4}) {
                float scale = FluxMenuLayout.fitScale(window[0], window[1]);
                assertTrue(FluxMenuLayout.WIDTH * scale <= window[0]);
                assertTrue(FluxMenuLayout.HEIGHT * scale <= window[1]);
                for (float animation : new float[]{0.96f, 0.98f, 1f}) {
                    for (float value : new float[]{0f, 28f, 300f, 480f}) {
                        float origin = (window[1] - FluxMenuLayout.HEIGHT * scale) / 2f;
                        float center = FluxMenuLayout.HEIGHT / 2f;
                        float offset = animation == 1f ? 0f : 14f;
                        float pixel = origin + (center + (value - center) * animation + offset) * scale;
                        float logicalMouse = pixel / guiScale;
                        float restored = FluxMenuLayout.inverse(logicalMouse * guiScale,
                                origin, scale, animation, offset, FluxMenuLayout.HEIGHT);
                        assertEquals(value, restored, 0.001f);
                    }
                }
            }
        }
    }

    @Test
    void scrollEndIncludesBottomPaddingAndEmptyListsCannotScroll() {
        assertEquals(0f, FluxMenuLayout.scrollLimit(0, 80f, 12f, 6f, 300f));
        assertEquals(0f, FluxMenuLayout.scrollLimit(3, 80f, 12f, 6f, 300f));
        assertEquals(160f, FluxMenuLayout.scrollLimit(5, 80f, 12f, 6f, 300f));
        assertTrue(FluxMenuLayout.GRID_TOP > FluxMenuLayout.NAV_TOP + FluxMenuLayout.NAV_HEIGHT);
    }
}
