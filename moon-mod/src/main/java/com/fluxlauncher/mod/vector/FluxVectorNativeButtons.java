package com.fluxlauncher.mod.vector;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import com.fluxlauncher.mod.config.FluxConfigManager;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Draws native Select World, Multiplayer, and Keybinds buttons with the exact ImGui helper
 * used by the Flux title menu. The original widgets remain responsible for input.
 */
public final class FluxVectorNativeButtons {
    private static final Map<ClickableWidget, Float> HOVERS = new WeakHashMap<>();
    private static final Map<ClickableWidget, Float> PRESSES = new WeakHashMap<>();
    private static final Set<PressableWidget> RENDERED_THIS_FRAME =
            Collections.newSetFromMap(new IdentityHashMap<>());
    private static Screen lastScreen;

    private FluxVectorNativeButtons() {}

    public static void markRendered(PressableWidget button) {
        if (button != null) {
            RENDERED_THIS_FRAME.add(button);
        }
    }

    public static void endFrame() {
        RENDERED_THIS_FRAME.clear();
    }

    public static void render(Screen screen, int framebufferWidth, int framebufferHeight,
                              double mousePixelX, double mousePixelY, float delta) {
        if (screen == null || FluxVectorLib.dl == null || !FluxConfigManager.get().masterEnabled) return;
        if (lastScreen != screen) {
            HOVERS.clear();
            PRESSES.clear();
            lastScreen = screen;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        float guiScale = (float) client.getWindow().getScaleFactor();
        float animScale = FluxMenuMotion.getScreenScale(screen);
        float offsetYPx = FluxMenuMotion.getScreenOffsetY(screen) * guiScale;
        float alpha = FluxMenuMotion.getScreenAlpha(screen);
        float pcx = framebufferWidth * 0.5f;
        float pcy = framebufferHeight * 0.5f;

        FluxVectorLib.ox = 0f;
        FluxVectorLib.oy = 0f;
        FluxVectorLib.scale = 1f;
        FluxVectorLib.animScale = 1f;
        FluxVectorLib.animDY = 0f;
        FluxVectorLib.gAlpha = alpha;

        float savedFontScale = FluxVectorLib.hudFontScale;
        FluxVectorLib.hudFontScale = Math.max(0.85f, guiScale * 0.65f) * animScale;
        try {
            for (var child : screen.children()) {
                if (child instanceof PressableWidget button) {
                    renderButton(button, guiScale, animScale, pcx, pcy, offsetYPx, mousePixelX, mousePixelY, delta, false);
                } else if (child instanceof net.minecraft.client.gui.widget.EntryListWidget<?> list) {
                    float lx = pcx + (list.getX() * guiScale - pcx) * animScale;
                    float ly = pcy + (list.getY() * guiScale - pcy) * animScale + offsetYPx;
                    float lw = list.getWidth() * guiScale * animScale;
                    float lh = list.getHeight() * guiScale * animScale;
                    FluxVectorLib.pushClip(lx, ly, lw, lh);
                    try {
                        for (Object entry : list.children()) {
                            if (entry instanceof net.minecraft.client.gui.ParentElement pe) {
                                for (var entryChild : pe.children()) {
                                    if (entryChild instanceof PressableWidget button) {
                                        // EntryListWidget only updates Y & invokes renderWidget on currently visible rows;
                                        // scrolled-off entries retain stale Y coordinates inside the list bounds.
                                        if (!RENDERED_THIS_FRAME.contains(button)) {
                                            continue;
                                        }
                                        if (button.getY() + button.getHeight() < list.getY()
                                                || button.getY() > list.getBottom()) {
                                            continue;
                                        }
                                        renderButton(button, guiScale, animScale, pcx, pcy, offsetYPx, mousePixelX, mousePixelY, delta, true);
                                    }
                                }
                            }
                        }
                    } finally {
                        FluxVectorLib.popClip();
                    }
                }
            }
        } finally {
            FluxVectorLib.hudFontScale = savedFontScale;
            FluxVectorLib.gAlpha = 1f;
        }
    }

    private static void renderButton(PressableWidget button, float guiScale, float animScale,
                                     float pcx, float pcy, float offsetYPx,
                                     double mousePixelX, double mousePixelY, float delta, boolean isListEntry) {
        String className = button.getClass().getName();
        if (button instanceof net.minecraft.client.gui.widget.CheckboxWidget
                || button instanceof net.minecraft.client.gui.widget.TexturedButtonWidget
                || className.contains("recipebook")
                || className.contains("Recipe")
                || className.contains("Icon")
                || className.contains("Lock")
                || className.contains("PageTurn")
                || !button.visible
                || button.getWidth() < 32 || button.getHeight() < 18
                || button.getMessage() == null
                || button.getMessage().getString().isBlank()) {
            return;
        }

        if (lastScreen != null && "ConnectScreen".equals(lastScreen.getClass().getSimpleName())) {
            int minY = MinecraftClient.getInstance().getWindow().getScaledHeight() / 2 + 96;
            if (button.getY() < minY) button.setY(minY);
        }
        float padX = isListEntry ? 1.0f * guiScale : 0f;
        float padY = isListEntry ? 1.5f * guiScale : 0f;
        float rx = button.getX() * guiScale + padX;
        float ry = button.getY() * guiScale + padY;
        float rw = Math.max(8f, button.getWidth() * guiScale - padX * 2f);
        float rh = Math.max(8f, button.getHeight() * guiScale - padY * 2f);
        boolean hovered = button.active
                && mousePixelX >= rx && mousePixelX <= rx + rw
                && mousePixelY >= ry && mousePixelY <= ry + rh;
        float current = HOVERS.getOrDefault(button, 0f);
        float hover = FluxMenuMotion.stepValue(current, hovered ? 1f : 0f, delta, 18f);
        HOVERS.put(button, hover);
        float pressCurrent = PRESSES.getOrDefault(button, 0f);
        float pressed = FluxMenuMotion.stepValue(pressCurrent, (hovered && FluxVectorInput.down) ? 1f : 0f, delta, 26f);
        PRESSES.put(button, pressed);

        float dx = pcx + (rx - pcx) * animScale;
        float dy = pcy + (ry - pcy) * animScale + offsetYPx;
        float dw = rw * animScale;
        float dh = rh * animScale;

        String label = button.getMessage().getString();
        if (label.contains("[item/") || label.contains("[block/")
                || label.contains("@items") || label.contains("@blocks")) {
            return;
        }
        FluxVectorGlass.drawGlassButton(dx, dy, dw, dh, label, hover, pressed, button.active, guiScale * animScale);
    }
}
