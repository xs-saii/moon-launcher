package com.fluxlauncher.mod.vector;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.feature.FluxToastManager;
import com.fluxlauncher.mod.keybinds.FluxKeyBinds;
import com.fluxlauncher.mod.music.FluxMusicManager;
import com.fluxlauncher.mod.music.FluxMusicTrack;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFW;

import java.awt.Toolkit;
import java.awt.event.KeyEvent;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static com.fluxlauncher.mod.vector.FluxVectorGlass.*;
import static com.fluxlauncher.mod.vector.FluxVectorLib.*;

/**
 * Unified Moon Client Dynamic Island Notch.
 * Compact pill shows live time (or track title + animated waveform bars while playing)
 * and a right-side blinking amber dot. Press N (FluxKeyBinds.notchKey) to open & keep
 * the cursor unlocked for Music (real vector glyphs), Timer presets, and Alerts.
 */
public final class FluxVectorNotch {
    private FluxVectorNotch() {}

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("h:mm a");
    private static final float[] NOTCH_BLACK = new float[]{0.025f, 0.027f, 0.035f, 0.94f};
    private static final float[] AMBER_DOT = new float[]{1.0f, 0.62f, 0.08f, 1.0f};
    private static final float[] RED_ALERT = new float[]{0.96f, 0.32f, 0.34f, 1.0f};

    private static boolean manualExpanded = false;
    private static boolean cursorUnlockedByNotch = false;
    private static int activeTab = 0; // 0 = Music, 1 = Timer, 2 = Alerts
    private static float animExpand = 0f;
    private static float animW = 94f;
    private static float animH = 20f;
    private static boolean prevMouseDown = false;
    private static final float[] smoothBars = new float[4];

    private static boolean timerRunning = false;
    private static long timerEndMs = 0L;
    private static long timerRemainingMs = 0L;

    private static float lastHealth = -1f;
    private static Boolean lastCapsLock = null;
    private static String alertTitle = null;
    private static String alertDetail = null;
    private static float[] alertAccent = WHITE;
    private static long alertUntilMs = 0L;

    public static boolean isExpanded() {
        return manualExpanded;
    }

    public static void toggleExpanded(MinecraftClient mc) {
        manualExpanded = !manualExpanded;
        if (mc != null && mc.mouse != null && mc.getWindow() != null) {
            if (manualExpanded) {
                mc.mouse.unlockCursor();
                GLFW.glfwSetInputMode(mc.getWindow().getHandle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
                cursorUnlockedByNotch = true;
            } else {
                if (cursorUnlockedByNotch && mc.currentScreen == null && !FluxVectorOverlay.visible) {
                    mc.mouse.lockCursor();
                }
                cursorUnlockedByNotch = false;
            }
        }
    }

    public static void startCountdown(int minutes) {
        long durMs = minutes * 60_000L;
        timerEndMs = System.currentTimeMillis() + durMs;
        timerRemainingMs = durMs;
        timerRunning = true;
    }

    public static void resetTimer() {
        timerRunning = false;
        timerEndMs = 0L;
        timerRemainingMs = 0L;
    }

    public static void pushAlert(String title, String detail, float[] accent, long durationMs) {
        alertTitle = title;
        alertDetail = detail;
        alertAccent = accent != null ? accent : WHITE;
        alertUntilMs = System.currentTimeMillis() + Math.max(1200L, durationMs);
    }

    public static void tick(MinecraftClient mc) {
        if (mc == null) return;
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || cfg.notch == null || !cfg.notch.enabled) return;

        while (FluxKeyBinds.notchKey != null && FluxKeyBinds.notchKey.wasPressed()) {
            toggleExpanded(mc);
        }

        if (manualExpanded && (mc.currentScreen != null || FluxVectorOverlay.visible)) {
            manualExpanded = false;
            cursorUnlockedByNotch = false;
        }

        // Keep cursor visibly unlocked while Notch panel is open
        if (manualExpanded && mc.getWindow() != null) {
            if (mc.mouse != null && mc.mouse.isCursorLocked()) {
                mc.mouse.unlockCursor();
            }
            GLFW.glfwSetInputMode(mc.getWindow().getHandle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
        }

        if (cfg.notch.showTimer && timerRunning) {
            long rem = timerEndMs - System.currentTimeMillis();
            if (rem <= 0L) {
                resetTimer();
                pushAlert("Timer Done", "", AMBER_DOT, 3000L);
            } else {
                timerRemainingMs = rem;
            }
        }

        if (cfg.notch.showDamageAlerts && mc.player != null) {
            float hp = mc.player.getHealth();
            if (lastHealth >= 0f && hp < lastHealth - 0.1f) {
                float dmgHearts = (lastHealth - hp) / 2.0f;
                int heartsLeft = (int) Math.ceil(hp / 2.0f);
                pushAlert(
                        String.format(Locale.US, "Damage -%.1f", dmgHearts),
                        heartsLeft + (heartsLeft == 1 ? " heart left" : " hearts left"),
                        RED_ALERT,
                        2200L
                );
            }
            lastHealth = hp;
        } else {
            lastHealth = -1f;
        }

        if (cfg.notch.showCapsLockAlerts) {
            try {
                boolean caps = Toolkit.getDefaultToolkit().getLockingKeyState(KeyEvent.VK_CAPS_LOCK);
                if (lastCapsLock != null && caps != lastCapsLock) {
                    pushAlert(
                            caps ? "Caps Lock On" : "Caps Lock Off",
                            "",
                            caps ? AMBER_DOT : new float[]{0.68f, 0.70f, 0.76f, 1.0f},
                            1700L
                    );
                }
                lastCapsLock = caps;
            } catch (Throwable ignored) {}
        } else {
            lastCapsLock = null;
        }

        if (cfg.notch.showDurabilityAlerts) {
            checkLowDurability(mc);
        }
        if (cfg.notch.showDiscordAlerts) {
            checkDiscordUnread();
        }
    }

    private static final float[] DISCORD_BLURPLE = new float[]{0.345f, 0.396f, 0.949f, 1.0f};
    private static volatile long lastDiscordPollMs = 0L;
    private static volatile long lastDiscordNotifyId = 0L;
    private static volatile long lastDiscordFileMod = 0L;
    private static volatile boolean discordPollInFlight = false;
    private static final java.util.concurrent.ExecutorService DISCORD_EXEC =
            java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "Flux-DiscordWatch");
                t.setDaemon(true);
                return t;
            });

    private static void checkDiscordUnread() {
        long now = System.currentTimeMillis();
        if (discordPollInFlight || now - lastDiscordPollMs < 1500L) return;
        lastDiscordPollMs = now;
        discordPollInFlight = true;
        DISCORD_EXEC.execute(() -> {
            try {
                java.nio.file.Path notifyPath = java.nio.file.Path.of(
                        System.getProperty("user.home"), ".moonlauncher", "discord_notify.json");
                if (!java.nio.file.Files.exists(notifyPath)) return;
                long mod = java.nio.file.Files.getLastModifiedTime(notifyPath).toMillis();
                if (mod == lastDiscordFileMod) return;
                lastDiscordFileMod = mod;
                String raw = java.nio.file.Files.readString(notifyPath, java.nio.charset.StandardCharsets.UTF_8);
                com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseString(raw).getAsJsonObject();
                long id = obj.has("id") ? obj.get("id").getAsLong() : mod;
                if (id <= lastDiscordNotifyId) return;
                lastDiscordNotifyId = id;
                String title = obj.has("title") ? obj.get("title").getAsString() : "Discord Message";
                String detail = obj.has("detail") ? obj.get("detail").getAsString() : "";
                if (detail.length() > 26) detail = detail.substring(0, 26) + "...";
                pushAlert(title, detail, DISCORD_BLURPLE, 3400L);
            } catch (Throwable ignored) {
            } finally {
                discordPollInFlight = false;
            }
        });
    }

    private static long lastDurabilityCheckMs = 0L;
    private static long lastDurabilityAlertMs = 0L;

    private static void checkLowDurability(MinecraftClient mc) {
        if (mc.player == null) return;
        long now = System.currentTimeMillis();
        if (now - lastDurabilityCheckMs < 2000L) return;
        lastDurabilityCheckMs = now;
        if (now - lastDurabilityAlertMs < 30_000L) return;

        net.minecraft.entity.EquipmentSlot[] slots = {
                net.minecraft.entity.EquipmentSlot.HEAD,
                net.minecraft.entity.EquipmentSlot.CHEST,
                net.minecraft.entity.EquipmentSlot.LEGS,
                net.minecraft.entity.EquipmentSlot.FEET
        };
        for (net.minecraft.entity.EquipmentSlot slot : slots) {
            net.minecraft.item.ItemStack stack = mc.player.getEquippedStack(slot);
            if (stack.isEmpty() || !stack.isDamageable()) continue;
            int max = stack.getMaxDamage();
            if (max <= 0) continue;
            int rem = max - stack.getDamage();
            int pct = Math.max(0, Math.round((rem * 100.0f) / max));
            if (pct <= 15) {
                lastDurabilityAlertMs = now;
                String name = stack.getName().getString();
                pushAlert("Low " + name, pct + "% left", pct <= 6 ? RED_ALERT : AMBER_DOT, 2600L);
                return;
            }
        }
    }

    private static long lastMusicPlayingMs = 0L;

    public static void render(MinecraftClient mc, float guiScale, int fbW, float dt) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || cfg.notch == null || !cfg.notch.enabled || mc == null || mc.getWindow() == null) return;
        if (!manualExpanded && mc.options != null && mc.options.playerListKey != null && mc.options.playerListKey.isPressed()) return;

        long now = System.currentTimeMillis();
        FluxMusicTrack track = FluxMusicManager.getCurrentTrack();
        boolean musicPlaying = cfg.notch.showMusic && FluxMusicManager.isPlaying() && !FluxMusicManager.isPaused();
        if (musicPlaying || FluxMusicManager.isLoading()) {
            lastMusicPlayingMs = now;
        }
        boolean musicRecentlyActive = (now - lastMusicPlayingMs) < 8_000L;
        boolean musicActive = cfg.notch.showMusic && (musicPlaying || FluxMusicManager.isLoading() || (track != null && musicRecentlyActive));
        boolean activeTimer = cfg.notch.showTimer && timerRunning;
        FluxToastManager.ToastItem toast = FluxToastManager.getCurrentToast();
        boolean hasAlert = (alertTitle != null && now < alertUntilMs);
        boolean hasToast = toast != null;

        // Smooth equalizer bands
        float[] rawBands = FluxMusicManager.getVisualizerBands();
        for (int i = 0; i < 4; i++) {
            float t = musicPlaying ? Math.max(0.22f, rawBands[Math.min(rawBands.length - 1, i)]) : 0.16f;
            smoothBars[i] = smooth(smoothBars[i], t, dt, 18f);
        }

        Window w = mc.getWindow();
        float mx = -1e4f, my = -1e4f;
        boolean mouseDown = false, mouseClicked = false;
        if (manualExpanded) {
            // Ensure cursor stays unlocked on clicks
            GLFW.glfwSetInputMode(w.getHandle(), GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_NORMAL);
            double[] cx = new double[1], cy = new double[1];
            GLFW.glfwGetCursorPos(w.getHandle(), cx, cy);
            mx = (float) (cx[0] * fbW / Math.max(1, w.getWidth()));
            my = (float) (cy[0] * w.getFramebufferHeight() / Math.max(1, w.getHeight()));
            mouseDown = GLFW.glfwGetMouseButton(w.getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
            mouseClicked = mouseDown && !prevMouseDown;
        }
        prevMouseDown = mouseDown;

        float targetW, targetH;
        if (manualExpanded) {
            targetW = 304f * guiScale;
            targetH = 118f * guiScale;
        } else if (hasAlert || hasToast) {
            targetW = 196f * guiScale;
            targetH = 22f * guiScale;
        } else if (musicActive) {
            targetW = 196f * guiScale;
            targetH = 22f * guiScale;
        } else if (activeTimer) {
            targetW = 104f * guiScale;
            targetH = 22f * guiScale;
        } else if (cfg.notch.showTime) {
            targetW = 94f * guiScale;
            targetH = 20f * guiScale;
        } else {
            targetW = 36f * guiScale;
            targetH = 18f * guiScale;
        }

        animExpand = smooth(animExpand, manualExpanded ? 1f : 0f, dt, 13f);
        animW = smooth(animW, targetW, dt, 14f);
        animH = smooth(animH, targetH, dt, 14f);

        float x = (fbW - animW) * 0.5f;
        float y = 6f * guiScale;
        float rad = manualExpanded ? (14f * guiScale) : (animH * 0.5f);

        // Match Moon Client smoked-glass obsidian theme
        drawGlassSurface(x, y, animW, animH, rad, animExpand * 0.45f, 0f);
        fillRect(x, y, animW, animH, rad, NOTCH_BLACK);
        if (hasAlert && !manualExpanded) {
            strokeRect(x, y, animW, animH, rad, 1f, withAlpha(alertAccent, 0.55f));
        } else {
            strokeRect(x, y, animW, animH, rad, 1f, withAlpha(WHITE, 0.16f));
        }

        if (manualExpanded && animExpand > 0.35f) {
            // Clicking outside the expanded Notch closes it naturally & re-locks cursor
            if (mouseClicked && animExpand > 0.55f && !inRect(mx, my, x, y, animW, animH)) {
                toggleExpanded(mc);
                return;
            }
            renderExpandedPanel(mc, x, y, animW, animH, guiScale, track, mx, my, mouseClicked);
            return;
        }

        String label;
        float[] textCol = WHITE;
        if (hasAlert) {
            label = alertTitle;
            textCol = alertAccent;
        } else if (hasToast) {
            label = toast.title;
        } else if (musicActive) {
            label = clip(track != null ? track.title : "Loading...", 2, animW - 52f * guiScale);
        } else if (activeTimer) {
            long sec = Math.max(0L, timerRemainingMs / 1000L);
            label = String.format(Locale.US, "%02d:%02d", sec / 60L, sec % 60L);
        } else if (cfg.notch.showTime) {
            label = LocalTime.now().format(TIME_FMT);
        } else {
            label = "";
        }

        if (!label.isEmpty()) {
            float[] sz = textSize(label, 2);
            float tx = x + 10f * guiScale;
            float ty = y + (animH - sz[1]) * 0.5f;
            text(label, tx, ty, 2, textCol);
        }

        // Right-side indicator: live animated waveform bars when music plays + blinking amber dot
        float blink = (float) (0.20 + 0.80 * (0.5 + 0.5 * Math.sin(now * 0.008)));
        float[] dotCol = hasAlert ? withAlpha(alertAccent, blink) : withAlpha(AMBER_DOT, blink);
        float dotX = x + animW - 10f * guiScale;
        circleFilled(dotX, y + animH * 0.5f, 2.5f * guiScale, dotCol);

        if (musicActive && !hasAlert && !hasToast) {
            float barW = 1.9f * guiScale;
            float barGap = 1.8f * guiScale;
            float wfStartX = dotX - 8f * guiScale - (4 * barW + 3 * barGap);
            float cy = y + animH * 0.5f;
            for (int i = 0; i < 4; i++) {
                float bh = (3.5f + smoothBars[i] * 9.0f) * guiScale;
                fillRect(wfStartX + i * (barW + barGap), cy - bh * 0.5f, barW, bh, 0.9f * guiScale, withAlpha(WHITE, 0.92f));
            }
        }
    }

    private static void renderExpandedPanel(MinecraftClient mc, float x, float y, float w, float h,
                                            float s, FluxMusicTrack track, float mx, float my, boolean click) {
        float pad = 12f * s;
        float innerW = w - pad * 2f;

        float tabY = y + 9f * s;
        float tabH = 19f * s;
        String[] tabs = {"Music", "Timer", "Alerts"};
        float tabX = x + pad;
        for (int i = 0; i < tabs.length; i++) {
            float[] tSz = textSize(tabs[i], 2);
            float tw = tSz[0] + 16f * s;
            boolean active = (activeTab == i);
            boolean hov = inRect(mx, my, tabX, tabY, tw, tabH);
            if (active) {
                fillRect(tabX, tabY, tw, tabH, 6f * s, WHITE);
                text(tabs[i], tabX + 8f * s, tabY + (tabH - tSz[1]) * 0.5f, 2, new float[]{0.06f, 0.06f, 0.08f, 1f});
            } else {
                if (hov) fillRect(tabX, tabY, tw, tabH, 6f * s, COLOR_HOVER);
                text(tabs[i], tabX + 8f * s, tabY + (tabH - tSz[1]) * 0.5f, 2, hov ? WHITE : COLOR_TEXT_MUTED);
            }
            if (click && hov) {
                FluxVectorInput.playClick();
                activeTab = i;
            }
            tabX += tw + 5f * s;
        }

        // Right-side Close [X] vector button matching Moon Client
        float clSz = 19f * s;
        float clX = x + w - pad - clSz;
        boolean clHov = inRect(mx, my, clX, tabY, clSz, clSz);
        control(clX, tabY, clSz, clSz, 5f * s, clHov, false);
        float cPad = 6f * s;
        line(clX + cPad, tabY + cPad, clX + clSz - cPad, tabY + clSz - cPad, 1.3f, WHITE);
        line(clX + clSz - cPad, tabY + cPad, clX + cPad, tabY + clSz - cPad, 1.3f, WHITE);
        if (click && clHov) {
            FluxVectorInput.playClick();
            toggleExpanded(mc);
            return;
        }

        float bodyY = tabY + tabH + 11f * s;
        if (activeTab == 0) {
            renderMusicTab(x + pad, bodyY, innerW, s, track, mx, my, click);
        } else if (activeTab == 1) {
            renderTimerTab(x + pad, bodyY, innerW, s, mx, my, click);
        } else {
            renderAlertsTab(x + pad, bodyY, innerW, s, mx, my, click);
        }
    }

    private static void renderMusicTab(float x, float y, float w, float s, FluxMusicTrack track,
                                       float mx, float my, boolean click) {
        String title = track != null ? track.title : "Nothing Playing";
        String artist = track != null ? track.artist : "Play a track from Moon Music";
        text(clip(title, 2, w - 12f * s), x, y, 2, WHITE);
        text(clip(artist, 2, w - 12f * s), x, y + 13f * s, 2, COLOR_TEXT_MUTED);

        // Progress bar
        float barY = y + 31f * s;
        fillRect(x, barY, w, 2.4f * s, 1.2f * s, withAlpha(WHITE, 0.14f));
        if (track != null && track.durationSec > 0) {
            float prog = clamp01((float) FluxMusicManager.getElapsedSec() / (float) track.durationSec);
            fillRect(x, barY, Math.max(4f * s, w * prog), 2.4f * s, 1.2f * s, WHITE);
        }

        // Centered Prev / Play-Pause / Next with REAL crisp vector glyphs
        float btnY = barY + 10f * s;
        float btnW = 36f * s;
        float btnH = 24f * s;
        float gap = 12f * s;
        float startX = x + (w - (btnW * 3 + gap * 2)) * 0.5f;

        boolean prevHov = inRect(mx, my, startX, btnY, btnW, btnH);
        control(startX, btnY, btnW, btnH, 6f * s, prevHov, false);
        drawPrevGlyph(startX + btnW * 0.5f, btnY + btnH * 0.5f, 4.6f * s, WHITE);
        if (click && prevHov) {
            FluxVectorInput.playClick();
            FluxMusicManager.previous();
        }

        float playX = startX + btnW + gap;
        boolean playHov = inRect(mx, my, playX, btnY, btnW, btnH);
        boolean playing = !FluxMusicManager.isPaused() && FluxMusicManager.isPlaying();
        fillRect(playX, btnY, btnW, btnH, 6f * s, playHov ? WHITE : new float[]{0.92f, 0.92f, 0.94f, 1f});
        drawPlayPauseGlyph(playX + btnW * 0.5f, btnY + btnH * 0.5f, 4.8f * s, playing, new float[]{0.06f, 0.06f, 0.08f, 1f});
        if (click && playHov) {
            FluxVectorInput.playClick();
            FluxMusicManager.togglePlayPause();
        }

        float nextX = startX + (btnW + gap) * 2;
        boolean nextHov = inRect(mx, my, nextX, btnY, btnW, btnH);
        control(nextX, btnY, btnW, btnH, 6f * s, nextHov, false);
        drawNextGlyph(nextX + btnW * 0.5f, btnY + btnH * 0.5f, 4.6f * s, WHITE);
        if (click && nextHov) {
            FluxVectorInput.playClick();
            FluxMusicManager.next();
        }
    }

    private static void renderTimerTab(float x, float y, float w, float s, float mx, float my, boolean click) {
        int[] mins = {1, 3, 5, 10, 15, 30};
        String[] lbls = {"1 min", "3 min", "5 min", "10 min", "15 min", "30 min"};
        float gap = 6f * s;
        float cellW = (w - gap * 2f) / 3f;
        float cellH = 26f * s;

        for (int i = 0; i < 6; i++) {
            int row = i / 3;
            int col = i % 3;
            float cx = x + col * (cellW + gap);
            float cy = y + row * (cellH + gap);
            boolean hov = inRect(mx, my, cx, cy, cellW, cellH);
            control(cx, cy, cellW, cellH, 6f * s, hov, false);
            float[] sz = textSize(lbls[i], 2);
            text(lbls[i], cx + (cellW - sz[0]) * 0.5f, cy + (cellH - sz[1]) * 0.5f, 2, WHITE);
            if (click && hov) {
                FluxVectorInput.playClick();
                startCountdown(mins[i]);
            }
        }
        if (timerRunning) {
            float stopY = y + cellH * 2 + gap * 2 + 2f * s;
            String stopLbl = "Stop Timer";
            float[] sz = textSize(stopLbl, 2);
            float sx = x + (w - sz[0]) * 0.5f;
            boolean hov = inRect(mx, my, sx - 6f * s, stopY - 2f * s, sz[0] + 12f * s, sz[1] + 4f * s);
            text(stopLbl, sx, stopY, 2, hov ? RED_ALERT : COLOR_TEXT_MUTED);
            if (click && hov) {
                FluxVectorInput.playClick();
                resetTimer();
            }
        }
    }

    private static void renderAlertsTab(float x, float y, float w, float s, float mx, float my, boolean click) {
        FluxConfig cfg = FluxConfigManager.get();
        float gap = 5f * s;
        float cellW = (w - gap) * 0.5f;
        float rowH = 21f * s;

        if (drawMoonRowToggle(x, y, cellW, rowH, s, "Damage", cfg.notch.showDamageAlerts, mx, my, click)) {
            cfg.notch.showDamageAlerts = !cfg.notch.showDamageAlerts;
            FluxConfigManager.save();
        }
        if (drawMoonRowToggle(x + cellW + gap, y, cellW, rowH, s, "Caps Lock", cfg.notch.showCapsLockAlerts, mx, my, click)) {
            cfg.notch.showCapsLockAlerts = !cfg.notch.showCapsLockAlerts;
            FluxConfigManager.save();
        }
        if (drawMoonRowToggle(x, y + rowH + gap, cellW, rowH, s, "Durability", cfg.notch.showDurabilityAlerts, mx, my, click)) {
            cfg.notch.showDurabilityAlerts = !cfg.notch.showDurabilityAlerts;
            FluxConfigManager.save();
        }
        if (drawMoonRowToggle(x + cellW + gap, y + rowH + gap, cellW, rowH, s, "Screenshot", cfg.notch.showScreenshotAlerts, mx, my, click)) {
            cfg.notch.showScreenshotAlerts = !cfg.notch.showScreenshotAlerts;
            FluxConfigManager.save();
        }
        if (drawMoonRowToggle(x, y + (rowH + gap) * 2f, w, rowH, s, "Discord Unread Alerts", cfg.notch.showDiscordAlerts, mx, my, click)) {
            cfg.notch.showDiscordAlerts = !cfg.notch.showDiscordAlerts;
            FluxConfigManager.save();
        }
    }

    private static boolean drawMoonRowToggle(float x, float y, float w, float h, float s, String lbl, boolean on,
                                             float mx, float my, boolean click) {
        boolean hov = inRect(mx, my, x, y, w, h);
        // Same smoked-glass glossy button style as the Timer preset buttons (e.g. "1 min")
        control(x, y, w, h, 6f * s, hov, false);
        float[] lSz = textSize(lbl, 2);
        text(lbl, x + 10f * s, y + (h - lSz[1]) * 0.5f, 2, on ? WHITE : COLOR_TEXT_MUTED);
        String st = on ? "ON" : "OFF";
        float[] stSz = textSize(st, 2);
        text(st, x + w - 10f * s - stSz[0], y + (h - stSz[1]) * 0.5f, 2, on ? AMBER_DOT : new float[]{0.48f, 0.50f, 0.56f, 1f});
        if (click && hov) {
            FluxVectorInput.playClick();
            return true;
        }
        return false;
    }

    private static void drawPlayPauseGlyph(float cx, float cy, float r, boolean isPlaying, float[] color) {
        if (dl == null) return;
        int c = col(color);
        if (isPlaying) {
            float bw = Math.max(1.8f, r * 0.42f);
            float gap = r * 0.34f;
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

    private static boolean inRect(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static String clip(String s, int fontIdx, float maxW) {
        if (s == null) return "";
        if (textSize(s, fontIdx)[0] <= maxW) return s;
        int end = s.length();
        while (end > 1 && textSize(s.substring(0, end) + "...", fontIdx)[0] > maxW) {
            end--;
        }
        return s.substring(0, end) + "...";
    }
}
