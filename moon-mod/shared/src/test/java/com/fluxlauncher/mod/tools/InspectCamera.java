package com.fluxlauncher.mod.tools;

import net.minecraft.client.render.Camera;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

public class InspectCamera {
    @Test
    void inspect() {
        for (Method m : Camera.class.getDeclaredMethods()) {
            if (m.getName().toLowerCase().contains("rot") || m.getName().toLowerCase().contains("yaw") || m.getName().toLowerCase().contains("pitch") || m.getName().equals("update")) {
                System.out.println(m.getName() + " -> " + m.getReturnType().getSimpleName() + " " + java.util.Arrays.toString(m.getParameterTypes()));
            }
        }
    }
}
