package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.mixin.EntryListWidgetAccessor;
import com.fluxlauncher.mod.mixin.GameOptionsScreenAccessor;
import com.fluxlauncher.mod.mixin.ScrollableWidgetAccessor;
import com.fluxlauncher.mod.mixin.SliderWidgetAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.GameOptionsScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.OptionListWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextWidget;
import net.minecraft.client.input.MouseInput;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Modern High-DPI Vector Options Screen for Flux Client.
 * Renders all Minecraft OptionsScreen and GameOptionsScreen (Video, Sound, Controls, Skin, etc.)
 * widgets at their EXACT native layout positions, styled with the crisp TrueType vector
 * typography (Plus Jakarta Sans), tactile porcelain sliders, and obsidian cyber-glass from the Main Menu.
 */
public final class FluxVectorOptionsMenu {
    private FluxVectorOptionsMenu() {}

    private static float animOpen = 1f;
    private static float time = 0f;
    private static Screen lastScreen = null;
    private static final Map<ClickableWidget, Float> hoverMap = new WeakHashMap<>();
    private static SliderWidget activeSlider = null;
    private static boolean draggingScrollbar = false;

    // Deferred screen transition or action
    public static Runnable pendingAction = null;

    public static void onOpen() {
        animOpen = 1f;
        hoverMap.clear();
        activeSlider = null;
        draggingScrollbar = false;
        pendingAction = null;
        lastScreen = null;
    }

    public static void render(Screen screen, float dt, int fbW, int fbH, double mouseX, double mouseY, int blurTex) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || screen == null) return;
        if (!FluxConfigManager.get().masterEnabled) return;

        if (lastScreen != screen) {
            lastScreen = screen;
            hoverMap.clear();
            activeSlider = null;
            draggingScrollbar = false;
            pendingAction = null;
            animOpen = 0f;
        }

        time += dt;
        animOpen = smooth(animOpen, 1f, dt, 14f);

        ox = 0;
        oy = 0;
        scale = 1f;
        animScale = 1f;
        animDY = 0f;
        gAlpha = clamp01(animOpen);

        float mx = (float) mouseX;
        float my = (float) mouseY;
        float guiScale = (float) mc.getWindow().getScaleFactor();

        // Keep Flux settings visually consistent with every other Flux surface.
        FluxVectorBackdrop.draw(blurTex, fbW, fbH, gAlpha);

        // 2. Screen Title (Centered at top in bold Plus Jakarta Sans)
        String titleStr = screen.getTitle() != null ? screen.getTitle().getString() : "Options";
        float[] titleSz = textSize(titleStr, 8);
        float titleY = Math.max(12f * guiScale, (screen.height / 6f - 24f) * guiScale);
        if (screen instanceof GameOptionsScreen) {
            titleY = 12f * guiScale;
        }
        text(titleStr, (fbW - titleSz[0]) / 2f, titleY, 8, WHITE);

        // 3. Collect and dynamically position all widgets
        if (!FluxVectorInput.down) {
            activeSlider = null;
            draggingScrollbar = false;
        }

        boolean isSubOptions = screen instanceof GameOptionsScreen;
        // Reserve a real title/header lane before the first controls row. The
        // vanilla list begins close enough to the title to collide at large GUI scales.
        float clipTop = 48f * guiScale;
        float clipBottom = (screen.height - 34f) * guiScale;
        float clipH = Math.max(1f, clipBottom - clipTop);

        OptionListWidget body = null;
        if (isSubOptions) {
            try {
                if (screen instanceof GameOptionsScreenAccessor acc) {
                    body = acc.flux$getBody();
                }
            } catch (Throwable ignored) {}
            if (body == null) {
                for (var child : screen.children()) {
                    if (child instanceof OptionListWidget olw) {
                        body = olw;
                        break;
                    }
                }
            }
            if (body == null) {
                for (java.lang.reflect.Field f : screen.getClass().getDeclaredFields()) {
                    try {
                        f.setAccessible(true);
                        Object val = f.get(screen);
                        if (val instanceof OptionListWidget olw) {
                            body = olw;
                            break;
                        }
                    } catch (Throwable ignored) {}
                }
            }
            if (body == null && screen.getClass().getSuperclass() != null) {
                for (java.lang.reflect.Field f : screen.getClass().getSuperclass().getDeclaredFields()) {
                    try {
                        f.setAccessible(true);
                        Object val = f.get(screen);
                        if (val instanceof OptionListWidget olw) {
                            body = olw;
                            break;
                        }
                    } catch (Throwable ignored) {}
                }
            }
        }

        List<ClickableWidget> bodyWidgets = new ArrayList<>();
        List<ClickableWidget> fixedWidgets = new ArrayList<>();

        // Dynamically compute, position, and collect all OptionListWidget entries
        if (isSubOptions && body != null) {
            int menuW = Math.min((int) (screen.width * 0.72f), Math.max(380, screen.width - 40));
            int startX = (screen.width - menuW) / 2;
            int singleW = (menuW - 12) / 2;
            int curY = 52 - (int) body.getScrollY();

            List<?> rawEntries = body.children();
            for (Object obj : rawEntries) {
                if (obj == null) continue;
                List<ClickableWidget> rowWidgets = new ArrayList<>();
                if (obj instanceof net.minecraft.client.gui.ParentElement pe) {
                    for (var child : pe.children()) {
                        if (child instanceof ClickableWidget cw) {
                            rowWidgets.add(cw);
                        }
                    }
                }
                if (rowWidgets.isEmpty()) {
                    try {
                        java.lang.reflect.Method m = obj.getClass().getMethod("children");
                        List<?> ch = (List<?>) m.invoke(obj);
                        if (ch != null) {
                            for (Object c : ch) {
                                if (c instanceof ClickableWidget cw) rowWidgets.add(cw);
                            }
                        }
                    } catch (Throwable ignored) {}
                }
                if (rowWidgets.isEmpty()) {
                    try {
                        for (java.lang.reflect.Field f : obj.getClass().getDeclaredFields()) {
                            f.setAccessible(true);
                            Object val = f.get(obj);
                            if (val instanceof List<?> l) {
                                for (Object item : l) {
                                    if (item instanceof ClickableWidget cw) {
                                        rowWidgets.add(cw);
                                    } else if (item != null) {
                                        try {
                                            java.lang.reflect.Method wm = item.getClass().getMethod("widget");
                                            Object res = wm.invoke(item);
                                            if (res instanceof ClickableWidget cw2) {
                                                rowWidgets.add(cw2);
                                            }
                                        } catch (Throwable ignored) {}
                                    }
                                }
                            } else if (val instanceof ClickableWidget cw) {
                                rowWidgets.add(cw);
                            }
                        }
                    } catch (Throwable ignored) {}
                }

                int entryH = 25;
                try {
                    java.lang.reflect.Method m = obj.getClass().getMethod("getHeight");
                    entryH = (int) m.invoke(obj);
                } catch (Throwable ignored) {}
                int ey = curY;
                curY += entryH;

                if (rowWidgets.isEmpty()) continue;

                int count = rowWidgets.size();
                int deltaX = 0;
                for (ClickableWidget cw : rowWidgets) {
                    cw.setPosition(startX + deltaX, ey);
                    if (count == 1 && !(cw instanceof TextWidget)) {
                        cw.setWidth(menuW);
                    } else if (count >= 2) {
                        cw.setWidth(singleW);
                    }
                    cw.visible = true;
                    bodyWidgets.add(cw);
                    deltaX += singleW + 12;
                }
            }

            // Collect fixed footer/header widgets outside body (e.g. "Done", "Accessibility Guide")
            for (var child : screen.children()) {
                if (child == body) continue;
                collectClickableWidgets(child, fixedWidgets);
            }
        } else {
            // OptionsScreen: collect all widgets directly
            List<ClickableWidget> allWidgets = new ArrayList<>();
            collectClickableWidgets(screen, allWidgets);
            for (ClickableWidget w : allWidgets) {
                if (w.visible) {
                    fixedWidgets.add(w);
                }
            }
        }

        // Render scrollable body widgets with scissor clip
        if (isSubOptions) {
            pushClip(0, clipTop, fbW, clipH);
            for (ClickableWidget w : bodyWidgets) {
                float wy = w.getY() * guiScale;
                float wh = w.getHeight() * guiScale;
                // Only render if within the clip viewport
                if (wy + wh < clipTop || wy > clipBottom) continue;
                renderSingleWidget(w, dt, guiScale, mx, my, mc, true, clipTop, clipBottom);
            }
            popClip();

            // Render modern sleek scrollbar if body overflows
            ScrollableWidgetAccessor swa = body instanceof ScrollableWidgetAccessor ? (ScrollableWidgetAccessor) body : null;
            if (body != null && swa != null && swa.flux$overflows()) {
                float scrollBarX = swa.flux$getScrollbarX() * guiScale;
                float maxScroll = Math.max(0f, body.getMaxScrollY() * guiScale);
                float thumbH = maxScroll <= 0f ? clipH
                        : Math.max(Math.min(20f * guiScale, clipH), Math.min(clipH, clipH * clipH / (clipH + maxScroll)));
                float scrollFraction = maxScroll <= 0f ? 0f
                        : clamp01((float) body.getScrollY() * guiScale / maxScroll);
                float thumbY = clipTop + (clipH - thumbH) * scrollFraction;
                float barW = 4f * guiScale;
                float barR = barW / 2f;

                // Scrollbar track
                fillRect(scrollBarX, clipTop, barW, clipH, barR, new float[]{0.05f, 0.08f, 0.12f, 0.40f});

                // Scrollbar thumb
                boolean thumbHov = mx >= scrollBarX - 4f && mx <= scrollBarX + barW + 4f && my >= thumbY && my <= thumbY + thumbH;
                float[] thumbCol = (thumbHov || draggingScrollbar) ? WHITE : withAlpha(WHITE, 0.60f);
                fillRect(scrollBarX, thumbY, barW, thumbH, barR, thumbCol);

                // Drag scrollbar
                if (FluxVectorInput.down && (draggingScrollbar || (mx >= scrollBarX - 10f && mx <= scrollBarX + barW + 10f && my >= clipTop && my <= clipBottom))) {
                    draggingScrollbar = true;
                    float frac = clamp01((my - clipTop - thumbH / 2f) / Math.max(1f, clipH - thumbH));
                    body.setScrollY(frac * body.getMaxScrollY());
                }
            }
        }

        // Render fixed footer widgets ("Done", etc.)
        for (ClickableWidget w : fixedWidgets) {
            renderSingleWidget(w, dt, guiScale, mx, my, mc, false, 0, fbH);
        }
    }

    private static void renderSingleWidget(ClickableWidget w, float dt, float guiScale, float mx, float my,
                                           MinecraftClient mc, boolean isClipped, float clipTop, float clipBottom) {
        float px = w.getX() * guiScale;
        float py = w.getY() * guiScale;
        float pw = w.getWidth() * guiScale;
        float ph = w.getHeight() * guiScale;
        float r = Math.min(6f * guiScale, ph / 2f);

        boolean insideClip = !isClipped || (my >= clipTop && my <= clipBottom);
        boolean hov = insideClip && mx >= px && mx <= px + pw && my >= py && my <= py + ph;
        float curHov = hoverMap.getOrDefault(w, 0f);
        float targetHov = (hov && w.active) ? 1f : 0f;
        float nextHov = smooth(curHov, targetHov, dt, 18f);
        hoverMap.put(w, nextHov);

        // A. Slider Widget (FOV, Audio Volumes, Sensitivity, Render Distance, Framerate, etc.)
        if (w instanceof SliderWidget sw) {
            // Keep the option label in a separate upper lane so the thumb can
            // never draw over the text, even at the smallest GUI scale.
            fillRect(px, py, pw, ph, r, new float[]{0.045f, 0.065f, 0.10f, 0.82f});
            strokeRect(px, py, pw, ph, r, 1.0f, lerp(withAlpha(WHITE, 0.22f), withAlpha(WHITE, 0.70f), nextHov));
            textBoxFit(sw.getMessage().getString(), px + 4f * guiScale, py + 1f * guiScale,
                    Math.max(1f, pw - 8f * guiScale), Math.max(1f, ph * 0.52f), 6, WHITE);

            double val = 0.5;
            try {
                val = ((SliderWidgetAccessor) sw).flux$getValue();
            } catch (Throwable ignored) {}
            float frac = (float) Math.clamp(val, 0.0, 1.0);

            if (FluxVectorInput.clicked && hov && sw.active) {
                activeSlider = sw;
            }
            if (activeSlider == sw) {
                float pad = 3f * guiScale;
                float newFrac = clamp01((mx - (px + pad)) / Math.max(1f, pw - pad * 2f));
                try {
                    SliderWidgetAccessor swa = (SliderWidgetAccessor) sw;
                    swa.flux$setValue(newFrac);
                    swa.flux$applyValue();
                    swa.flux$updateMessage();
                } catch (Throwable ignored) {}
                frac = newFrac;
            }

            // Compact lower rail and thumb, visually separated from the label.
            float pad = 2f * guiScale;
            float railH = Math.max(2f, 2f * guiScale);
            float railY = py + ph * 0.76f;
            float railW = Math.max(1f, pw - pad * 2f);
            fillRect(px + pad, railY - railH / 2f, railW, railH, railH / 2f,
                    new float[]{1f, 1f, 1f, 0.16f});
            float fillW = railW * frac;
            if (fillW > 1f && sw.active) {
                fillRect(px + pad, railY - railH / 2f, fillW, railH, railH / 2f,
                        new float[]{1f, 1f, 1f, lerp(0.48f, 0.78f, nextHov)});
            }

            if (sw.active) {
                float handleW = Math.max(8f * guiScale, 10f);
                float handleH = Math.max(7f * guiScale, ph * 0.28f);
                float handleCorner = Math.min(handleW / 2f, handleH / 2f);
                float handleTravel = Math.max(1f, railW - handleW);
                float handleX = px + pad + handleTravel * frac;
                float handleY = railY - handleH / 2f;

                fillRect(handleX - 1f, handleY + 1f, handleW + 2f, handleH + 2f,
                        handleCorner + 1f, new float[]{0f, 0f, 0f, 0.22f});

                if (hov || activeSlider == sw) {
                    fillRect(handleX - 1f, handleY - 1f, handleW + 2f, handleH + 2f,
                            handleCorner + 1f, withAlpha(WHITE, 0.18f));
                }

                fillRect(handleX, handleY, handleW, handleH, handleCorner, WHITE);
            }
        }
        // B. Text Header Widget
        else if (w instanceof TextWidget tw) {
            String txt = tw.getMessage().getString().trim();
            String currentTitle = (mc.currentScreen != null && mc.currentScreen.getTitle() != null)
                    ? mc.currentScreen.getTitle().getString().trim() : "";
            // Screen title is already rendered once at the top in Plus Jakarta Sans.
            // Suppress header widgets and duplicate title text overlays.
            if (w.getY() < 36 || txt.equalsIgnoreCase(currentTitle) || txt.equalsIgnoreCase("options")
                    || txt.equalsIgnoreCase("video settings")
                    || (!currentTitle.isEmpty() && txt.toLowerCase(java.util.Locale.ROOT).contains(currentTitle.toLowerCase(java.util.Locale.ROOT)))) {
                return;
            }
            if (!txt.isEmpty()) {
                float[] sz = textSize(txt, 7);
                text(txt, px + (pw - sz[0]) / 2f, py + (ph - sz[1]) / 2f, 7, withAlpha(WHITE, 0.85f));
            }
        }
        // C. Pressable Button Widget (Cycling Buttons, Toggles, Done, Submenus, etc.)
        else if (w instanceof PressableWidget btnWidget) {
            FluxVectorMainMenu.drawMenuButton(px, py, pw, ph,
                    w.getMessage().getString().toUpperCase(java.util.Locale.ROOT), nextHov, w.active);

            // Click action
            if (FluxVectorInput.clicked && hov && w.active) {
                FluxVectorInput.playClick();
                pendingAction = () -> {
                    try {
                        long window = mc.getWindow().getHandle();
                        int modifiers = (GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS)
                                ? GLFW.GLFW_MOD_SHIFT : 0;
                        btnWidget.onPress(new MouseInput(GLFW.GLFW_MOUSE_BUTTON_LEFT, modifiers));
                    } catch (Throwable t) {
                        System.err.println("[FluxVectorOptionsMenu] Error invoking widget onPress: " + t);
                    }
                };
            }
        }
    }

    private static void collectClickableWidgets(Object obj, List<ClickableWidget> out) {
        if (obj == null) return;
        if (obj instanceof ClickableWidget cw) {
            if (!out.contains(cw)) out.add(cw);
        } else if (obj instanceof net.minecraft.client.gui.widget.LayoutWidget lw) {
            lw.forEachElement(w -> collectClickableWidgets(w, out));
        } else if (obj instanceof net.minecraft.client.gui.ParentElement pe) {
            for (var child : pe.children()) {
                collectClickableWidgets(child, out);
            }
        }
    }
}
