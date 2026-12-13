package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.CheckboxWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.gui.widget.TexturedButtonWidget;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws native menu buttons with the same ImGui helper used by the Flux title
 * menu. Keybind rows remain native; only the Keybinds footer uses Flux buttons.
 */
public final class FluxVectorNativeButtons {
    private static final Map<ClickableWidget, Float> HOVERS = new WeakHashMap<>();
    private static Screen lastScreen;

    private FluxVectorNativeButtons() {}

    public static boolean shouldRenderFor(Screen screen) {
        if (screen == null || !FluxConfigManager.get().masterEnabled) return false;
        if (screen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>) return false;
        if (screen instanceof net.minecraft.client.gui.screen.TitleScreen) return false;
        if (screen instanceof net.minecraft.client.gui.screen.GameMenuScreen) return false;
        if (screen instanceof net.minecraft.client.gui.screen.option.OptionsScreen) return false;
        if (screen instanceof net.minecraft.client.gui.screen.option.GameOptionsScreen
                && !(screen instanceof net.minecraft.client.gui.screen.option.KeybindsScreen)
                && !(screen instanceof net.minecraft.client.gui.screen.option.LanguageOptionsScreen)) return false;
        if (screen instanceof com.fluxlauncher.mod.gui.FluxHudEditorScreen) return false;
        if (screen instanceof net.minecraft.client.gui.screen.world.LevelLoadingScreen) return false;
        return true;
    }

    public static void render(Screen screen, int framebufferWidth, int framebufferHeight,
                              double mousePixelX, double mousePixelY, float delta) {
        if (screen == null
                || FluxVectorLib.dl == null
                || !FluxConfigManager.get().masterEnabled) {
            return;
        }
        if (lastScreen != screen) {
            HOVERS.clear();
            lastScreen = screen;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        float guiScale = (float) client.getWindow().getScaleFactor();
        FluxVectorLib.ox = 0f;
        FluxVectorLib.oy = 0f;
        FluxVectorLib.scale = 1f;
        FluxVectorLib.animScale = 1f;
        FluxVectorLib.animDY = 0f;
        FluxVectorLib.gAlpha = 1f;

        for (var child : screen.children()) {
            if (!(child instanceof PressableWidget button)) continue;

            String className = button.getClass().getName();
            if (button instanceof CheckboxWidget
                    || button instanceof TexturedButtonWidget
                    || className.contains("recipebook")
                    || className.contains("Recipe")
                    || className.contains("Icon")
                    || className.contains("Lock")
                    || className.contains("PageTurn")
                    || !button.visible
                    || button.getWidth() < 32 || button.getHeight() < 18
                    || button.getMessage() == null
                    || button.getMessage().getString().isBlank()) {
                continue;
            }

            float x = button.getX() * guiScale;
            float y = button.getY() * guiScale;
            float w = button.getWidth() * guiScale;
            float h = button.getHeight() * guiScale;
            boolean hovered = button.active
                    && mousePixelX >= x && mousePixelX <= x + w
                    && mousePixelY >= y && mousePixelY <= y + h;
            float current = HOVERS.getOrDefault(button, 0f);
            float hover = FluxVectorLib.smooth(current, hovered ? 1f : 0f, delta, 18f);
            HOVERS.put(button, hover);

            FluxVectorMainMenu.drawMenuButton(
                    x, y, w, h, button.getMessage().getString().toUpperCase(java.util.Locale.ROOT),
                    hover, button.active, guiScale);
        }
    }
}
