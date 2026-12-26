package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.worldhost.MoonWorldHostManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.world.GameMode;
import org.lwjgl.glfw.GLFW;

import java.util.List;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Larger, centered, two-column Moon Client vector dashboard for Local Multiplayer (World Host).
 * Includes live one-time Session ID, invite message copy, direct address copy,
 * max player stepper, game mode selector, allow cheats & auto-accept toggles,
 * pending request Accept/Reject queue, and connected players list with Kick.
 */
public final class FluxVectorWorldHost {
    private FluxVectorWorldHost() {}

    private static boolean open = false;
    private static int activeTab = 0; // 0 = Host World, 1 = Join World
    private static float openAnim = 0f;
    private static String copiedTag = "";
    private static long copiedUntilMs = 0L;
    private static String joinBuffer = "";
    private static boolean joinFocused = false;

    public static boolean isOpen() { return open; }

    public static boolean isJoinInputFocused() { return open && activeTab == 1 && joinFocused; }

    public static boolean handleKey(int keyCode) {
        if (!open) return false;
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (joinFocused && activeTab == 1) {
                joinFocused = false;
            } else {
                close();
            }
            FluxVectorInput.playClick();
            return true;
        }
        if (activeTab != 1 || !joinFocused) return false;

        MinecraftClient mc = MinecraftClient.getInstance();
        long win = (mc != null && mc.getWindow() != null) ? mc.getWindow().getHandle() : 0L;
        boolean ctrl = win != 0L && (
                GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                        || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS);

        if (ctrl && keyCode == GLFW.GLFW_KEY_V) {
            pasteFromClipboard();
            return true;
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            joinBuffer = "";
            FluxVectorInput.playClick();
            return true;
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_A) {
            // Quick clear on Ctrl+A + Backspace/type isn't stateful, keep buffer selectable-ready
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            if (!joinBuffer.isEmpty()) {
                joinBuffer = joinBuffer.substring(0, joinBuffer.length() - 1);
                FluxVectorInput.playClick();
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            MoonWorldHostManager.JoinState jst = MoonWorldHostManager.getJoinState();
            if (jst != MoonWorldHostManager.JoinState.SENDING && jst != MoonWorldHostManager.JoinState.WAITING) {
                MoonWorldHostManager.sendJoinRequest(joinBuffer.trim());
                FluxVectorInput.playClick();
            }
            return true;
        }
        return true;
    }

    public static void handleChar(int cp) {
        if (!open || activeTab != 1 || !joinFocused) return;
        if (cp >= 32 && cp != 127 && joinBuffer.length() < 128) {
            joinBuffer += new String(Character.toChars(cp));
        }
    }

    private static void pasteFromClipboard() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.keyboard == null) return;
        String clip = mc.keyboard.getClipboard();
        if (clip == null || clip.isEmpty()) return;
        String clean = clip.replaceAll("[\\r\\n\\t]+", "").trim();
        if (clean.length() > 128) clean = clean.substring(0, 128);
        if (!clean.isEmpty()) {
            joinBuffer = clean;
            FluxVectorInput.playClick();
        }
    }

    public static void toggle() {
        open = !open;
        if (open) {
            openAnim = 0f;
            copiedTag = "";
            joinFocused = (activeTab == 1);
            FluxVectorInput.playOpen();
        } else {
            joinFocused = false;
            FluxVectorInput.playClick();
        }
    }

    public static void close() {
        open = false;
        joinFocused = false;
    }

    public static void renderTriggerPill(float x, float y, float h, float mx, float my, float dt, float uiScale, boolean inGame) {
        boolean hosting = MoonWorldHostManager.isHosting();
        int reqCount = MoonWorldHostManager.getPendingRequests().size();
        int pCount = MoonWorldHostManager.getConnectedPlayers().size();
        String label;
        if (hosting && reqCount > 0) {
            label = "World Host  |  " + reqCount + " Waiting";
        } else if (hosting) {
            label = "Hosting Live  |  " + pCount + "/" + MoonWorldHostManager.getMaxPlayers();
        } else {
            label = inGame ? "World Host" : "Local Multiplayer";
        }

        float pillH = Math.max(h, 36f * uiScale);
        float[] lsz = textSize(label, 4);
        float w = Math.max(138f * uiScale, lsz[0] + 42f * uiScale);
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + pillH;

        drawGlassSurface(x, y, w, pillH, RADIUS_BUTTON + 2f, hov ? 1f : 0f, (hov && FluxVectorInput.down) ? 1f : 0f);
        if (hosting) {
            float[] borderCol = reqCount > 0
                    ? new float[]{1.0f, 0.72f, 0.18f, hov ? 0.80f : 0.48f}
                    : new float[]{0.15f, 0.88f, 0.52f, hov ? 0.72f : 0.42f};
            strokeRect(x, y, w, pillH, RADIUS_BUTTON + 2f, 1.25f, borderCol);
        }

        float dotX = x + 15f * uiScale;
        float dotY = y + pillH * 0.5f;
        float[] dotCol = (hosting && reqCount > 0)
                ? new float[]{1.0f, 0.72f, 0.18f, 1.0f}
                : (hosting ? new float[]{0.15f, 0.88f, 0.52f, 1.0f} : new float[]{0.76f, 0.80f, 0.88f, 0.90f});
        circleFilled(dotX, dotY, 3.6f * uiScale, dotCol);
        text(label, x + 26f * uiScale, y + (pillH - lsz[1]) * 0.5f, 4, hov ? WHITE : COLOR_TEXT_PRIMARY);

        if (FluxVectorInput.clicked && hov) {
            toggle();
        }
    }

    public static void renderModal(float dt, int fbW, int fbH, float mx, float my, float uiScale) {
        if (!open) return;

        // Isolate modal transform so it is always dead-center regardless of parent menu open animation
        float savedPivotX = animPivotX;
        float savedPivotY = animPivotY;
        float savedScale = animScale;
        float savedDY = animDY;
        float savedAlpha = gAlpha;

        animPivotX = fbW * 0.5f;
        animPivotY = fbH * 0.5f;
        animScale = 1f;
        animDY = 0f;
        gAlpha = 1f;

        try {
            openAnim = FluxMenuMotion.stepValue(openAnim, 1f, dt, 18f);
            float eased = easeOutCubic(clamp01(openAnim));

            // Full-screen dim backdrop
            fillRect(0, 0, fbW, fbH, 0f, new float[]{0.008f, 0.010f, 0.015f, 0.68f * eased});

            float mw = Math.min(fbW - 44f, 700f * uiScale);
            float mh = Math.min(fbH - 44f, 500f * uiScale);
            float x = (fbW - mw) * 0.5f;
            float y = (fbH - mh) * 0.5f;

            animScale = 0.96f + 0.04f * eased;
            animDY = (1f - eased) * 12f * uiScale;
            gAlpha = clamp01(0.30f + 0.70f * eased);

            fillRect(x, y, mw, mh, 16f * uiScale, new float[]{0.055f, 0.060f, 0.075f, 0.97f});
            strokeRect(x, y, mw, mh, 16f * uiScale, 1.3f, withAlpha(WHITE, 0.16f));

            float pad = 22f * uiScale;
            boolean hosting = MoonWorldHostManager.isHosting();

            // Header
            text("Local Multiplayer", x + pad, y + pad, 7, COLOR_TEXT_PRIMARY);
            float[] titleSz = textSize("Local Multiplayer", 7);

            // Live/Offline pill badge next to title
            String badge = hosting ? "LIVE" : "OFFLINE";
            float badgeW = 58f * uiScale;
            float badgeH = 20f * uiScale;
            float badgeX = x + pad + titleSz[0] + 12f * uiScale;
            float badgeY = y + pad + 3f * uiScale;
            float[] bBg = hosting ? new float[]{0.12f, 0.85f, 0.48f, 0.18f} : new float[]{1f, 1f, 1f, 0.07f};
            float[] bBd = hosting ? new float[]{0.15f, 0.88f, 0.52f, 0.50f} : withAlpha(WHITE, 0.14f);
            float[] bTx = hosting ? new float[]{0.45f, 0.96f, 0.70f, 1f} : COLOR_TEXT_MUTED;
            fillRect(badgeX, badgeY, badgeW, badgeH, 10f * uiScale, bBg);
            strokeRect(badgeX, badgeY, badgeW, badgeH, 10f * uiScale, 1f, bBd);
            textBox(badge, badgeX, badgeY, badgeW, badgeH, 2, bTx, true, true);

            text("Host or join worlds over the internet  |  Built-in relay, no port forwarding", x + pad, y + pad + 26f * uiScale, 3, COLOR_TEXT_MUTED);

            // Close button
            float closeSz = 30f * uiScale;
            float cx = x + mw - pad - closeSz;
            float cy = y + pad;
            boolean closeHov = mx >= cx && mx <= cx + closeSz && my >= cy && my <= cy + closeSz;
            fillRect(cx, cy, closeSz, closeSz, 8f * uiScale, new float[]{1f, 1f, 1f, closeHov ? 0.14f : 0.06f});
            strokeRect(cx, cy, closeSz, closeSz, 8f * uiScale, 1f, withAlpha(WHITE, closeHov ? 0.28f : 0.12f));
            textBox("X", cx, cy, closeSz, closeSz, 4, closeHov ? WHITE : COLOR_TEXT_SECONDARY, true, true);
            if (FluxVectorInput.clicked && closeHov) {
                close();
                return;
            }

            // Segmented Tabs
            float tabY = y + pad + 52f * uiScale;
            float tabH = 34f * uiScale;
            float tabW = (mw - pad * 2f - 10f * uiScale) * 0.5f;
            int reqCnt = MoonWorldHostManager.getPendingRequests().size();
            String hostTabLabel = reqCnt > 0 ? "Host World (" + reqCnt + ")" : "Host World";
            renderTab(x + pad, tabY, tabW, tabH, hostTabLabel, activeTab == 0, mx, my, uiScale, () -> { activeTab = 0; joinFocused = false; });
            renderTab(x + pad + tabW + 10f * uiScale, tabY, tabW, tabH, "Join World", activeTab == 1, mx, my, uiScale, () -> { activeTab = 1; joinFocused = true; });

            float bodyX = x + pad;
            float bodyY = tabY + tabH + 16f * uiScale;
            float bodyW = mw - pad * 2f;
            float bodyH = (y + mh - pad) - bodyY;

            if (activeTab == 0) {
                renderHostTab(bodyX, bodyY, bodyW, bodyH, mx, my, uiScale);
            } else {
                renderJoinTab(bodyX, bodyY, bodyW, bodyH, mx, my, uiScale);
            }
        } finally {
            animPivotX = savedPivotX;
            animPivotY = savedPivotY;
            animScale = savedScale;
            animDY = savedDY;
            gAlpha = savedAlpha;
        }
    }

    private static void renderTab(float x, float y, float w, float h, String label, boolean active,
                                  float mx, float my, float uiScale, Runnable onClick) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        float[] bg = active
                ? new float[]{0.93f, 0.94f, 0.96f, 0.96f}
                : new float[]{1f, 1f, 1f, hov ? 0.09f : 0.04f};
        fillRect(x, y, w, h, 9f * uiScale, bg);
        strokeRect(x, y, w, h, 9f * uiScale, 1f, withAlpha(WHITE, active ? 0f : (hov ? 0.24f : 0.10f)));
        textBox(label, x, y, w, h, 4, active ? COLOR_TEXT_DARK : (hov ? WHITE : COLOR_TEXT_SECONDARY), true, true);
        if (FluxVectorInput.clicked && hov) {
            FluxVectorInput.playClick();
            onClick.run();
        }
    }

    private static void renderHostTab(float x, float y, float w, float h, float mx, float my, float uiScale) {
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean inSingleplayer = mc != null && mc.getServer() != null;
        MoonWorldHostManager.HostState st = MoonWorldHostManager.getHostState();

        if (st == MoonWorldHostManager.HostState.HOSTING || st == MoonWorldHostManager.HostState.STARTING) {
            float gap = 14f * uiScale;
            float leftW = (w - gap) * 0.54f;
            float rightW = w - gap - leftW;
            float rightX = x + leftW + gap;
            float stopH = 38f * uiScale;
            float topAreaH = h - stopH - 12f * uiScale;

            // ---- LEFT COLUMN: Session ID + Host Controls ----
            float idCardH = 114f * uiScale;
            fillRect(x, y, leftW, idCardH, 11f * uiScale, new float[]{0.08f, 0.095f, 0.12f, 0.96f});
            strokeRect(x, y, leftW, idCardH, 11f * uiScale, 1.2f, new float[]{0.15f, 0.88f, 0.52f, 0.40f});

            String sid = MoonWorldHostManager.getSessionId();
            String disp = (sid == null || sid.isBlank()) ? "Connecting relay..." : sid;
            text("ONE-TIME SESSION ID", x + 14f * uiScale, y + 12f * uiScale, 2, new float[]{0.45f, 0.95f, 0.70f, 1f});
            text(disp, x + 14f * uiScale, y + 29f * uiScale, 8, WHITE);

            float btnRowY = y + 66f * uiScale;
            float btnH = 28f * uiScale;
            float bGap = 7f * uiScale;
            float bw = (leftW - 28f * uiScale - bGap * 2f) / 3f;

            boolean copiedId = System.currentTimeMillis() < copiedUntilMs && "id".equals(copiedTag);
            boolean copiedMsg = System.currentTimeMillis() < copiedUntilMs && "msg".equals(copiedTag);
            if (sid != null && !sid.isBlank()) {
                if (actionBtn(x + 14f * uiScale, btnRowY, bw, btnH, copiedId ? "Copied!" : "Copy ID", true, mx, my, uiScale)) {
                    if (mc != null && mc.keyboard != null) mc.keyboard.setClipboard(sid);
                    copiedTag = "id";
                    copiedUntilMs = System.currentTimeMillis() + 1800L;
                }
                if (actionBtn(x + 14f * uiScale + bw + bGap, btnRowY, bw, btnH, copiedMsg ? "Copied!" : "Invite", false, mx, my, uiScale)) {
                    String invite = "Join my Moon World! Session ID: " + sid;
                    if (mc != null && mc.keyboard != null) mc.keyboard.setClipboard(invite);
                    copiedTag = "msg";
                    copiedUntilMs = System.currentTimeMillis() + 1800L;
                }
                if (actionBtn(x + 14f * uiScale + (bw + bGap) * 2f, btnRowY, bw, btnH, "Reset ID", false, mx, my, uiScale)) {
                    MoonWorldHostManager.rotateSessionId();
                }
            }

            // Host Controls Card
            float ctrlY = y + idCardH + 12f * uiScale;
            float ctrlH = topAreaH - idCardH - 12f * uiScale;
            fillRect(x, ctrlY, leftW, ctrlH, 11f * uiScale, new float[]{1f, 1f, 1f, 0.035f});
            strokeRect(x, ctrlY, leftW, ctrlH, 11f * uiScale, 1f, withAlpha(WHITE, 0.10f));
            text("HOST CONTROLS", x + 14f * uiScale, ctrlY + 12f * uiScale, 2, COLOR_TEXT_MUTED);

            float rowY = ctrlY + 34f * uiScale;
            float rowH = 30f * uiScale;

            // Row 1: Max Players Stepper (2 - 8)
            text("Max Players", x + 14f * uiScale, rowY + 7f * uiScale, 4, COLOR_TEXT_PRIMARY);
            float stepW = 28f * uiScale;
            float valW = 34f * uiScale;
            float plusX = x + leftW - 14f * uiScale - stepW;
            float valX = plusX - valW - 4f * uiScale;
            float minusX = valX - stepW - 4f * uiScale;
            if (actionBtn(minusX, rowY, stepW, rowH - 4f * uiScale, "-", false, mx, my, uiScale)) {
                MoonWorldHostManager.setMaxPlayers(MoonWorldHostManager.getMaxPlayers() - 1);
            }
            textBox(String.valueOf(MoonWorldHostManager.getMaxPlayers()), valX, rowY, valW, rowH - 4f * uiScale, 4, WHITE, true, true);
            if (actionBtn(plusX, rowY, stepW, rowH - 4f * uiScale, "+", false, mx, my, uiScale)) {
                MoonWorldHostManager.setMaxPlayers(MoonWorldHostManager.getMaxPlayers() + 1);
            }

            // Row 2: Default Game Mode pills
            rowY += rowH + 6f * uiScale;
            text("Mode", x + 14f * uiScale, rowY + 7f * uiScale, 4, COLOR_TEXT_PRIMARY);
            GameMode curGm = MoonWorldHostManager.getDefaultGameMode();
            float gmW = 58f * uiScale;
            float gmGap = 4f * uiScale;
            float gmStart = x + leftW - 14f * uiScale - (gmW * 3f + gmGap * 2f);
            if (actionBtn(gmStart, rowY, gmW, rowH - 4f * uiScale, "Surv", curGm == GameMode.SURVIVAL, mx, my, uiScale)) {
                MoonWorldHostManager.setDefaultGameMode(GameMode.SURVIVAL);
            }
            if (actionBtn(gmStart + gmW + gmGap, rowY, gmW, rowH - 4f * uiScale, "Creat", curGm == GameMode.CREATIVE, mx, my, uiScale)) {
                MoonWorldHostManager.setDefaultGameMode(GameMode.CREATIVE);
            }
            if (actionBtn(gmStart + (gmW + gmGap) * 2f, rowY, gmW, rowH - 4f * uiScale, "Adv", curGm == GameMode.ADVENTURE, mx, my, uiScale)) {
                MoonWorldHostManager.setDefaultGameMode(GameMode.ADVENTURE);
            }

            // Row 3: Allow Cheats toggle
            rowY += rowH + 6f * uiScale;
            text("Allow Cheats", x + 14f * uiScale, rowY + 7f * uiScale, 4, COLOR_TEXT_PRIMARY);
            boolean cheats = MoonWorldHostManager.isAllowCheats();
            if (actionBtn(x + leftW - 14f * uiScale - 66f * uiScale, rowY, 66f * uiScale, rowH - 4f * uiScale, cheats ? "ON" : "OFF", cheats, mx, my, uiScale)) {
                MoonWorldHostManager.setAllowCheats(!cheats);
            }

            // Row 4: Auto-Accept toggle
            rowY += rowH + 6f * uiScale;
            text("Auto-Accept", x + 14f * uiScale, rowY + 7f * uiScale, 4, COLOR_TEXT_PRIMARY);
            boolean autoAcc = MoonWorldHostManager.isAutoAccept();
            if (actionBtn(x + leftW - 14f * uiScale - 66f * uiScale, rowY, 66f * uiScale, rowH - 4f * uiScale, autoAcc ? "ON" : "OFF", autoAcc, mx, my, uiScale)) {
                MoonWorldHostManager.setAutoAccept(!autoAcc);
            }

            // ---- RIGHT COLUMN: Pending Requests + Connected Players ----
            float reqCardH = (topAreaH - 12f * uiScale) * 0.52f;
            fillRect(rightX, y, rightW, reqCardH, 11f * uiScale, new float[]{1f, 1f, 1f, 0.035f});
            strokeRect(rightX, y, rightW, reqCardH, 11f * uiScale, 1f, withAlpha(WHITE, 0.10f));
            List<MoonWorldHostManager.JoinRequestItem> reqs = MoonWorldHostManager.getPendingRequests();
            text("PENDING REQUESTS (" + reqs.size() + ")", rightX + 14f * uiScale, y + 12f * uiScale, 2, COLOR_TEXT_MUTED);

            float ry = y + 32f * uiScale;
            if (reqs.isEmpty()) {
                textBox("Waiting for friends...", rightX + 10f * uiScale, ry, rightW - 20f * uiScale, reqCardH - 42f * uiScale, 3, COLOR_TEXT_MUTED, true, true);
            } else {
                for (MoonWorldHostManager.JoinRequestItem item : reqs) {
                    if (ry + 36f * uiScale > y + reqCardH - 8f * uiScale) break;
                    fillRect(rightX + 10f * uiScale, ry, rightW - 20f * uiScale, 34f * uiScale, 8f * uiScale, new float[]{1f, 0.72f, 0.18f, 0.10f});
                    strokeRect(rightX + 10f * uiScale, ry, rightW - 20f * uiScale, 34f * uiScale, 8f * uiScale, 1f, new float[]{1f, 0.72f, 0.18f, 0.35f});
                    text(item.username, rightX + 20f * uiScale, ry + 10f * uiScale, 4, WHITE);

                    float bw2 = 58f * uiScale;
                    float bh2 = 22f * uiScale;
                    float rejX = rightX + rightW - 16f * uiScale - bw2;
                    float accX = rejX - 5f * uiScale - bw2;
                    if (actionBtn(accX, ry + 6f * uiScale, bw2, bh2, "Accept", true, mx, my, uiScale)) {
                        MoonWorldHostManager.decideRequest(item.id, true);
                    }
                    if (actionBtn(rejX, ry + 6f * uiScale, bw2, bh2, "Reject", false, mx, my, uiScale)) {
                        MoonWorldHostManager.decideRequest(item.id, false);
                    }
                    ry += 40f * uiScale;
                }
            }

            // Connected Players Card
            float plY = y + reqCardH + 12f * uiScale;
            float plH = topAreaH - reqCardH - 12f * uiScale;
            fillRect(rightX, plY, rightW, plH, 11f * uiScale, new float[]{1f, 1f, 1f, 0.035f});
            strokeRect(rightX, plY, rightW, plH, 11f * uiScale, 1f, withAlpha(WHITE, 0.10f));
            List<String> players = MoonWorldHostManager.getConnectedPlayers();
            String hostName = (mc != null && mc.getSession() != null) ? mc.getSession().getUsername() : "";
            text("PLAYERS (" + players.size() + " / " + MoonWorldHostManager.getMaxPlayers() + ")", rightX + 14f * uiScale, plY + 12f * uiScale, 2, COLOR_TEXT_MUTED);

            float py = plY + 32f * uiScale;
            for (String pName : players) {
                if (py + 30f * uiScale > plY + plH - 6f * uiScale) break;
                boolean isHost = pName.equalsIgnoreCase(hostName);
                fillRect(rightX + 10f * uiScale, py, rightW - 20f * uiScale, 28f * uiScale, 7f * uiScale, new float[]{1f, 1f, 1f, 0.045f});
                text(pName, rightX + 20f * uiScale, py + 7f * uiScale, 4, WHITE);
                if (isHost) {
                    text("HOST", rightX + rightW - 52f * uiScale, py + 8f * uiScale, 2, new float[]{0.45f, 0.95f, 0.70f, 0.95f});
                } else {
                    if (actionBtn(rightX + rightW - 68f * uiScale, py + 4f * uiScale, 52f * uiScale, 20f * uiScale, "Kick", false, mx, my, uiScale)) {
                        MoonWorldHostManager.kickPlayer(pName);
                    }
                }
                py += 33f * uiScale;
            }

            // Bottom Action Bar: Stop Hosting + Copy Direct Address
            float stopY = y + h - stopH;
            float addrBtnW = 190f * uiScale;
            float stopW = w - addrBtnW - 10f * uiScale;
            boolean stopHov = mx >= x && mx <= x + stopW && my >= stopY && my <= stopY + stopH;
            fillRect(x, stopY, stopW, stopH, 9f * uiScale, new float[]{0.88f, 0.25f, 0.28f, stopHov ? 0.30f : 0.18f});
            strokeRect(x, stopY, stopW, stopH, 9f * uiScale, 1f, new float[]{0.95f, 0.38f, 0.40f, stopHov ? 0.70f : 0.38f});
            textBox("Stop Hosting", x, stopY, stopW, stopH, 4, new float[]{1f, 0.76f, 0.78f, 1f}, true, true);
            if (FluxVectorInput.clicked && stopHov) {
                MoonWorldHostManager.stopHosting();
            }

            boolean copiedAddr = System.currentTimeMillis() < copiedUntilMs && "addr".equals(copiedTag);
            String pub = MoonWorldHostManager.getPublicAddress();
            if (actionBtn(x + stopW + 10f * uiScale, stopY, addrBtnW, stopH, copiedAddr ? "Address Copied!" : "Copy Direct Address", false, mx, my, uiScale)) {
                if (pub != null && !pub.isBlank() && mc != null && mc.keyboard != null) {
                    mc.keyboard.setClipboard(pub);
                    copiedTag = "addr";
                    copiedUntilMs = System.currentTimeMillis() + 1800L;
                }
            }
            return;
        }

        // Not hosting yet
        if (inSingleplayer) {
            fillRect(x, y, w, 90f * uiScale, 11f * uiScale, new float[]{1f, 1f, 1f, 0.04f});
            strokeRect(x, y, w, 90f * uiScale, 11f * uiScale, 1f, withAlpha(WHITE, 0.10f));
            text("Host Current Singleplayer World", x + 16f * uiScale, y + 18f * uiScale, 5, WHITE);
            text("Creates a private one-time Session ID over the built-in e4mc relay.", x + 16f * uiScale, y + 44f * uiScale, 3, COLOR_TEXT_MUTED);
            text("Friends cannot join until you click Accept.", x + 16f * uiScale, y + 62f * uiScale, 3, COLOR_TEXT_MUTED);
            if (actionBtn(x, y + 106f * uiScale, w, 44f * uiScale, "Start Hosting Current World", true, mx, my, uiScale)) {
                MoonWorldHostManager.startHostingCurrentWorld();
            }
        } else {
            text("PICK A SINGLEPLAYER WORLD TO HOST", x, y, 2, COLOR_TEXT_MUTED);
            List<String> worlds = MoonWorldHostManager.listLocalWorlds();
            float wy = y + 20f * uiScale;
            float maxY = y + h - 28f * uiScale;
            if (worlds.isEmpty()) {
                fillRect(x, wy, w, 60f * uiScale, 10f * uiScale, new float[]{1f, 1f, 1f, 0.03f});
                textBox("No singleplayer worlds found yet.", x, wy, w, 60f * uiScale, 4, COLOR_TEXT_MUTED, true, true);
            } else {
                for (String world : worlds) {
                    if (wy + 44f * uiScale > maxY) break;
                    boolean hov = mx >= x && mx <= x + w && my >= wy && my <= wy + 38f * uiScale;
                    fillRect(x, wy, w, 38f * uiScale, 9f * uiScale, new float[]{1f, 1f, 1f, hov ? 0.09f : 0.04f});
                    strokeRect(x, wy, w, 38f * uiScale, 9f * uiScale, 1f, withAlpha(WHITE, hov ? 0.24f : 0.10f));
                    text(world, x + 14f * uiScale, wy + 12f * uiScale, 4, WHITE);
                    text("Host ->", x + w - 62f * uiScale, wy + 12f * uiScale, 3, hov ? WHITE : COLOR_TEXT_MUTED);
                    if (FluxVectorInput.clicked && hov) {
                        FluxVectorInput.playClick();
                        close();
                        MoonWorldHostManager.hostWorldFromMenu(world);
                        return;
                    }
                    wy += 44f * uiScale;
                }
            }
        }

        String err = MoonWorldHostManager.getStatusText();
        if (err != null && !err.isBlank()) {
            text(err, x, y + h - 18f * uiScale, 3, new float[]{0.96f, 0.45f, 0.45f, 1f});
        }
    }

    private static void renderJoinTab(float x, float y, float w, float h, float mx, float my, float uiScale) {
        text("ENTER SESSION ID OR DIRECT ADDRESS", x, y, 2, COLOR_TEXT_MUTED);

        float inputY = y + 22f * uiScale;
        float inputH = 42f * uiScale;
        float pasteW = 64f * uiScale;
        float pasteH = 26f * uiScale;
        float pasteX = x + w - pasteW - 8f * uiScale;
        float pasteY = inputY + (inputH - pasteH) * 0.5f;
        boolean inputHov = mx >= x && mx <= x + w && my >= inputY && my <= inputY + inputH;
        boolean pasteHov = mx >= pasteX && mx <= pasteX + pasteW && my >= pasteY && my <= pasteY + pasteH;

        if (FluxVectorInput.clicked) {
            if (pasteHov) {
                joinFocused = true;
                pasteFromClipboard();
            } else {
                joinFocused = inputHov;
            }
        }

        fillRect(x, inputY, w, inputH, 10f * uiScale, new float[]{0.03f, 0.033f, 0.042f, 0.96f});
        strokeRect(x, inputY, w, inputH, 10f * uiScale, joinFocused ? 1.5f : 1.15f,
                withAlpha(WHITE, joinFocused ? 0.55f : (inputHov ? 0.30f : 0.18f)));

        boolean showCaret = joinFocused && ((System.currentTimeMillis() / 500L) % 2L == 0L);
        float textX = x + 14f * uiScale;
        float textMaxW = w - pasteW - 34f * uiScale;
        boolean empty = joinBuffer.isEmpty();
        String shown = empty ? "MOON-XXXXXX  or  abc.e4mc.link" : joinBuffer;
        float[] col = empty ? COLOR_TEXT_MUTED : WHITE;
        float[] sz = textSize(shown, 4);
        float ty = inputY + (inputH - sz[1]) * 0.5f;

        pushClip(textX, inputY + 2f, textMaxW, inputH - 4f);
        text(shown, textX, ty, 4, col);
        if (showCaret) {
            float cx = empty ? textX : (textX + textSize(joinBuffer, 4)[0] + 1.5f);
            float cy = inputY + 11f * uiScale;
            fillRect(cx, cy, 1.8f, inputH - 22f * uiScale, 0.9f, WHITE);
        }
        popClip();

        // Inline Paste button
        fillRect(pasteX, pasteY, pasteW, pasteH, 7f * uiScale, new float[]{1f, 1f, 1f, pasteHov ? 0.16f : 0.08f});
        strokeRect(pasteX, pasteY, pasteW, pasteH, 7f * uiScale, 1f, withAlpha(WHITE, pasteHov ? 0.32f : 0.14f));
        textBox("Paste", pasteX, pasteY, pasteW, pasteH, 3, pasteHov ? WHITE : COLOR_TEXT_SECONDARY, true, true);

        float btnY = inputY + inputH + 16f * uiScale;
        MoonWorldHostManager.JoinState jst = MoonWorldHostManager.getJoinState();
        boolean waiting = jst == MoonWorldHostManager.JoinState.SENDING || jst == MoonWorldHostManager.JoinState.WAITING;

        if (!waiting) {
            if (actionBtn(x, btnY, w, 44f * uiScale, "Send Join Request", true, mx, my, uiScale)) {
                MoonWorldHostManager.sendJoinRequest(joinBuffer.trim());
            }
        } else {
            if (actionBtn(x, btnY, w, 44f * uiScale, "Cancel Request", false, mx, my, uiScale)) {
                MoonWorldHostManager.cancelJoin();
            }
        }

        String msg = MoonWorldHostManager.getJoinStatusText();
        if (msg != null && !msg.isBlank()) {
            float[] msgCol = switch (jst) {
                case ACCEPTED -> new float[]{0.25f, 0.90f, 0.55f, 1f};
                case REJECTED, ERROR -> new float[]{0.96f, 0.44f, 0.46f, 1f};
                default -> COLOR_TEXT_SECONDARY;
            };
            text(msg, x, btnY + 58f * uiScale, 4, msgCol);
        }

        text("One-time Session IDs reset automatically after the host accepts you.", x, y + h - 36f * uiScale, 3, COLOR_TEXT_MUTED);
        text("Direct .e4mc.link or ip:port addresses also connect immediately.", x, y + h - 18f * uiScale, 3, COLOR_TEXT_MUTED);
    }

    private static boolean actionBtn(float x, float y, float w, float h, String label, boolean primary,
                                     float mx, float my, float uiScale) {
        boolean hov = mx >= x && mx <= x + w && my >= y && my <= y + h;
        float[] bg = primary
                ? new float[]{0.93f, 0.94f, 0.96f, hov ? 1.0f : 0.92f}
                : new float[]{1f, 1f, 1f, hov ? 0.13f : 0.06f};
        fillRect(x, y, w, h, 8f * uiScale, bg);
        if (!primary) {
            strokeRect(x, y, w, h, 8f * uiScale, 1f, withAlpha(WHITE, hov ? 0.30f : 0.14f));
        }
        textBox(label, x, y, w, h, 3, primary ? COLOR_TEXT_DARK : (hov ? WHITE : COLOR_TEXT_PRIMARY), true, true);
        if (FluxVectorInput.clicked && hov) {
            FluxVectorInput.playClick();
            return true;
        }
        return false;
    }
}
