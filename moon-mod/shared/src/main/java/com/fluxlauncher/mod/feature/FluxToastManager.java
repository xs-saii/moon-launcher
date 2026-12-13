package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.theme.FluxTheme;
import com.fluxlauncher.mod.util.FluxFont;
import com.fluxlauncher.mod.util.FluxRenderUtils;
import com.fluxlauncher.mod.util.FluxSoundManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Custom Notification Toast Engine for Flux Client.
 * Displays sleek cyber-glass toast alerts with squircle corners,
 * bold Plus Jakarta Sans vector typography, and smooth cubic slide animations.
 */
public class FluxToastManager {

    private static final Identifier ICON_TOAST = FluxRenderUtils.id("textures/gui/icons/icon_toast.png");

    public static class ToastItem {
        public final String title;
        public final String subtitle;
        public final Identifier icon;
        public final int color;
        public final long createdAt;
        public final long durationMs;

        public ToastItem(String title, String subtitle, Identifier icon, int color, long durationMs) {
            this.title = title;
            this.subtitle = subtitle;
            this.icon = icon != null ? icon : ICON_TOAST;
            this.color = color;
            this.createdAt = System.currentTimeMillis();
            this.durationMs = durationMs;
        }
    }

    private static final Deque<ToastItem> toastQueue = new ArrayDeque<>();
    private static ToastItem currentToast = null;

    // Cooldown trackers to prevent notification spam
    private static long lastHealthToast = 0L;
    private static long lastHungerToast = 0L;
    private static final long[] lastDurabilitySlotToast = new long[6];
    private static boolean wasDead = false;

    public static void show(String title, String subtitle) {
        show(title, subtitle, FluxRenderUtils.id("textures/gui/icons/icon_screenshot.png"), FluxTheme.ACCENT_CYAN);
    }

    public static void show(String title, String subtitle, Identifier icon, int color) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || cfg.toasts == null || !cfg.toasts.enabled) return;

        // Cap queue to at most 6 pending toasts
        if (toastQueue.size() >= 6) {
            toastQueue.pollFirst();
        }

        toastQueue.offer(new ToastItem(title, subtitle, icon, color, 3200L));
        if (cfg.toasts.sound) {
            FluxSoundManager.playWoosh();
        }
    }

    public static void tick() {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || cfg.toasts == null || !cfg.toasts.enabled) return;

        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) return;

        long now = System.currentTimeMillis();

        // 1. Health threshold (< 3 hearts / 6.0 HP)
        if (cfg.toasts.lowHealth) {
            float hp = player.getHealth();
            if (hp > 0.0f && hp <= 6.0f) {
                if (now - lastHealthToast >= 30_000L) {
                    show("Low Health Alert!", String.format(java.util.Locale.US, "%.1f Hearts remaining", hp / 2.0f), ICON_TOAST, FluxTheme.STATUS_DANGER);
                    lastHealthToast = now;
                }
            }
        }

        // 2. Hunger threshold (< 3 food / 6 points)
        if (cfg.toasts.lowHunger) {
            int food = player.getHungerManager().getFoodLevel();
            if (food <= 6) {
                if (now - lastHungerToast >= 45_000L) {
                    show("Low Hunger Alert!", (food / 2) + " Food bars remaining", ICON_TOAST, FluxTheme.STATUS_WARNING);
                    lastHungerToast = now;
                }
            }
        }

        // 3. Death
        if (player.isDead()) {
            if (!wasDead) {
                show("Player Defeated", "You have perished", ICON_TOAST, FluxTheme.STATUS_DANGER);
                wasDead = true;
            }
        } else {
            wasDead = false;
        }

        // 4. Low Durability threshold (< 10%)
        if (cfg.toasts.lowDurability) {
            EquipmentSlot[] slots = {
                    EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
                    EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
            };
            for (int i = 0; i < slots.length; i++) {
                ItemStack stack = player.getEquippedStack(slots[i]);
                if (stack != null && !stack.isEmpty() && stack.isDamageable()) {
                    int max = stack.getMaxDamage();
                    int cur = max - stack.getDamage();
                    float pct = (float) cur / max;
                    if (pct < 0.10f) {
                        if (now - lastDurabilitySlotToast[i] >= 60_000L) {
                            int pctInt = (int) (pct * 100);
                            show("Low Durability!", stack.getName().getString() + " (" + pctInt + "% left)", ICON_TOAST, FluxTheme.STATUS_WARNING);
                            lastDurabilitySlotToast[i] = now;
                        }
                    }
                }
            }
        }

        // Advance active toast queue
        if (currentToast != null) {
            if (now - currentToast.createdAt >= currentToast.durationMs) {
                currentToast = null;
            }
        } else if (!toastQueue.isEmpty()) {
            currentToast = toastQueue.poll();
        }
    }

    public static void render(DrawContext context) {
        if (currentToast == null) return;

        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer tr = client.textRenderer;

        long elapsed = System.currentTimeMillis() - currentToast.createdAt;
        if (elapsed >= currentToast.durationMs) return;

        // Smooth cubic ease animation: slide in over 260ms, stay, slide out in last 240ms
        float anim = 1.0f;
        if (elapsed < 260L) {
            float t = (float) elapsed / 260.0f;
            anim = 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t); // Cubic ease out
        } else if (elapsed > currentToast.durationMs - 240L) {
            float t = (float) (currentToast.durationMs - elapsed) / 240.0f;
            anim = t * t * t; // Cubic ease in
        }

        int titleW = FluxFont.getWidth(tr, currentToast.title, true);
        int subW = FluxFont.getWidth(tr, currentToast.subtitle, false);
        int contentW = Math.max(titleW, subW);
        int toastWidth = Math.max(180, contentW + 48);
        int toastHeight = 36;
        int screenWidth = context.getScaledWindowWidth();

        int targetX = screenWidth - toastWidth - 14;
        int offscreenX = screenWidth + 10;
        int x = (int) (offscreenX + (targetX - offscreenX) * anim);
        int y = 14;

        // 1. Ambient drop shadow
        FluxRenderUtils.drawSquircle(context, x, y + 2, toastWidth, toastHeight, 10, 0x45000000, 0);

        // 2. Obsidian Cyber-Glass container with specular hairline
        int bgColor = 0xF40A0E18;
        int borderColor = 0x5538BDF8;
        FluxRenderUtils.drawSquircle(context, x, y, toastWidth, toastHeight, 10, bgColor, borderColor);

        // 3. Icon
        FluxRenderUtils.drawIcon(context, currentToast.icon, x + 10, y + 10, 16);

        // 4. Custom Font Typography (Bold title, clean medium subtitle)
        FluxFont.draw(context, tr, currentToast.title, x + 34, y + 7, FluxTheme.TEXT_TITLE, true);
        FluxFont.draw(context, tr, currentToast.subtitle, x + 34, y + 20, FluxTheme.TEXT_MUTED, false);

        // 5. Bottom accent duration indicator line
        float progress = 1.0f - ((float) elapsed / (float) currentToast.durationMs);
        if (progress > 0.01f) {
            int lineW = Math.max(2, Math.round((toastWidth - 20) * progress));
            context.fill(x + 10, y + toastHeight - 2, x + 10 + lineW, y + toastHeight - 1, 0x8838BDF8);
        }
    }
}
