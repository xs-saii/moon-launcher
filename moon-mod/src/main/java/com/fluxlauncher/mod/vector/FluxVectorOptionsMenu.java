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

    private static float animOpen = 0f;
    private static float time = 0f;
    private static Screen lastScreen = null;
    private static boolean justOpened = false;
    private static final Map<ClickableWidget, Float> hoverMap = new WeakHashMap<>();
    private static SliderWidget activeSlider = null;
    private static boolean draggingScrollbar = false;

    // Deferred screen transition or action
    public static Runnable pendingAction = null;

    public static void onOpen() {
        animOpen = 0f;
        justOpened = true;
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
            justOpened = true;
        }

        time += dt;
        if (justOpened) {
            justOpened = false;
        } else {
            animOpen = FluxMenuMotion.stepValue(animOpen, 1f, dt, 14f);
        }

        ox = 0;
        oy = 0;
        scale = 1f;
        animScale = 1f;
        animDY = 0f;
        animPivotX = -1f;
        animPivotY = -1f;
        gAlpha = 1f;

        float mx = (float) mouseX;
        float my = (float) mouseY;
        float guiScale = (float) mc.getWindow().getScaleFactor();
        float easedOpen = easeOutCubic(clamp01(animOpen));
        float savedFontScale = hudFontScale;
        hudFontScale = Math.max(0.85f, guiScale * 0.65f);
        try {

        // 1. Hardware Blurred In-Game World or Moon Night Landscape + Wind
        if (mc.world == null) {
            FluxVectorMainMenu.renderMenuBackdrop(fbW, fbH, blurTex, hudFontScale, dt);
        } else if (dl != null && blurTex != 0) {
            dl.addImage((long) blurTex, 0, 0, fbW, fbH, 0f, 1f, 1f, 0f, col(WHITE));
            fillRect(0, 0, fbW, fbH, 0f, new float[]{0.015f, 0.015f, 0.020f, 0.45f});
        } else {
            fillRect(0, 0, fbW, fbH, 0f, new float[]{0.015f, 0.015f, 0.020f, 0.65f});
        }

        animPivotX = fbW * 0.5f;
        animPivotY = fbH * 0.5f;
        animScale = 0.955f + 0.045f * easedOpen;
        animDY = (1f - easedOpen) * 14f * guiScale;
        gAlpha = clamp01(0.25f + 0.75f * easedOpen);

        // 2. Screen Title (Centered at top in bold Plus Jakarta Sans)
        String titleStr = screen.getTitle() != null ? screen.getTitle().getString() : "Options";
        float[] titleSz = textSize(titleStr, 8);
        float titleY = 10f * guiScale;
        text(titleStr, (fbW - titleSz[0]) / 2f, titleY, 8, WHITE);

        // 3. Collect and dynamically position all widgets
        if (!FluxVectorInput.down) {
            activeSlider = null;
            draggingScrollbar = false;
        }

        boolean isSubOptions = screen instanceof GameOptionsScreen;
        float clipTop = Math.max(34f * guiScale, titleY + titleSz[1] + 8f * guiScale);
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
            if (!draggingScrollbar && !((ScrollableWidgetAccessor) body).flux$isScrollbarDragged()) {
                FluxMenuMotion.ScrollState st = FluxMenuMotion.peekScrollState(body);
                if (st != null && st.initialized) {
                    final OptionListWidget smoothBody = body;
                    double nextScroll = FluxMenuMotion.stepScroll(smoothBody, smoothBody.getScrollY(), smoothBody.getMaxScrollY(), dt);
                    if (Math.abs(nextScroll - smoothBody.getScrollY()) > 0.001) {
                        FluxMenuMotion.runApplyingScroll(() -> smoothBody.setScrollY(nextScroll));
                    }
                }
            }
            int menuW = Math.min(310, Math.max(240, screen.width - 40));
            int startX = (screen.width - menuW) / 2;
            int curY = (int) Math.ceil(clipTop / Math.max(1f, guiScale)) + 2 - (int) body.getScrollY();

            List<?> rawEntries = body.children();
            for (Object obj : rawEntries) {
                if (obj == null) continue;
                List<ClickableWidget> rowWidgets = new ArrayList<>();
                if (obj instanceof net.minecraft.client.gui.ParentElement pe) {
                    for (var child : pe.children()) {
                        if (child instanceof ClickableWidget cw) {
                            rowWidgets.add(cw);
                        } else if (child != null) {
                            extractClickableWidgetsFromObject(child, rowWidgets);
                        }
                    }
                }
                if (rowWidgets.isEmpty()) {
                    extractClickableWidgetsFromObject(obj, rowWidgets);
                }

                int maxH = 20;
                for (ClickableWidget cw : rowWidgets) {
                    if (cw.getHeight() > maxH) maxH = cw.getHeight();
                }
                int entryH = maxH + 5;
                int ey = curY;
                curY += entryH;

                if (rowWidgets.isEmpty()) continue;

                int count = rowWidgets.size();
                int gap = count > 2 ? 6 : 10;
                int colW = count == 1 ? menuW : (menuW - (count - 1) * gap) / count;
                int deltaX = 0;
                for (ClickableWidget cw : rowWidgets) {
                    cw.setPosition(startX + deltaX, ey);
                    if (count == 1 && !(cw instanceof TextWidget)) {
                        cw.setWidth(menuW);
                    } else if (count >= 2) {
                        cw.setWidth(colW);
                    }
                    cw.visible = true;
                    bodyWidgets.add(cw);
                    deltaX += colW + gap;
                }
            }

            if (bodyWidgets.isEmpty()) {
                collectClickableWidgets(body, bodyWidgets);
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
                float px = w.getX() * guiScale;
                float py = w.getY() * guiScale;
                float pw = w.getWidth() * guiScale;
                float ph = w.getHeight() * guiScale;
                if (py + ph < clipTop || py > clipBottom) continue;
                renderSingleWidget(w, dt, guiScale, px, py, pw, ph, mx, my, mc, true, clipTop, clipBottom);
            }
            popClip();

            // Render modern sleek scrollbar if body overflows
            ScrollableWidgetAccessor swa = body instanceof ScrollableWidgetAccessor ? (ScrollableWidgetAccessor) body : null;
            if (body != null && swa != null && swa.flux$overflows()) {
                float maxRight = 0f;
                for (ClickableWidget bw : bodyWidgets) {
                    maxRight = Math.max(maxRight, (bw.getX() + bw.getWidth()) * guiScale);
                }
                float scrollBarX = Math.max(swa.flux$getScrollbarX() * guiScale, maxRight + 8f * guiScale);
                float maxScroll = Math.max(0f, body.getMaxScrollY() * guiScale);
                float thumbH = maxScroll <= 0f ? clipH
                        : Math.max(Math.min(20f * guiScale, clipH), Math.min(clipH, clipH * clipH / (clipH + maxScroll)));
                float scrollFraction = maxScroll <= 0f ? 0f
                        : clamp01((float) body.getScrollY() * guiScale / maxScroll);
                float thumbY = clipTop + (clipH - thumbH) * scrollFraction;
                float barW = 3f * guiScale;
                float barR = barW / 2f;

                // Scrollbar track
                fillRect(scrollBarX, clipTop, barW, clipH, barR, new float[]{0.05f, 0.05f, 0.07f, 0.35f});

                // Scrollbar thumb
                boolean thumbHov = mx >= scrollBarX - 4f && mx <= scrollBarX + barW + 4f && my >= thumbY && my <= thumbY + thumbH;
                float[] thumbCol = (thumbHov || draggingScrollbar) ? withAlpha(WHITE, 0.75f) : withAlpha(WHITE, 0.38f);
                fillRect(scrollBarX, thumbY, barW, thumbH, barR, thumbCol);

                // Drag scrollbar
                if (FluxVectorInput.down && (draggingScrollbar || (mx >= scrollBarX - 10f && mx <= scrollBarX + barW + 10f && my >= clipTop && my <= clipBottom))) {
                    draggingScrollbar = true;
                    float frac = clamp01((my - clipTop - thumbH / 2f) / Math.max(1f, clipH - thumbH));
                    body.setScrollY(frac * body.getMaxScrollY());
                }
            }
        }

        // Render fixed footer/main widgets ("Done", OptionsScreen grid, etc.)
        for (ClickableWidget w : fixedWidgets) {
            float px = w.getX() * guiScale;
            float py = w.getY() * guiScale;
            float pw = w.getWidth() * guiScale;
            float ph = w.getHeight() * guiScale;
            renderSingleWidget(w, dt, guiScale, px, py, pw, ph, mx, my, mc, false, 0, fbH);
        }
        } finally {
            hudFontScale = savedFontScale;
            animPivotX = -1f;
            animPivotY = -1f;
            animScale = 1f;
            animDY = 0f;
            gAlpha = 1f;
        }
    }

    private static void renderSingleWidget(ClickableWidget w, float dt, float guiScale,
                                           float px, float py, float pw, float ph,
                                           float mx, float my, MinecraftClient mc,
                                           boolean isClipped, float clipTop, float clipBottom) {
        float r = Math.min(6f * guiScale, ph / 2f);

        boolean insideClip = !isClipped || (my >= clipTop && my <= clipBottom);
        boolean hov = insideClip && mx >= px && mx <= px + pw && my >= py && my <= py + ph;
        float curHov = hoverMap.getOrDefault(w, 0f);
        float targetHov = (hov && w.active) ? 1f : 0f;
        float nextHov = smooth(curHov, targetHov, dt, 18f);
        hoverMap.put(w, nextHov);

        // A. Slider Widget (FOV, Audio Volumes, Sensitivity, Render Distance, Framerate, etc.)
        if (w instanceof SliderWidget sw) {
            // 1. Draw Smoked Obsidian Glass Background Surface
            drawGlassSurface(px, py, pw, ph, RADIUS_BUTTON, nextHov, activeSlider == sw ? 1f : 0f);

            double val = 0.5;
            try {
                val = ((SliderWidgetAccessor) sw).flux$getValue();
            } catch (Throwable ignored) {}
            float frac = (float) Math.clamp(val, 0.0, 1.0);

            if (FluxVectorInput.clicked && hov && sw.active) {
                activeSlider = sw;
            }
            if (activeSlider == sw) {
                float pad = 6f * guiScale;
                float newFrac = clamp01((mx - (px + pad)) / Math.max(1f, pw - pad * 2f));
                try {
                    SliderWidgetAccessor swa = (SliderWidgetAccessor) sw;
                    swa.flux$setValue(newFrac);
                    swa.flux$applyValue();
                    swa.flux$updateMessage();
                } catch (Throwable ignored) {}
                frac = newFrac;
            }

            // 2. Clean Frosted Fill + Sleek Bottom Accent Bar (zero overlap with centered label)
            if (sw.active && frac > 0.005f) {
                float fillW = Math.max(RADIUS_BUTTON * 2f, (pw - 2f) * frac);
                fillRect(px + 1f, py + 1f, Math.min(pw - 2f, fillW), ph - 2f, Math.max(0f, RADIUS_BUTTON - 1f),
                        withAlpha(WHITE, (hov || activeSlider == sw) ? 0.12f : 0.07f));
            }
            float railH = Math.max(2f, 2f * guiScale);
            float railPad = 6f * guiScale;
            float railW = Math.max(1f, pw - railPad * 2f);
            float railY = py + ph - railH - 2.5f * guiScale;
            fillRect(px + railPad, railY, railW, railH, railH / 2f, new float[]{0.04f, 0.04f, 0.05f, 0.70f});
            if (sw.active && frac > 0.005f) {
                fillRect(px + railPad, railY, Math.max(railH, railW * frac), railH, railH / 2f,
                        withAlpha(WHITE, (hov || activeSlider == sw) ? 0.90f : 0.65f));
            }

            // 3. Centered Option Label in crisp typography (never collides with slider)
            float[] textCol = sw.active ? lerp(COLOR_TEXT_SECONDARY, COLOR_TEXT_PRIMARY, nextHov) : COLOR_TEXT_MUTED;
            textBoxFit(sw.getMessage().getString(), px + 10f * guiScale, py,
                    Math.max(1f, pw - 20f * guiScale), ph - 3f * guiScale, 5, textCol);
        }
        // B. Text Header Widget
        else if (w instanceof TextWidget tw) {
            String txt = tw.getMessage().getString();
            if (mc.currentScreen != null && txt.equals(mc.currentScreen.getTitle().getString())
                    && w.getY() < 32) return;
            if (!txt.isEmpty()) {
                textBoxFit(txt, px, py, pw, ph, 7, withAlpha(WHITE, 0.85f));
            }
        }
        // C. Pressable Button Widget (Cycling Buttons, Toggles, Done, Submenus, etc.)
        else if (w instanceof PressableWidget btnWidget) {
            boolean isLockBtn = w instanceof net.minecraft.client.gui.widget.LockButtonWidget;
            String msg = w.getMessage() != null ? w.getMessage().getString() : "";
            boolean iconOnly = isLockBtn || msg.isBlank() || w.getWidth() <= 26;
            FluxVectorMainMenu.drawMenuButton(px, py, pw, ph,
                    iconOnly ? "" : msg.toUpperCase(java.util.Locale.ROOT), nextHov, w.active);
            if (iconOnly) {
                if (isLockBtn) {
                    boolean locked = ((net.minecraft.client.gui.widget.LockButtonWidget) w).isLocked();
                    drawLockIcon(px + pw * 0.5f, py + ph * 0.5f, Math.min(pw, ph) * 0.32f, guiScale,
                            w.active ? lerp(COLOR_TEXT_SECONDARY, WHITE, nextHov) : COLOR_TEXT_MUTED, locked);
                } else {
                    int iconTex = resolveModButtonTexture(btnWidget, hov);
                    if (iconTex != 0 && dl != null) {
                        float pad = Math.max(3f, Math.min(pw, ph) * 0.16f);
                        float iw = pw - pad * 2f;
                        float ih = ph - pad * 2f;
                        dl.addImage((long) iconTex, px + pad, py + pad, px + pad + iw, py + pad + ih, 0f, 0f, 1f, 1f, col(WHITE));
                    } else {
                        float cx = px + pw * 0.5f;
                        float cy = py + ph * 0.5f;
                        float s = Math.min(pw, ph) * 0.26f;
                        float[] ic = w.active ? lerp(COLOR_TEXT_SECONDARY, WHITE, nextHov) : COLOR_TEXT_MUTED;
                        line(cx - s, cy - s * 0.45f, cx + s, cy - s * 0.45f, Math.max(1.2f, 1.4f * guiScale), ic);
                        line(cx - s, cy + s * 0.45f, cx + s, cy + s * 0.45f, Math.max(1.2f, 1.4f * guiScale), ic);
                        circleFilled(cx - s * 0.35f, cy - s * 0.45f, Math.max(1.8f, 2.0f * guiScale), ic);
                        circleFilled(cx + s * 0.35f, cy + s * 0.45f, Math.max(1.8f, 2.0f * guiScale), ic);
                    }
                }
            }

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

    private static void drawLockIcon(float cx, float cy, float s, float guiScale, float[] col, boolean locked) {
        float bw = s * 1.45f;
        float bh = s * 1.05f;
        float bx = cx - bw * 0.5f;
        float by = cy - bh * 0.10f;
        fillRect(bx, by, bw, bh, Math.max(1.5f, 1.6f * guiScale), col);
        float shackleW = bw * 0.58f;
        float sx0 = cx - shackleW * 0.5f;
        float sx1 = cx + shackleW * 0.5f;
        float syTop = by - s * 0.72f;
        float stroke = Math.max(1.3f, 1.35f * guiScale);
        line(sx0, by, sx0, syTop, stroke, col);
        line(sx0, syTop, sx1, syTop, stroke, col);
        if (locked) {
            line(sx1, syTop, sx1, by, stroke, col);
        } else {
            line(sx1, syTop, sx1, by - s * 0.28f, stroke, col);
        }
    }

    private static int resolveModButtonTexture(PressableWidget btn, boolean hovered) {
        Class<?> cls = btn.getClass();
        while (cls != null && cls != Object.class) {
            for (java.lang.reflect.Field f : cls.getDeclaredFields()) {
                try {
                    f.setAccessible(true);
                    Object val = f.get(btn);
                    if (val instanceof net.minecraft.client.gui.screen.ButtonTextures bt) {
                        net.minecraft.util.Identifier sprite = bt.get(btn.active, hovered);
                        if (sprite != null) {
                            net.minecraft.util.Identifier png = net.minecraft.util.Identifier.of(
                                    sprite.getNamespace(), "textures/gui/sprites/" + sprite.getPath() + ".png");
                            int glId = FluxTextureHelper.getSmoothTextureId(png);
                            if (glId != 0) return glId;
                        }
                    } else if (val instanceof net.minecraft.util.Identifier id) {
                        int glId = FluxTextureHelper.getSmoothTextureId(id);
                        if (glId != 0) return glId;
                        if (!id.getPath().endsWith(".png")) {
                            net.minecraft.util.Identifier png = net.minecraft.util.Identifier.of(
                                    id.getNamespace(), "textures/gui/sprites/" + id.getPath() + ".png");
                            glId = FluxTextureHelper.getSmoothTextureId(png);
                            if (glId != 0) return glId;
                        }
                    }
                } catch (Throwable ignored) {}
            }
            cls = cls.getSuperclass();
        }
        return 0;
    }

    private static void extractClickableWidgetsFromObject(Object obj, List<ClickableWidget> out) {
        if (obj == null) return;
        if (obj instanceof ClickableWidget cw) {
            if (!out.contains(cw)) out.add(cw);
            return;
        }
        Class<?> cls = obj.getClass();
        while (cls != null && cls != Object.class) {
            for (java.lang.reflect.Field f : cls.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                try {
                    f.setAccessible(true);
                    Object val = f.get(obj);
                    if (val instanceof ClickableWidget cw) {
                        if (!out.contains(cw)) out.add(cw);
                    } else if (val instanceof List<?> list) {
                        for (Object item : list) {
                            if (item instanceof ClickableWidget cw2) {
                                if (!out.contains(cw2)) out.add(cw2);
                            } else if (item != null) {
                                Class<?> itemCls = item.getClass();
                                while (itemCls != null && itemCls != Object.class) {
                                    for (java.lang.reflect.Field itemF : itemCls.getDeclaredFields()) {
                                        if (java.lang.reflect.Modifier.isStatic(itemF.getModifiers())) continue;
                                        if (ClickableWidget.class.isAssignableFrom(itemF.getType())) {
                                            itemF.setAccessible(true);
                                            Object inner = itemF.get(item);
                                            if (inner instanceof ClickableWidget cw3 && !out.contains(cw3)) {
                                                out.add(cw3);
                                            }
                                        }
                                    }
                                    itemCls = itemCls.getSuperclass();
                                }
                            }
                        }
                    }
                } catch (Throwable ignored) {}
            }
            cls = cls.getSuperclass();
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
