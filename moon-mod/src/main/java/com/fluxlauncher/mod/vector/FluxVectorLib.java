package com.fluxlauncher.mod.vector;

import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImGui;
import imgui.ImVec2;

import java.util.ArrayList;

/**
 * High-performance hardware vector drawing library for Flux Client.
 * Directly ported from the ApertureMod / Star Client vector engine.
 * Leverages Dear ImGui's ImDrawList with TrueType fonts, subpixel anti-aliasing,
 * coordinate transformations, and micro-ambient occlusion drop shadows.
 */
public final class FluxVectorLib {
    public static ImDrawList dl;
    public static float ox, oy;
    public static float gAlpha = 1f;
    public static float scale = 1f;
    public static float hudFontScale = 1f;

    public static float computeUiScale(int fbW, int fbH, float guiScale) {
        float maxScale = Math.min(2.4f, Math.min(fbW / 680f, fbH / 520f));
        float target = Math.max(0.55f, guiScale * 0.55f);
        return Math.max(0.55f, Math.min(target, maxScale));
    }
    public static float animScale = 1f, animDY = 0f;
    public static float animPivotX = -1f, animPivotY = -1f;
    public static final float CANVAS_W = 960f, CANVAS_H = 540f;

    public static final ImFont[] FONT = new ImFont[11];
    public static final float[] FONT_SIZE = {22, 26, 17, 15, 12, 14, 20, 20, 28, 28, 16};
    public static float[] BAKED = FONT_SIZE.clone();

    private FluxVectorLib() {}

    /** Converts float[4] {r,g,b,a} into ImU32 (IM_COL32 / ABGR layout) with global alpha. */
    public static int col(float[] c) {
        float a = gAlpha * c[3];
        float v1 = a >= 0f ? Math.min(1f, a) : 0f;
        return (int) (c[0] * 255f + 0.5f) | ((int) (c[1] * 255f + 0.5f) << 8) | ((int) (c[2] * 255f + 0.5f) << 16) | ((int) (v1 * 255f + 0.5f) << 24);
    }

    public static int col(int rgb, float a) {
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        return col(new float[]{r, g, b, a});
    }

    public static float[] withAlpha(float[] c, float a) {
        return new float[]{c[0], c[1], c[2], c[3] * a};
    }

    public static float[] lerp(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t};
    }

    public static float lerp(float a, float b, float t) {
        return (b - a) * t + a;
    }

    public static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    public static float smooth(float cur, float target, float dt, float speed) {
        if (dt > 0f) return (1f - (float) Math.exp(-speed * dt)) * (target - cur) + cur;
        return cur;
    }

    public static float easeOutCubic(float t) {
        return 1f - (float) Math.pow(1f - t, 3.0);
    }

    public static float easeInOutQuad(float a) {
        float v = a + a;
        if (a >= 0.5f) return 1f - (float) Math.pow(2.0 - v, 2.0) * 0.5f;
        return v * a;
    }

    public static float easeInOutCubic(float t) {
        if (t >= 0.5f) return 1f - (float) Math.pow(2.0 - (t + t), 3.0) * 0.5f;
        return t * 4f * t * t;
    }

    private static final ArrayList<float[]> XF = new ArrayList<>();

    public static void pushTransform(float px, float py, float angle, float scaleVal) {
        XF.add(new float[]{px, py, (float) Math.cos(angle), (float) Math.sin(angle), scaleVal});
    }

    public static void popTransform() {
        if (!XF.isEmpty()) XF.remove(XF.size() - 1);
    }

    public static boolean hasTransform() {
        return !XF.isEmpty();
    }

    static float[] anim(float sx, float sy) {
        if (animScale == 1f && animDY == 0f) return new float[]{sx, sy};
        float cx = animPivotX >= 0f ? animPivotX : (ox + CANVAS_W * 0.5f * scale);
        float cy = animPivotY >= 0f ? animPivotY : (oy + CANVAS_H * 0.5f * scale);
        return new float[]{cx + (sx - cx) * animScale, cy + (sy - cy) * animScale + animDY * scale};
    }

    public static float[] pt(float x, float y) {
        if (XF.isEmpty()) return anim(ox + x * scale, oy + y * scale);
        float[] t = XF.get(XF.size() - 1);
        float v5 = (x - t[0]) * t[4], v6 = (y - t[1]) * t[4];
        return anim(ox + ((t[2] * v5 - t[3] * v6) + t[0]) * scale, oy + ((t[3] * v5 + t[2] * v6) + t[1]) * scale);
    }

    public static void fillRect(float x, float y, float w, float h, float rounding, float[] c) {
        if (dl == null || w <= 0 || h <= 0) return;
        float[] a = pt(x, y), b = pt(x + w, y + h);
        if (rounding > 0.5f || XF.isEmpty()) {
            dl.addRectFilled(a[0], a[1], b[0], b[1], col(c), rounding > 0.5f ? rounding * scale * animScale : 0f, 0);
            return;
        }
        float[] q2 = pt(x + w, y), q4 = pt(x, y + h);
        dl.addQuadFilled(a[0], a[1], q2[0], q2[1], b[0], b[1], q4[0], q4[1], col(c));
    }

    public static void strokeRect(float x, float y, float w, float h, float rounding, float thickness, float[] c) {
        if (dl == null || w <= 0 || h <= 0) return;
        float[] a = pt(x, y), b = pt(x + w, y + h);
        dl.addRect(a[0], a[1], b[0], b[1], col(c), rounding * scale * animScale, 0, Math.max(1f, thickness * scale * animScale));
    }

    public static void fillRectFlags(float x, float y, float w, float h, float rounding, int flags, float[] c) {
        if (dl == null || w <= 0 || h <= 0) return;
        float[] a = pt(x, y), b = pt(x + w, y + h);
        dl.addRectFilled(a[0], a[1], b[0], b[1], col(c), rounding * scale * animScale, flags);
    }

    public static void line(float x1, float y1, float x2, float y2, float thickness, float[] c) {
        if (dl == null) return;
        float[] a = pt(x1, y1), b = pt(x2, y2);
        dl.addLine(a[0], a[1], b[0], b[1], col(c), Math.max(1f, thickness * scale * animScale));
    }

    public static void pushClip(float x, float y, float w, float h) {
        if (dl == null) return;
        float[] a = anim(ox + x * scale, oy + y * scale), b = anim(ox + (x + w) * scale, oy + (y + h) * scale);
        dl.pushClipRect(a[0], a[1], b[0], b[1], true);
    }

    public static void popClip() {
        if (dl != null) dl.popClipRect();
    }

    public static float[] textSize(String s, int font) {
        if (s == null || s.isEmpty()) return new float[]{0f, 0f};
        ImFont f = FONT[font];
        if (f == null) return new float[]{s.length() * FONT_SIZE[font] * 0.5f, FONT_SIZE[font]};
        ImGui.pushFont(f, BAKED[font]);
        ImVec2 v = new ImVec2();
        ImGui.calcTextSize(v, s);
        ImGui.popFont();
        float k = FONT_SIZE[font] * hudFontScale / BAKED[font];
        return new float[]{v.x * k, v.y * k};
    }

    public static void text(String s, float x, float y, int font, float[] c) {
        if (dl == null || s == null || s.isEmpty()) return;
        ImFont f = FONT[font];
        if (f == null) return;
        boolean groupA = font <= 1 || (font - 6) <= 3 && font >= 6;
        boolean groupB = (font >= 2 && font <= 5) || font == 10;
        float a = gAlpha * c[3];
        if (a > 0.05f && (groupA || groupB)) {
            int sa = (int) ((groupA ? 85f : 45f) * a);
            float[] ps = pt(x + 1f, y + 1f);
            if (sa != 0) dl.addText(f, Math.max(1, Math.round(FONT_SIZE[font] * hudFontScale * scale * animScale)), Math.round(ps[0]), Math.round(ps[1]), sa << 24, s);
        }
        int cc = col(c);
        float[] pp = pt(x, y);
        if ((cc & 0xFF000000) != 0) dl.addText(f, Math.max(1, Math.round(FONT_SIZE[font] * hudFontScale * scale * animScale)), Math.round(pp[0]), Math.round(pp[1]), cc, s);
    }

    public static void textBox(String s, float x, float y, float w, float h, int font, float[] c, boolean hc, boolean vc) {
        if (s == null || s.isEmpty()) return;
        float[] sz = textSize(s, font);
        if (hc) x = (w - sz[0]) * 0.5f + x;
        if (vc) y = (h - sz[1]) * 0.5f + y;
        text(s, x, y, font, c);
    }

    /** Centers a button label in its native face size, shrinking proportionally only when needed. */
    public static void textBoxFit(String s, float x, float y, float w, float h, int font, float[] c) {
        if (dl == null || s == null || s.isEmpty() || w <= 0f || h <= 0f) return;
        float maxW = Math.max(1f, w - 12f);
        float maxH = Math.max(1f, h - 4f);
        float[] measured = textSize(s, font);
        if (measured[0] <= 0f || measured[1] <= 0f) return;

        float fit = Math.min(1f, Math.min(maxW / measured[0], maxH / measured[1]));
        String shown = s;
        if (fit < 0.65f) {
            shown = ellipsize(s, font, maxW / 0.65f);
            measured = textSize(shown, font);
            fit = Math.min(1f, Math.min(maxW / Math.max(1f, measured[0]), maxH / Math.max(1f, measured[1])));
        }

        float drawW = measured[0] * fit;
        float drawH = measured[1] * fit;
        drawTextAtScale(shown, x + (w - drawW) * 0.5f, y + (h - drawH) * 0.5f, font, c, fit);
    }

    private static void drawTextAtScale(String s, float x, float y, int font, float[] c, float fit) {
        ImFont f = FONT[font];
        if (f == null) return;
        int pixelSize = Math.max(1, Math.round(FONT_SIZE[font] * hudFontScale * scale * animScale * fit));
        float[] pp = pt(x, y);
        int color = col(c);
        if ((color & 0xFF000000) == 0) return;

        boolean shadowGroup = font <= 1 || (font >= 6 && font <= 9);
        float shadowAlpha = c[3] * gAlpha * (shadowGroup ? 0.33f : 0.18f);
        if (shadowAlpha > 0.05f) {
            float[] ps = pt(x + 1f, y + 1f);
            int shadow = ((int) (Math.min(1f, shadowAlpha) * 255f) << 24);
            dl.addText(f, pixelSize, Math.round(ps[0]), Math.round(ps[1]), shadow, s);
        }
        dl.addText(f, pixelSize, Math.round(pp[0]), Math.round(pp[1]), color, s);
    }

    public static String ellipsize(String s, int font, float maxW) {
        if (s == null || s.isEmpty()) return "";
        float w = textSize(s, font)[0];
        if (maxW >= w) return s;
        String t = s;
        while (!t.isEmpty() && textSize(t + "...", font)[0] > maxW) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "...";
    }

    public static void textEllipsis(String s, float x, float y, float maxW, int font, float[] c) {
        if (maxW <= 0f) return;
        text(ellipsize(s, font, maxW), x, y, font, c);
    }

    public static void textBoxEllipsis(String s, float x, float y, float w, float h, int font, float[] c, boolean hc, boolean vc) {
        if (w <= 0f) return;
        textBox(ellipsize(s, font, w), x, y, w, h, font, c, hc, vc);
    }

    public static void circleFilled(float cx, float cy, float r, float[] c) {
        if (dl == null) return;
        int cc = col(c);
        float[] a = pt(cx, cy);
        if ((cc & 0xFF000000) != 0 && r >= 0.5f) dl.addCircleFilled(a[0], a[1], r * scale * animScale, cc, 0);
    }

    public static void circle(float cx, float cy, float r, float thickness, float[] c) {
        if (dl == null) return;
        int cc = col(c);
        float[] a = pt(cx, cy);
        if ((cc & 0xFF000000) != 0 && r >= 0.5f) {
            dl.addCircle(a[0], a[1], r * scale * animScale, cc, 0, Math.max(1f, thickness * scale * animScale));
        }
    }

    public static void triangle(float x1, float y1, float x2, float y2, float x3, float y3, float thickness, float[] c) {
        if (dl == null) return;
        int cc = col(c);
        float[] p1 = pt(x1, y1), p2 = pt(x2, y2), p3 = pt(x3, y3);
        if ((cc & 0xFF000000) != 0) {
            dl.addTriangle(p1[0], p1[1], p2[0], p2[1], p3[0], p3[1], cc, Math.max(1f, thickness * scale * animScale));
        }
    }

    public static void triangleFilled(float x1, float y1, float x2, float y2, float x3, float y3, float[] c) {
        if (dl == null) return;
        int cc = col(c);
        float[] p1 = pt(x1, y1), p2 = pt(x2, y2), p3 = pt(x3, y3);
        if ((cc & 0xFF000000) != 0) {
            dl.addTriangleFilled(p1[0], p1[1], p2[0], p2[1], p3[0], p3[1], cc);
        }
    }
}
