package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * High-performance Cyber-Glass Scoreboard Sidebar Restyler for Flux Client.
 * Replaces Minecraft's harsh blocky black scoreboard with a sleek obsidian cyber-glass card,
 * custom Plus Jakarta Sans vector typography, squircle rounded corners, and optional numeric scores.
 */
public class ScoreboardRestyler {

    private static final Comparator<ScoreboardEntry> COMPARATOR =
            Comparator.comparing(ScoreboardEntry::value).reversed()
                    .thenComparing(ScoreboardEntry::owner, String.CASE_INSENSITIVE_ORDER);

    private static long lastScoreboardUpdate = 0L;
    private static final long SCOREBOARD_INTERVAL_MS = 100L; // 10Hz refresh
    private static final List<RowData> cachedRows = new ArrayList<>(16);
    private static Text cachedTitleText = Text.empty();
    private static int cachedCardWidth = 0;
    private static int cachedCardHeight = 0;
    private static int cachedTitleXOffset = 0;
    private static ScoreboardObjective lastObjective = null;

    private static final int ROW_HEIGHT = 12;
    private static final int HEADER_HEIGHT = 18;
    private static final int PAD_X = 10;
    private static final float SCOREBOARD_SCALE = 1.0f;

    private static final Identifier GLASS_CARD_ID = Identifier.of("fluxmod", "textures/gui/scoreboard_glass_card.png");
    private static int glassTexW = -1;
    private static int glassTexH = -1;
    private static int glassTexR = -1;

    public static void render(DrawContext context, ScoreboardObjective objective) {
        if (objective == null) return;

        FluxConfig config = FluxConfigManager.get();
        if (!config.masterEnabled || config.scoreboardTab == null || !config.scoreboardTab.restyleScoreboard) {
            return;
        }

        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer tr = client.textRenderer;
        Scoreboard scoreboard = objective.getScoreboard();

        long now = System.currentTimeMillis();
        if (objective != lastObjective || now - lastScoreboardUpdate >= SCOREBOARD_INTERVAL_MS) {
            updateScoreboardData(scoreboard, objective, config, tr);
            lastObjective = objective;
            lastScoreboardUpdate = now;
        }

        if (cachedRows.isEmpty()) return;

        // Scale up scoreboard by 25% so it is comfortably sized, prominent, and easily legible
        context.getMatrices().pushMatrix();
        context.getMatrices().scale(SCOREBOARD_SCALE, SCOREBOARD_SCALE);

        int screenW = context.getScaledWindowWidth();
        int screenH = context.getScaledWindowHeight();

        int x = config.scoreboardTab.x >= 0 ? config.scoreboardTab.x : (screenW - cachedCardWidth - 10);
        int y = config.scoreboardTab.y >= 0 ? config.scoreboardTab.y : (screenH - cachedCardHeight) / 2;
        x = Math.max(2, Math.min(x, screenW - cachedCardWidth - 2));
        y = Math.max(2, Math.min(y, screenH - cachedCardHeight - 2));

        // 1. Render Smoked Obsidian Glass Card using exact FluxVectorGlass.drawGlassSurface SDF anti-aliased texture
        float guiScale = (float) Math.max(1.0, client.getWindow().getScaleFactor());
        context.getMatrices().pushMatrix();
        context.getMatrices().scale(1.0f / guiScale, 1.0f / guiScale);
        int px = Math.round(x * guiScale);
        int py = Math.round(y * guiScale);
        int pw = Math.round(cachedCardWidth * guiScale);
        int ph = Math.round(cachedCardHeight * guiScale);
        int pr = Math.max(2, Math.round(7.0f * guiScale));
        int pHeaderH = Math.round(HEADER_HEIGHT * guiScale);
        int pDivPad = Math.round(6.0f * guiScale);

        if (config.scoreboardTab.roundedBackground) {
            ensureGlassCardTexture(client, pw, ph, pr);
            context.drawTexture(RenderPipelines.GUI_TEXTURED, GLASS_CARD_ID, px, py, 0.0f, 0.0f, pw, ph, pw, ph, pw, ph, 0xFFFFFFFF);
        } else {
            context.fill(px, py, px + pw, py + ph, 0xD7101013);
        }

        // Subtle header divider line (1px physical)
        context.fill(px + pDivPad, py + pHeaderH, px + pw - pDivPad, py + pHeaderH + 1, 0x24FFFFFF);
        context.getMatrices().popMatrix();

        // 2. Title Header (Default Minecraft font so custom server glyphs & colors render cleanly)
        int titleX = x + cachedTitleXOffset;
        context.drawText(tr, cachedTitleText, titleX, y + 5, 0xFFFFFFFF, true);

        int curY = y + HEADER_HEIGHT + 4;

        // 3. Render Rows with default Minecraft font (keeps all server icons, custom fonts, and formatting intact)
        boolean hideNumbers = config.scoreboardTab.hideNumbers;
        for (int i = 0; i < cachedRows.size(); i++) {
            RowData row = cachedRows.get(i);
            context.drawText(tr, row.name, x + PAD_X, curY, 0xFFFFFFFF, false);

            if (!hideNumbers) {
                int scoreX = x + cachedCardWidth - PAD_X - row.valWidth;
                context.drawText(tr, Text.literal(row.valStr), scoreX, curY, 0xFFE4E4E7, false);
            }

            curY += ROW_HEIGHT;
        }

        context.getMatrices().popMatrix();
    }

    private static void updateScoreboardData(Scoreboard scoreboard, ScoreboardObjective objective, FluxConfig config, TextRenderer tr) {
        cachedRows.clear();

        List<ScoreboardEntry> entries = new ArrayList<>();
        for (ScoreboardEntry entry : scoreboard.getScoreboardEntries(objective)) {
            if (!entry.hidden()) {
                entries.add(entry);
            }
        }
        if (entries.isEmpty()) return;

        entries.sort(COMPARATOR);
        if (entries.size() > 15) {
            entries = entries.subList(0, 15);
        }

        boolean hideNumbers = config.scoreboardTab.hideNumbers;

        cachedTitleText = objective.getDisplayName();
        int titleW = tr.getWidth(cachedTitleText);
        int maxW = Math.max(96, titleW);

        for (ScoreboardEntry entry : entries) {
            Team team = scoreboard.getScoreHolderTeam(entry.owner());
            Text nameText = Team.decorateName(team, entry.name());
            String valStr = String.valueOf(entry.value());

            // Measure rows with authentic Minecraft font metrics
            int nameW = tr.getWidth(nameText);
            int valW = hideNumbers ? 0 : tr.getWidth(valStr);
            if (hideNumbers) {
                maxW = Math.max(maxW, nameW);
            } else {
                maxW = Math.max(maxW, nameW + valW + 16);
            }

            cachedRows.add(new RowData(nameText, valStr, valW));
        }

        cachedCardWidth = maxW + PAD_X * 2;
        cachedCardHeight = HEADER_HEIGHT + 4 + cachedRows.size() * ROW_HEIGHT + 4;
        cachedTitleXOffset = Math.max(PAD_X, (cachedCardWidth - titleW) / 2);
    }

    private static void ensureGlassCardTexture(MinecraftClient client, int w, int h, int r) {
        if (w <= 0 || h <= 0) return;
        if (w == glassTexW && h == glassTexH && r == glassTexR) return;
        glassTexW = w;
        glassTexH = h;
        glassTexR = r;

        NativeImage img = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        float halfW = w * 0.5f;
        float halfH = h * 0.5f;
        float rad = Math.min(r, Math.min(halfW, halfH));
        float sheenH = Math.max(2.0f, h * 0.48f - 1.0f);
        float sheenHalfW = Math.max(1.0f, halfW - 1.0f);
        float sheenHalfH = sheenH * 0.5f;
        float sheenCenterY = 1.0f + sheenHalfH;
        float sheenRad = Math.max(0.0f, Math.min(rad - 1.0f, Math.min(sheenHalfW, sheenHalfH)));

        for (int y = 0; y < h; y++) {
            float cy = y + 0.5f;
            for (int x = 0; x < w; x++) {
                float cx = x + 0.5f;
                float qx = Math.abs(cx - halfW) - (halfW - rad);
                float qy = Math.abs(cy - halfH) - (halfH - rad);
                float ox = Math.max(qx, 0.0f);
                float oy = Math.max(qy, 0.0f);
                float d = (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0.0f) - rad;

                float fillCov = Math.max(0.0f, Math.min(1.0f, 0.5f - d));
                if (fillCov <= 0.001f) {
                    img.setColorArgb(x, y, 0x00000000);
                    continue;
                }

                // Base #101013 @ 84.3%
                float br = 16.0f / 255.0f;
                float bg = 16.0f / 255.0f;
                float bb = 19.0f / 255.0f;
                float ba = (215.0f / 255.0f) * fillCov;

                // Layer 1b: Rounded upper-half internal glass sheen (matches ImGui addRectFilled(..., rad - 1))
                float sqx = Math.abs(cx - halfW) - (sheenHalfW - sheenRad);
                float sqy = Math.abs(cy - sheenCenterY) - (sheenHalfH - sheenRad);
                float sox = Math.max(sqx, 0.0f);
                float soy = Math.max(sqy, 0.0f);
                float sd = (float) Math.sqrt(sox * sox + soy * soy) + Math.min(Math.max(sqx, sqy), 0.0f) - sheenRad;
                float sheenCov = Math.max(0.0f, Math.min(1.0f, 0.5f - sd));
                if (sheenCov > 0.001f) {
                    float sa = 0.035f * sheenCov;
                    br = br * (1.0f - sa) + sa;
                    bg = bg * (1.0f - sa) + sa;
                    bb = bb * (1.0f - sa) + sa;
                }

                // Layer 2: 1px anti-aliased outer border (16% white)
                float borderCov = Math.max(0.0f, Math.min(1.0f, 0.5f - Math.abs(d + 0.5f)));
                if (borderCov > 0.001f) {
                    float oa = 0.16f * borderCov;
                    // Layer 3: Upper-edge specular highlight (+10% white along top edge & top arcs)
                    if ((cy <= rad + 1.0f && qy >= 0.0f) || cy <= 1.5f) {
                        oa = Math.min(1.0f, oa + 0.10f * borderCov);
                    }
                    br = br * (1.0f - oa) + oa;
                    bg = bg * (1.0f - oa) + oa;
                    bb = bb * (1.0f - oa) + oa;
                    ba = Math.max(ba, oa);
                }

                int ia = Math.max(0, Math.min(255, Math.round(ba * 255.0f)));
                int ir = Math.max(0, Math.min(255, Math.round(br * 255.0f)));
                int ig = Math.max(0, Math.min(255, Math.round(bg * 255.0f)));
                int ib = Math.max(0, Math.min(255, Math.round(bb * 255.0f)));
                img.setColorArgb(x, y, (ia << 24) | (ir << 16) | (ig << 8) | ib);
            }
        }

        NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> "Flux Scoreboard Glass", img);
        tex.upload();
        client.getTextureManager().registerTexture(GLASS_CARD_ID, tex);
    }

    private static class RowData {
        final Text name;
        final String valStr;
        final int valWidth;

        RowData(Text name, String valStr, int valWidth) {
            this.name = name;
            this.valStr = valStr;
            this.valWidth = valWidth;
        }
    }
}
