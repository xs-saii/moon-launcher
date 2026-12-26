package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.music.FluxLyricsService;
import com.fluxlauncher.mod.music.FluxMusicManager;
import com.fluxlauncher.mod.music.FluxMusicThumbnailCache;
import com.fluxlauncher.mod.music.FluxMusicTrack;
import com.fluxlauncher.mod.music.FluxUrduText;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFW;

import java.util.Collections;
import java.util.List;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Compact Dynamic-Island Music & Spoken-Word Synced Lyrics Notch.
 * Shows live inline spoken-word highlighting when vocals are active and cleanly reverts
 * to Track Title & Artist whenever the singer pauses or no synced lyrics exist.
 */
public final class FluxVectorMusicNotch {
    private FluxVectorMusicNotch() {}

    private static final float[] WARM_SPOKEN = new float[]{1.0f, 0.80f, 0.72f, 1.0f};
    private static final float[] MUTED_UPCOMING = new float[]{0.56f, 0.58f, 0.64f, 0.78f};

    private static float animShow = 0f;
    private static float animHover = 0f;
    private static float animPrevBtn = 0f;
    private static float animPlayBtn = 0f;
    private static float animNextBtn = 0f;
    private static float animLyricShow = 0f;
    private static float smoothBaseW = 264f;
    private static final float[] smoothBands = new float[5];
    private static boolean dragging = false;
    private static float dragOffsetX = 0f;
    private static float dragOffsetY = 0f;
    private static boolean prevMouseDown = false;

    public static float getNotchScale(FluxConfig cfg) {
        if (cfg == null || cfg.music == null || Float.isNaN(cfg.music.notchScale) || cfg.music.notchScale <= 0f) {
            return 1.0f;
        }
        return Math.max(0.70f, Math.min(1.60f, cfg.music.notchScale));
    }

    public static float getLogicalWidth(boolean expanded, float nScale) {
        return (expanded ? 334f : 264f) * nScale;
    }

    public static float getLogicalHeight(float nScale) {
        return 40f * nScale;
    }

    private static long lastMusicActiveMs = 0L;

    public static void render(float dt, int fbW, int fbH, boolean interactiveCursor) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || (cfg.notch != null && cfg.notch.enabled) || !cfg.music.enabled || !cfg.music.showNotch) return;

        long nowMs = System.currentTimeMillis();
        FluxMusicTrack track = FluxMusicManager.getCurrentTrack();
        boolean activelyPlaying = (FluxMusicManager.isPlaying() && !FluxMusicManager.isPaused()) || FluxMusicManager.isLoading();
        if (activelyPlaying || animHover > 0.2f || dragging) {
            lastMusicActiveMs = nowMs;
        }
        boolean inMusicTab = FluxVectorOverlay.visible && FluxVectorDashboard.isMusicTabActive();
        boolean shouldShow = activelyPlaying || inMusicTab || (track != null && (nowMs - lastMusicActiveMs) < 8_000L);
        animShow = smooth(animShow, shouldShow ? 1f : 0f, dt, 11f);
        if (animShow < 0.02f) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getWindow() == null) return;
        if (mc.options != null && mc.options.playerListKey != null && mc.options.playerListKey.isPressed()) return;
        Window w = mc.getWindow();
        float guiScale = Math.max(1f, (float) w.getScaleFactor());
        float guiW = fbW / guiScale;
        float guiH = fbH / guiScale;
        float nScale = getNotchScale(cfg);

        // Strictly show lyrics ONLY when synced timestamps exist AND vocals are actively being sung (not silent)
        FluxLyricsService.LyricResult lyricRes = track != null ? FluxLyricsService.getActiveResult() : null;
        long elapsedMs = FluxMusicManager.getElapsedMs();
        boolean isPlaybackActive = FluxMusicManager.isPlaying() || FluxMusicManager.isPaused();
        boolean isSilent = !FluxMusicManager.isPaused() && FluxMusicManager.isVocalSilent();
        int lyricIdx = (isPlaybackActive && !isSilent && lyricRes != null && lyricRes.synced && lyricRes.lines != null)
                ? FluxLyricsService.findActiveLineIndex(lyricRes.lines, elapsedMs)
                : -1;
        boolean hasActiveLyric = lyricIdx >= 0 && lyricIdx < lyricRes.lines.size()
                && !lyricRes.lines.get(lyricIdx).text.isBlank();
        animLyricShow = smooth(animLyricShow, hasActiveLyric ? 1f : 0f, dt, 14f);

        long trackDurMs = (track != null && track.durationSec > 0) ? track.durationSec * 1000L : 0L;
        List<FluxLyricsService.LyricWord> words = hasActiveLyric
                ? FluxLyricsService.resolveLineWords(lyricRes.lines, lyricIdx, trackDurMs)
                : Collections.emptyList();
        boolean isWordTimed = hasActiveLyric && lyricRes.lines.get(lyricIdx).wordTimed;
        long visualLeadMs = isWordTimed ? 60L : 120L;
        int activeWordIdx = !words.isEmpty() ? FluxLyricsService.findActiveWordIndex(words, elapsedMs + visualLeadMs) : -1;
        boolean rtlLine = hasActiveLyric && lyricRes.lines.get(lyricIdx).rtl;

        float savedHudFont = hudFontScale;
        float effScale = guiScale * nScale;
        hudFontScale = Math.min(2.6f, Math.max(0.95f, guiScale * 0.56f * nScale));

        float desiredLogicalW;
        if (hasActiveLyric) {
            String shapedLine = FluxUrduText.shapeForImGui(lyricRes.lines.get(lyricIdx).text);
            float lineLogicalW = textSize(shapedLine, 4)[0] / guiScale;
            desiredLogicalW = Math.max(300f * nScale, Math.min(440f * nScale, lineLogicalW + 108f * nScale));
        } else {
            desiredLogicalW = lerp(264f, 334f, animHover) * nScale;
        }
        desiredLogicalW = Math.max(desiredLogicalW, lerp(264f, 334f, animHover) * nScale);
        smoothBaseW = smooth(smoothBaseW, desiredLogicalW, dt, 10f);

        float mouseGuiX = -1e4f;
        float mouseGuiY = -1e4f;
        boolean mouseDown = false;
        boolean mouseClicked = false;
        if (interactiveCursor) {
            double[] cx = new double[1], cy = new double[1];
            GLFW.glfwGetCursorPos(w.getHandle(), cx, cy);
            mouseGuiX = (float) (cx[0] * fbW / Math.max(1, w.getWidth()) / guiScale);
            mouseGuiY = (float) (cy[0] * fbH / Math.max(1, w.getHeight()) / guiScale);
            mouseDown = GLFW.glfwGetMouseButton(w.getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
            mouseClicked = mouseDown && !prevMouseDown;
        } else {
            dragging = false;
        }
        prevMouseDown = mouseDown;

        float baseW = Math.min(guiW - 16f, smoothBaseW);
        float baseH = getLogicalHeight(nScale);

        float savedNy = cfg.music.notchY < 0f ? 46f : cfg.music.notchY;
        float nx = cfg.music.notchX < 0f ? (guiW - baseW) / 2f : cfg.music.notchX;
        float ny = savedNy;
        nx = Math.max(6f, Math.min(guiW - baseW - 6f, nx));
        ny = Math.max(6f, Math.min(guiH - baseH - 6f, ny));

        boolean hovered = interactiveCursor && inRect(mouseGuiX, mouseGuiY, nx, ny, baseW, baseH);
        animHover = smooth(animHover, (hovered || dragging) ? 1f : 0f, dt, 13f);

        float btnSize = 20f * nScale;
        float nextBtnX = nx + baseW - 10f * nScale - btnSize;
        float playBtnX = nextBtnX - 5f * nScale - btnSize;
        float prevBtnX = playBtnX - 5f * nScale - btnSize;
        float btnY = ny + (baseH - btnSize) * 0.5f;

        boolean hitPrev = animHover > 0.30f && inRect(mouseGuiX, mouseGuiY, prevBtnX, btnY, btnSize, btnSize);
        boolean hitPlay = animHover > 0.30f && inRect(mouseGuiX, mouseGuiY, playBtnX, btnY, btnSize, btnSize);
        boolean hitNext = animHover > 0.30f && inRect(mouseGuiX, mouseGuiY, nextBtnX, btnY, btnSize, btnSize);
        animPrevBtn = smooth(animPrevBtn, hitPrev ? 1f : 0f, dt, 16f);
        animPlayBtn = smooth(animPlayBtn, hitPlay ? 1f : 0f, dt, 16f);
        animNextBtn = smooth(animNextBtn, hitNext ? 1f : 0f, dt, 16f);

        if (interactiveCursor && mouseClicked) {
            if (hitPrev) {
                FluxVectorInput.playClick();
                FluxMusicManager.previous();
            } else if (hitPlay) {
                FluxVectorInput.playClick();
                FluxMusicManager.togglePlayPause();
            } else if (hitNext) {
                FluxVectorInput.playClick();
                FluxMusicManager.next();
            } else if (hovered) {
                dragging = true;
                dragOffsetX = mouseGuiX - nx;
                dragOffsetY = mouseGuiY - savedNy;
            }
        }

        if (dragging) {
            if (mouseDown) {
                float targetX = Math.round((mouseGuiX - dragOffsetX) / 2f) * 2f;
                float targetY = Math.round((mouseGuiY - dragOffsetY) / 2f) * 2f;
                if (Math.abs((targetX + baseW / 2f) - guiW / 2f) <= 5f) {
                    line(fbW / 2f, 0, fbW / 2f, fbH, 1f, withAlpha(WHITE, 0.28f));
                    cfg.music.notchX = -1f;
                } else {
                    cfg.music.notchX = Math.max(6f, Math.min(guiW - baseW - 6f, targetX));
                }
                cfg.music.notchY = Math.max(6f, Math.min(guiH - baseH - 6f, targetY));
                nx = cfg.music.notchX < 0f ? (guiW - baseW) / 2f : cfg.music.notchX;
                ny = Math.max(6f, Math.min(guiH - baseH - 6f, cfg.music.notchY));
            } else {
                dragging = false;
                FluxConfigManager.save();
            }
        }

        float[] rawBands = FluxMusicManager.getVisualizerBands();
        boolean paused = FluxMusicManager.isPaused();
        long now = System.currentTimeMillis();
        for (int i = 0; i < 5; i++) {
            float target = paused || track == null ? 0.14f : Math.max(0.18f, rawBands[i]);
            if (FluxMusicManager.isLoading()) {
                target = 0.25f + 0.35f * (float) Math.abs(Math.sin(now * 0.006 + i * 0.7));
            }
            smoothBands[i] = smooth(smoothBands[i], target, dt, 18f);
        }

        float slideOffset = (1f - easeOutCubic(animShow)) * 14f;
        float px = nx * guiScale;
        float py = (ny - slideOffset) * guiScale;
        float pw = baseW * guiScale;
        float ph = baseH * guiScale;

        float savedOx = ox, savedOy = oy, savedScale = scale, savedAnimScale = animScale, savedAnimDY = animDY, savedAlpha = gAlpha;
        try {
            ox = 0f;
            oy = 0f;
            scale = 1f;
            animScale = 1f;
            animDY = 0f;
            gAlpha = animShow;

            drawUnifiedNotch(px, py, pw, ph, effScale, track, animHover, animPrevBtn, animPlayBtn, animNextBtn,
                    interactiveCursor, hasActiveLyric, words, activeWordIdx, rtlLine);
        } finally {
            ox = savedOx;
            oy = savedOy;
            scale = savedScale;
            animScale = savedAnimScale;
            animDY = savedAnimDY;
            gAlpha = savedAlpha;
            hudFontScale = savedHudFont;
        }
    }

    public static void renderPreview(float px, float py, float pw, float ph, float guiScale, float hoverAnim, float nScale) {
        FluxMusicTrack track = FluxMusicManager.getCurrentTrack();
        if (track == null) {
            track = new FluxMusicTrack("preview", "Moon Obsidian Audio", "Drag or Resize Corner", FluxMusicTrack.Source.AUDIUS, "", "", 180);
        }
        float savedHudFont = hudFontScale;
        hudFontScale = Math.min(2.6f, Math.max(0.95f, guiScale * 0.56f * nScale));
        try {
            drawUnifiedNotch(px, py, pw, ph, guiScale * nScale, track, hoverAnim, 0f, 0f, 0f,
                    false, false, Collections.emptyList(), -1, false);
        } finally {
            hudFontScale = savedHudFont;
        }
    }

    private static void drawUnifiedNotch(float px, float py, float pw, float ph, float effScale,
                                         FluxMusicTrack track, float hoverAnim,
                                         float prevBtnAnim, float playBtnAnim, float nextBtnAnim, boolean showControls,
                                         boolean hasActiveLyric, List<FluxLyricsService.LyricWord> words,
                                         int activeWordIdx, boolean rtlLine) {
        // Sleek full-capsule pill matching Dynamic Island style
        float rad = ph * 0.48f;
        drawGlassSurface(px, py, pw, ph, rad, hoverAnim, dragging ? 1f : 0f);

        float sheenPad = 16f * effScale;
        line(px + sheenPad, py + 1.1f * effScale, px + pw - sheenPad, py + 1.1f * effScale, 1f,
                withAlpha(WHITE, 0.14f + hoverAnim * 0.10f));

        // 1. Left Cover Art Thumbnail (rounded icon)
        float artSize = 26f * effScale;
        float artX = px + 8f * effScale;
        float artY = py + (ph - artSize) * 0.5f;
        int thumbTex = (track != null && !track.thumbnailUrl.isEmpty())
                ? FluxMusicThumbnailCache.getTextureId(track.thumbnailUrl)
                : 0;

        if (thumbTex != 0 && dl != null) {
            dl.addImageRounded((long) thumbTex, artX, artY, artX + artSize, artY + artSize,
                    0f, 0f, 1f, 1f, col(WHITE), 8f * effScale);
            strokeRect(artX, artY, artSize, artSize, 8f * effScale, 1f, withAlpha(WHITE, 0.20f));
        } else {
            fillRect(artX, artY, artSize, artSize, 8f * effScale, COLOR_INPUT);
            strokeRect(artX, artY, artSize, artSize, 8f * effScale, 1f, withAlpha(WHITE, 0.14f));
            drawNoteGlyph(artX + artSize * 0.5f, artY + artSize * 0.5f, 5.5f * effScale,
                    hasActiveLyric ? WARM_SPOKEN : WHITE);
        }

        // 2. Right Side: 3-Bar Equalizer (idle) OR Prev / Play-Pause / Next (hover)
        float rightReserved;
        if (showControls && hoverAnim > 0.25f) {
            rightReserved = 82f * effScale;
            float btnSize = 20f * effScale;
            float nextX = px + pw - 10f * effScale - btnSize;
            float playX = nextX - 5f * effScale - btnSize;
            float prevX = playX - 5f * effScale - btnSize;
            float by = py + (ph - btnSize) * 0.5f;

            float[] prevBg = withAlpha(lerp(COLOR_BUTTON, COLOR_HOVER, prevBtnAnim), hoverAnim);
            fillRect(prevX, by, btnSize, btnSize, 6f * effScale, prevBg);
            strokeRect(prevX, by, btnSize, btnSize, 6f * effScale, 1f, withAlpha(WHITE, 0.25f * hoverAnim));
            drawPrevGlyph(prevX + btnSize * 0.5f, by + btnSize * 0.5f, 4.0f * effScale, withAlpha(WHITE, hoverAnim));

            float[] playBg = withAlpha(lerp(COLOR_BUTTON, COLOR_HOVER, playBtnAnim), hoverAnim);
            fillRect(playX, by, btnSize, btnSize, 6f * effScale, playBg);
            strokeRect(playX, by, btnSize, btnSize, 6f * effScale, 1f, withAlpha(WHITE, 0.25f * hoverAnim));
            drawPlayPauseGlyph(playX + btnSize * 0.5f, by + btnSize * 0.5f, 4.2f * effScale,
                    !FluxMusicManager.isPaused() && FluxMusicManager.isPlaying(), withAlpha(WHITE, hoverAnim));

            float[] nextBg = withAlpha(lerp(COLOR_BUTTON, COLOR_HOVER, nextBtnAnim), hoverAnim);
            fillRect(nextX, by, btnSize, btnSize, 6f * effScale, nextBg);
            strokeRect(nextX, by, btnSize, btnSize, 6f * effScale, 1f, withAlpha(WHITE, 0.25f * hoverAnim));
            drawNextGlyph(nextX + btnSize * 0.5f, by + btnSize * 0.5f, 4.0f * effScale, withAlpha(WHITE, hoverAnim));
        } else {
            rightReserved = 28f * effScale;
            float barW = 2.4f * effScale;
            float barGap = 2.4f * effScale;
            float eqStartX = px + pw - 14f * effScale - (3 * barW + 2 * barGap);
            float eqCenterY = py + ph * 0.5f;
            boolean paused = FluxMusicManager.isPaused();
            int[] idxMap = {0, 2, 4};
            float[] barCol = hasActiveLyric ? WARM_SPOKEN : WHITE;
            for (int i = 0; i < 3; i++) {
                float energy = Math.max(0.18f, smoothBands[idxMap[i]]);
                float bh = (paused || track == null) ? (4.5f * effScale) : (4.2f + energy * 10.5f) * effScale;
                fillRect(eqStartX + i * (barW + barGap), eqCenterY - bh * 0.5f, barW, bh, 1.2f * effScale,
                        withAlpha(barCol, (paused || track == null) ? 0.45f : 0.94f));
            }
        }

        // 3. Center Content: Single-Line Progressive Word Highlight OR Track Info
        float textLeft = artX + artSize + 10f * effScale;
        float maxTextW = Math.max(40f * effScale, (px + pw) - textLeft - rightReserved - 4f * effScale);

        if (hasActiveLyric && !words.isEmpty() && dl != null) {
            float lineH = textSize("Ag", 4)[1];
            float ly = py + (ph - lineH) * 0.5f - 0.5f * effScale;
            dl.pushClipRect(textLeft - 2f, py + 3f, textLeft + maxTextW + 2f, py + ph - 3f, true);
            try {
                renderInlineSpokenPhrase(words, activeWordIdx, rtlLine, textLeft, ly, maxTextW, effScale, Math.max(0.2f, animLyricShow));
            } finally {
                dl.popClipRect();
            }
        } else {
            String title = track != null ? track.title : "Music Notch Preview";
            String artist = track != null ? track.artist : "Drag anywhere to move";
            if (track != null && FluxMusicManager.isLoading()) {
                artist = FluxMusicManager.getStatusText();
            } else if (track != null && FluxMusicManager.isPaused()) {
                artist = "Paused - " + artist;
            }
            String clippedTitle = clipText(title, 4, maxTextW);
            String clippedArtist = clipText(artist, 3, maxTextW);
            float[] tSz = textSize(clippedTitle, 4);
            float[] aSz = textSize(clippedArtist, 3);
            float totalTH = tSz[1] + aSz[1] + 1.2f * effScale;
            float ty = py + (ph - totalTH) * 0.5f - 0.5f * effScale;
            text(clippedTitle, textLeft, ty, 4, WHITE);
            text(clippedArtist, textLeft, ty + tSz[1] + 1.2f * effScale, 3, COLOR_TEXT_MUTED);
        }

        // 4. Minimal Progress Hairline along the bottom
        float progress = 0f;
        if (track != null && track.durationSec > 0) {
            progress = clamp01((float) FluxMusicManager.getElapsedSec() / (float) track.durationSec);
        } else if (track != null) {
            progress = 0.35f + 0.25f * (float) Math.sin(System.currentTimeMillis() * 0.002);
        }
        float barPad = 18f * effScale;
        float trackW = Math.max(10f, pw - barPad * 2f);
        float barY = py + ph - 2.3f * effScale;
        fillRect(px + barPad, barY, trackW, 1.1f * effScale, 0.6f, withAlpha(WHITE, 0.10f));
        if (progress > 0.005f) {
            fillRect(px + barPad, barY, Math.max(4f * effScale, trackW * progress), 1.1f * effScale, 0.6f,
                    withAlpha(hasActiveLyric ? WARM_SPOKEN : WHITE, 0.85f));
        }
    }

    /**
     * Renders progressive inline word highlighting cleanly without boxes or clipping:
     * Spoken & active words glow warm-white; upcoming words remain soft slate-gray.
     */
    private static void renderInlineSpokenPhrase(List<FluxLyricsService.LyricWord> words, int activeWordIdx,
                                                 boolean rtlLine, float areaX, float y, float maxW,
                                                 float effScale, float alpha) {
        int count = words.size();
        String[] shaped = new String[count];
        float[] widths = new float[count];
        float spaceW = Math.max(3.6f * effScale, textSize(" ", 4)[0]);
        float totalW = 0f;
        for (int i = 0; i < count; i++) {
            shaped[i] = FluxUrduText.shapeForImGui(words.get(i).text);
            widths[i] = textSize(shaped[i], 4)[0];
            totalW += widths[i];
            if (i > 0) totalW += spaceW;
        }

        float[] drawX = new float[count];
        float cur = 0f;
        if (rtlLine) {
            cur = totalW;
            for (int i = 0; i < count; i++) {
                cur -= widths[i];
                drawX[i] = cur;
                cur -= spaceW;
            }
        } else {
            for (int i = 0; i < count; i++) {
                drawX[i] = cur;
                cur += widths[i] + spaceW;
            }
        }

        float offsetX;
        if (totalW <= maxW) {
            offsetX = rtlLine ? (areaX + maxW - totalW) : areaX;
        } else if (activeWordIdx >= 0 && activeWordIdx < count) {
            float activeCenter = drawX[activeWordIdx] + widths[activeWordIdx] * 0.5f;
            float pan = Math.max(0f, Math.min(totalW - maxW, activeCenter - maxW * 0.5f));
            offsetX = areaX - pan;
        } else {
            offsetX = areaX;
        }

        float[] litCol = withAlpha(WARM_SPOKEN, alpha);
        float[] dimCol = withAlpha(MUTED_UPCOMING, alpha);
        for (int i = 0; i < count; i++) {
            float wx = offsetX + drawX[i];
            float ww = widths[i];
            if (wx + ww < areaX - 4f || wx > areaX + maxW + 4f) continue;
            text(shaped[i], wx, y, 4, (i <= activeWordIdx) ? litCol : dimCol);
        }
    }

    private static void drawNoteGlyph(float cx, float cy, float r, float[] color) {
        if (dl == null) return;
        int c = col(withAlpha(color, 0.9f));
        dl.addCircleFilled(cx - r * 0.25f, cy + r * 0.45f, r * 0.38f, c, 12);
        dl.addRectFilled(cx + r * 0.05f, cy - r * 0.65f, cx + r * 0.25f, cy + r * 0.45f, c, 0f);
        dl.addRectFilled(cx + r * 0.05f, cy - r * 0.65f, cx + r * 0.65f, cy - r * 0.42f, c, 0f);
    }

    private static boolean inRect(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static String clipText(String s, int fontIdx, float maxW) {
        if (s == null) return "";
        if (textSize(s, fontIdx)[0] <= maxW) return s;
        String ell = "...";
        int end = s.length();
        while (end > 1 && textSize(s.substring(0, end) + ell, fontIdx)[0] > maxW) {
            end--;
        }
        return s.substring(0, end) + ell;
    }

    private static void drawPlayPauseGlyph(float cx, float cy, float r, boolean isPlaying, float[] color) {
        if (dl == null) return;
        int c = col(color);
        if (isPlaying) {
            float bw = Math.max(1.5f, r * 0.42f);
            float gap = r * 0.35f;
            dl.addRectFilled(cx - gap - bw, cy - r, cx - gap, cy + r, c, 1f);
            dl.addRectFilled(cx + gap, cy - r, cx + gap + bw, cy + r, c, 1f);
        } else {
            dl.addTriangleFilled(cx - r * 0.65f, cy - r, cx - r * 0.65f, cy + r, cx + r * 0.95f, cy, c);
        }
    }

    private static void drawPrevGlyph(float cx, float cy, float r, float[] color) {
        if (dl == null) return;
        int c = col(color);
        dl.addRectFilled(cx - r * 0.85f, cy - r * 0.85f, cx - r * 0.45f, cy + r * 0.85f, c, 1f);
        dl.addTriangleFilled(cx + r * 0.85f, cy - r * 0.85f, cx + r * 0.85f, cy + r * 0.85f, cx - r * 0.35f, cy, c);
    }

    private static void drawNextGlyph(float cx, float cy, float r, float[] color) {
        if (dl == null) return;
        int c = col(color);
        dl.addTriangleFilled(cx - r * 0.85f, cy - r * 0.85f, cx - r * 0.85f, cy + r * 0.85f, cx + r * 0.35f, cy, c);
        dl.addRectFilled(cx + r * 0.45f, cy - r * 0.85f, cx + r * 0.85f, cy + r * 0.85f, c, 1f);
    }
}
