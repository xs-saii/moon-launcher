package com.fluxlauncher.mod;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class FluxModTest {

    @Test
    @DisplayName("Verify mod ID and metadata constants")
    void testModConstants() {
        assertEquals("fluxmod", FluxModClient.MOD_ID);
        assertEquals("Flux Mod", FluxModClient.MOD_NAME);
        assertEquals("2.0.0", FluxModClient.MOD_VERSION);
        assertNotNull(FluxModClient.LOGGER);
    }
}
