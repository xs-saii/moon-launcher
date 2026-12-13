package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.DirectConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.AddServerScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * High-DPI Hardware Vector Multiplayer Server Browser for Flux Client.
 * Renders directly at RenderSystem.flipFrame with physical 1:1 monitor pixels,
 * Plus Jakarta Sans TrueType typography, analytical subpixel normal-fringe AA,
 * and obsidian cyber-glass cards.
 */
public final class FluxVectorMultiplayerMenu {
    private FluxVectorMultiplayerMenu() {}

    private static final Identifier LOGO_TEXTURE = Identifier.of("fluxmod", "textures/gui/icons/launcher_logo.png");

    private static float animOpen = 0f;
    private static float scrollY = 0f;
    private static float scrollTarget = 0f;
    private static ServerList cachedServerList = null;
    private static final List<ServerInfo> servers = new ArrayList<>();

    public static void reloadServers(MinecraftClient mc) {
        if (mc == null) return;
        try {
            cachedServerList = new ServerList(mc);
            cachedServerList.loadFile();
            servers.clear();
            for (int i = 0; i < cachedServerList.size(); i++) {
                servers.add(cachedServerList.get(i));
            }
        } catch (Throwable ignored) {}
    }

    public static void render(float dt, int fbW, int fbH, double mouseX, double mouseY) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || !(mc.currentScreen instanceof MultiplayerScreen)) return;
        if (!FluxConfigManager.get().masterEnabled) return;

        if (cachedServerList == null || servers.isEmpty()) {
            reloadServers(mc);
        }

        animOpen = smooth(animOpen, 1f, dt, 14f);
        scrollY = smooth(scrollY, scrollTarget, dt, 16f);

        // Coordinate space: full physical monitor framebuffer
        ox = 0;
        oy = 0;
        scale = 1f;
        animScale = 1f;
        animDY = 0f;
        gAlpha = clamp01(animOpen);

        float mx = (float) mouseX;
        float my = (float) mouseY;

        // 1. Pure obsidian starry backdrop
        fillRect(0, 0, fbW, fbH, 0f, new float[]{0.02f, 0.025f, 0.038f, 1.0f});

        float uiScale = Math.max(1.0f, Math.min(fbW / 1280f, fbH / 720f));
        float centerX = fbW / 2f;

        // 2. Header
        int logoTex = getTextureId(LOGO_TEXTURE);
        float logoSize = 48f * uiScale;
        float headerY = 20f * uiScale;
        if (logoTex != 0 && dl != null) {
            float lx = centerX - logoSize / 2f;
            dl.addImage((long) logoTex, lx, headerY, lx + logoSize, headerY + logoSize, 0f, 0f, 1f, 1f, col(WHITE));
        }

        float[] titleSz = textSize("MULTIPLAYER SERVERS", 8);
        text("MULTIPLAYER SERVERS", centerX - titleSz[0] / 2f, headerY + logoSize + 8f * uiScale, 8, WHITE);

        // 3. Server List Scroll View (Generous wide cyber-glass layout)
        float listW = Math.max(880f * uiScale, Math.min(1180f * uiScale, fbW * 0.70f));
        float listX = centerX - listW / 2f;
        float listY = headerY + logoSize + 46f * uiScale;
        float listH = fbH - listY - 84f * uiScale;

        pushClip(listX, listY, listW, listH);

        // Empty state when no servers exist
        if (servers.isEmpty()) {
            float emptyW = Math.min(560f, listW - 40f);
            float emptyH = 160f * uiScale;
            float emptyX = centerX - emptyW / 2f;
            float emptyY = listY + (listH - emptyH) / 2f;
            fillRect(emptyX, emptyY, emptyW, emptyH, 16f, new float[]{0.04f, 0.055f, 0.085f, 0.75f});
            strokeRect(emptyX, emptyY, emptyW, emptyH, 16f, 1f, withAlpha(WHITE, 0.18f));
            float[] t1Sz = textSize("NO SERVERS ADDED YET", 8);
            text("NO SERVERS ADDED YET", centerX - t1Sz[0] / 2f, emptyY + 44f * uiScale, 8, WHITE);
            float[] t2Sz = textSize("Click ADD SERVER or DIRECT CONNECT below to start playing", 2);
            text("Click ADD SERVER or DIRECT CONNECT below to start playing", centerX - t2Sz[0] / 2f, emptyY + 88f * uiScale, 2, WHITE);
        }

        float cardH = 84f * uiScale;
        float gap = 12f * uiScale;
        float totalH = servers.size() * (cardH + gap) - gap;
        float maxScroll = Math.max(0f, totalH - listH);
        scrollTarget = Math.max(0f, Math.min(maxScroll, scrollTarget));

        for (int i = 0; i < servers.size(); i++) {
            ServerInfo s = servers.get(i);
            float cardY = listY + i * (cardH + gap) - scrollY;

            if (cardY + cardH < listY || cardY > listY + listH) continue;

            boolean hov = mx >= listX && mx <= listX + listW && my >= cardY && my <= cardY + cardH;

            // Squircle server card
            cardShadow(listX, cardY, listW, cardH, 12f);
            float[] bg = hov ? new float[]{0.07f, 0.09f, 0.14f, 0.85f} : new float[]{0.045f, 0.06f, 0.09f, 0.70f};
            fillRect(listX, cardY, listW, cardH, 12f, bg);
            gradient(listX, cardY, listW, cardH, 12f, withAlpha(WHITE, hov ? 0.06f : 0.025f), CLEAR);
            strokeRect(listX, cardY, listW, cardH, 12f, 0.8f, withAlpha(WHITE, hov ? 0.35f : 0.16f));

            // Server Name & Address in Plus Jakarta Sans (Pure bright white)
            text(s.name != null ? s.name : "Minecraft Server", listX + 24f, cardY + 18f * uiScale, 6, WHITE);
            text(s.address != null ? s.address : "", listX + 24f, cardY + 46f * uiScale, 4, WHITE);

            // Server MOTD / description if available
            if (s.label != null) {
                String motd = s.label.getString();
                textEllipsis(motd, listX + 260f, cardY + 20f * uiScale, listW - 440f, 4, WHITE);
            }

            // Ping badge pill on right
            float pingBadgeW = 82f * uiScale;
            float pingBadgeH = 26f * uiScale;
            float pingBadgeX = listX + listW - pingBadgeW - 120f * uiScale;
            float pingBadgeY = cardY + (cardH - pingBadgeH) / 2f;
            long ping = s.ping;
            float[] dotColor = ping >= 0 && ping < 100 ? GREEN : (ping < 200 ? AMBER : RED);
            fillRect(pingBadgeX, pingBadgeY, pingBadgeW, pingBadgeH, pingBadgeH / 2f, new float[]{0.03f, 0.04f, 0.06f, 0.8f});
            strokeRect(pingBadgeX, pingBadgeY, pingBadgeW, pingBadgeH, pingBadgeH / 2f, 0.6f, withAlpha(WHITE, 0.14f));
            circleFilled(pingBadgeX + 12f * uiScale, pingBadgeY + pingBadgeH / 2f, 3.5f * uiScale, dotColor);
            String pingText = ping >= 0 ? (ping + "ms") : "…";
            text(pingText, pingBadgeX + 24f * uiScale, pingBadgeY + 5f * uiScale, 4, WHITE);

            // JOIN Button Pill on Right
            float joinW = 90f * uiScale;
            float joinH = 32f * uiScale;
            float joinX = listX + listW - joinW - 16f;
            float joinY = cardY + (cardH - joinH) / 2f;
            boolean hovJoin = mx >= joinX && mx <= joinX + joinW && my >= joinY && my <= joinY + joinH;
            control(joinX, joinY, joinW, joinH, joinH / 2f, hovJoin, hovJoin);
            textBox("JOIN", joinX, joinY, joinW, joinH, 6, hovJoin ? DARK_TEXT : WHITE, true, true);

            if (FluxVectorInput.clicked && (hovJoin || (hov && mx > listX + listW - 140f))) {
                FluxVectorInput.playClick();
                ConnectScreen.connect(mc.currentScreen, mc, ServerAddress.parse(s.address), s, false, null);
            }
        }

        popClip();

        // 4. Bottom Quick Action Bar (Long, prominent buttons like before)
        float barBtnW = 180f * uiScale;
        float barBtnH = 44f * uiScale;
        float bGap = 16f * uiScale;
        float totalBarW = barBtnW * 4f + bGap * 3f;
        float barStartX = centerX - totalBarW / 2f;
        float barY = fbH - barBtnH - 22f * uiScale;

        // Button 1: DIRECT CONNECT
        boolean hovDc = mx >= barStartX && mx <= barStartX + barBtnW && my >= barY && my <= barY + barBtnH;
        drawDockButton(barStartX, barY, barBtnW, barBtnH, "DIRECT CONNECT", hovDc);
        if (FluxVectorInput.clicked && hovDc) {
            FluxVectorInput.playClick();
            ServerInfo temp = new ServerInfo("Direct Server", "", ServerInfo.ServerType.OTHER);
            mc.setScreen(new DirectConnectScreen(mc.currentScreen, confirmed -> {
                if (confirmed) {
                    ConnectScreen.connect(mc.currentScreen, mc, ServerAddress.parse(temp.address), temp, false, null);
                } else {
                    mc.setScreen(mc.currentScreen);
                }
            }, temp));
        }

        // Button 2: ADD SERVER
        float b2X = barStartX + barBtnW + bGap;
        boolean hovAdd = mx >= b2X && mx <= b2X + barBtnW && my >= barY && my <= barY + barBtnH;
        drawDockButton(b2X, barY, barBtnW, barBtnH, "ADD SERVER", hovAdd);
        if (FluxVectorInput.clicked && hovAdd) {
            FluxVectorInput.playClick();
            ServerInfo newServer = new ServerInfo("Minecraft Server", "", ServerInfo.ServerType.OTHER);
            mc.setScreen(new AddServerScreen(mc.currentScreen, net.minecraft.text.Text.literal("Add Server"), confirmed -> {
                if (confirmed && cachedServerList != null) {
                    cachedServerList.add(newServer, false);
                    cachedServerList.saveFile();
                    reloadServers(mc);
                }
                mc.setScreen(new MultiplayerScreen(new TitleScreen()));
            }, newServer));
        }

        // Button 3: REFRESH
        float b3X = b2X + barBtnW + bGap;
        boolean hovRef = mx >= b3X && mx <= b3X + barBtnW && my >= barY && my <= barY + barBtnH;
        drawDockButton(b3X, barY, barBtnW, barBtnH, "REFRESH", hovRef);
        if (FluxVectorInput.clicked && hovRef) {
            FluxVectorInput.playClick();
            reloadServers(mc);
        }

        // Button 4: BACK
        float b4X = b3X + barBtnW + bGap;
        boolean hovBack = mx >= b4X && mx <= b4X + barBtnW && my >= barY && my <= barY + barBtnH;
        drawDockButton(b4X, barY, barBtnW, barBtnH, "BACK", hovBack);
        if (FluxVectorInput.clicked && hovBack) {
            FluxVectorInput.playClick();
            mc.setScreen(new TitleScreen());
        }
    }

    public static void onScroll(double dy) {
        scrollTarget -= (float) (dy * 36.0);
    }

    private static void drawDockButton(float x, float y, float w, float h, String label, boolean hover) {
        float r = h / 2f;
        fillRect(x - 2f, y + 2f, w + 4f, h + 4f, r + 2f, new float[]{0.01f, 0.02f, 0.04f, 0.28f});
        float[] bg = hover ? WHITE : new float[]{0.05f, 0.07f, 0.11f, 0.85f};
        float[] border = hover ? WHITE : withAlpha(WHITE, 0.22f);
        float[] textCol = hover ? DARK_TEXT : WHITE;
        fillRect(x, y, w, h, r, bg);
        strokeRect(x, y, w, h, r, 1f, border);
        textBox(label, x, y, w, h, 6, textCol, true, true);
    }

    private static int getTextureId(Identifier id) {
        if (id == null) return 0;
        try {
            TextureManager tm = MinecraftClient.getInstance().getTextureManager();
            AbstractTexture tex = tm.getTexture(id);
            if (tex == null) {
                tm.registerTexture(id);
                tex = tm.getTexture(id);
            }
            if (tex != null && tex.getGlTexture() instanceof GlTexture glTex) {
                return glTex.getGlId();
            }
        } catch (Throwable ignored) {}
        return 0;
    }
}
