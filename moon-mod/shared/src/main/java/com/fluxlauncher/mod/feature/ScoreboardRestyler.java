package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;
import net.minecraft.text.Text;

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
    private static String cachedTitleStr = "";
    private static int cachedCardWidth = 0;
    private static int cachedCardHeight = 0;
    private static int cachedTitleXOffset = 0;
    private static ScoreboardObjective lastObjective = null;

    private static final int ROW_HEIGHT = 13;
    private static final int PAD_X = 10;
    private static final float SCOREBOARD_SCALE = 1.25f;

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

        int screenW = (int) (context.getScaledWindowWidth() / SCOREBOARD_SCALE);
        int screenH = (int) (context.getScaledWindowHeight() / SCOREBOARD_SCALE);

        int x = screenW - cachedCardWidth - 8;
        int y = (screenH - cachedCardHeight) / 2;

        // 1. Render Authentic Obsidian Cyber-Glass Squircle Card
        if (config.scoreboardTab.roundedBackground) {
            // Multi-tier diffused ambient drop shadow
            FluxRenderUtils.drawSquircle(context, x - 2, y + 1, cachedCardWidth + 4, cachedCardHeight + 4, 10, 0x18000000, 0);
            FluxRenderUtils.drawSquircle(context, x - 1, y + 2, cachedCardWidth + 2, cachedCardHeight + 2, 9, 0x24000000, 0);
            FluxRenderUtils.drawSquircle(context, x, y + 2, cachedCardWidth, cachedCardHeight, 8, 0x38000000, 0);
            // Cyber-glass obsidian panel with refined specular hairline border
            FluxRenderUtils.drawSquircle(context, x, y, cachedCardWidth, cachedCardHeight, 8, 0xB80B1019, 0x22FFFFFF);
        } else {
            context.fill(x, y, x + cachedCardWidth, y + cachedCardHeight, 0xA0000000);
        }

        // 2. Title Header / Username (Bold Plus Jakarta Sans vector typography)
        int titleX = x + cachedTitleXOffset;
        int curY = y + 6;
        if (config.scoreboardTab.customFont) {
            FluxFont.drawWithShadow(context, tr, cachedTitleStr, titleX, curY, FluxTheme.TEXT_TITLE, true);
        } else {
            context.drawTextWithShadow(tr, cachedTitleStr, titleX, curY, FluxTheme.TEXT_TITLE);
        }

        curY += ROW_HEIGHT + 3;

        // 3. Render Rows with default Minecraft font (keeps all server icons, $, ★, 🗡, ⏱, formatting intact)
        boolean hideNumbers = config.scoreboardTab.hideNumbers;
        for (int i = 0; i < cachedRows.size(); i++) {
            RowData row = cachedRows.get(i);
            // Rest of scoreboard stays in authentic Minecraft font as requested
            context.drawTextWithShadow(tr, row.name, x + PAD_X, curY, FluxTheme.TEXT_TITLE);

            // Draw score badge on right if not hidden
            if (!hideNumbers) {
                int scoreX = x + cachedCardWidth - PAD_X - row.valWidth;
                FluxRenderUtils.drawSquircle(context, scoreX - 4, curY - 1, row.valWidth + 8, 10, 4, 0x501F2937, 0x25FFFFFF);
                context.drawTextWithShadow(tr, Text.literal(row.valStr), scoreX, curY, 0xFF38BDF8);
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
        boolean customFont = config.scoreboardTab.customFont;

        Text title = objective.getDisplayName();
        cachedTitleStr = title.getString();
        int titleW = customFont ? FluxFont.getWidth(tr, cachedTitleStr, true) : tr.getWidth(cachedTitleStr);
        int maxW = titleW;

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
        cachedCardHeight = (cachedRows.size() + 1) * ROW_HEIGHT + 13;
        cachedTitleXOffset = Math.max(PAD_X, (cachedCardWidth - titleW) / 2);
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
