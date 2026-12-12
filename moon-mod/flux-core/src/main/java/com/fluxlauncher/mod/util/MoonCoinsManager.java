package com.fluxlauncher.mod.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Device-based Moon Coins wallet & in-game playtime reward manager.
 * Persisted locally per device at ~/.moonlauncher/moon_coins.json with an
 * HMAC-SHA256 signature bound to the local machine fingerprint.
 */
public final class MoonCoinsManager {
    private MoonCoinsManager() {}

    public static final int REWARD_INTERVAL_SECONDS = 3600;
    public static final int REWARD_AMOUNT = 100;

    public static final class AccessoryDef {
        public final String id;
        public final String name;
        public final int price;
        public final String slot;

        public AccessoryDef(String id, String name, int price, String slot) {
            this.id = id;
            this.name = name;
            this.price = price;
            this.slot = slot;
        }
    }

    public enum ActionResult {
        PURCHASED,
        EQUIPPED,
        UNEQUIPPED,
        INSUFFICIENT_COINS,
        INVALID
    }

    public static final List<AccessoryDef> ACCESSORIES = Collections.unmodifiableList(Arrays.asList(
            new AccessoryDef("cat_ears", "Cat Ears", 120, "head"),
            new AccessoryDef("shades", "Obsidian Shades", 150, "head"),
            new AccessoryDef("horns", "Demon Horns", 200, "head"),
            new AccessoryDef("halo", "Crescent Halo", 300, "head"),
            new AccessoryDef("crown", "Moon Crown", 450, "head"),
            new AccessoryDef("wings", "Angel Wings", 600, "back")
    ));

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path WALLET_PATH = Paths.get(System.getProperty("user.home"), ".moonlauncher", "moon_coins.json");

    private static final class WalletData {
        int coins = 0;
        long totalPlaySeconds = 0L;
        List<String> unlocked = new ArrayList<String>();
        String equipped = "";
        String deviceId = "";
        String sig = "";
    }

    private static boolean loaded = false;
    private static WalletData data = new WalletData();
    private static long lastTickNanos = 0L;
    private static double pendingPlaySeconds = 0.0;

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        String devId = computeDeviceId();
        try {
            if (Files.exists(WALLET_PATH)) {
                String raw = new String(Files.readAllBytes(WALLET_PATH), StandardCharsets.UTF_8);
                WalletData parsed = GSON.fromJson(raw, WalletData.class);
                if (parsed != null && devId.equals(parsed.deviceId) && verifySignature(parsed, devId)) {
                    if (parsed.unlocked == null) parsed.unlocked = new ArrayList<String>();
                    if (parsed.equipped == null) parsed.equipped = "";
                    parsed.coins = Math.max(0, parsed.coins);
                    parsed.totalPlaySeconds = Math.max(0L, parsed.totalPlaySeconds);
                    data = parsed;
                    return;
                }
            }
        } catch (Throwable ignored) {}
        data = new WalletData();
        data.deviceId = devId;
        save();
    }

    /**
     * Advances active in-game playtime. Returns true whenever a Moon Coins reward was granted.
     */
    public static synchronized boolean tickPlaytime(boolean inActiveWorld, boolean paused) {
        ensureLoaded();
        long now = System.nanoTime();
        if (!inActiveWorld || paused) {
            lastTickNanos = 0L;
            return false;
        }
        if (lastTickNanos == 0L) {
            lastTickNanos = now;
            return false;
        }
        double dt = Math.max(0.0, Math.min(2.0, (now - lastTickNanos) / 1_000_000_000.0));
        lastTickNanos = now;
        pendingPlaySeconds += dt;

        boolean rewarded = false;
        if (pendingPlaySeconds >= 1.0) {
            long wholeSecs = (long) pendingPlaySeconds;
            pendingPlaySeconds -= wholeSecs;
            long prevBuckets = data.totalPlaySeconds / REWARD_INTERVAL_SECONDS;
            data.totalPlaySeconds += wholeSecs;
            long nextBuckets = data.totalPlaySeconds / REWARD_INTERVAL_SECONDS;
            if (nextBuckets > prevBuckets) {
                long earned = (nextBuckets - prevBuckets) * REWARD_AMOUNT;
                long updated = Math.min(1_000_000_000L, (long) data.coins + Math.min(100_000L, earned));
                data.coins = (int) Math.max(0L, updated);
                rewarded = true;
            }
            if (rewarded || (data.totalPlaySeconds % 15L == 0L)) {
                save();
            }
        }
        return rewarded;
    }

    public static synchronized int getCoins() {
        ensureLoaded();
        return data.coins;
    }

    public static synchronized long getTotalPlaySeconds() {
        ensureLoaded();
        return data.totalPlaySeconds;
    }

    public static synchronized int getSecondsUntilNextReward() {
        ensureLoaded();
        long mod = data.totalPlaySeconds % REWARD_INTERVAL_SECONDS;
        return (int) (REWARD_INTERVAL_SECONDS - mod);
    }

    public static synchronized String getFormattedTimeUntilNextReward() {
        int secs = getSecondsUntilNextReward();
        int m = secs / 60;
        int s = secs % 60;
        return String.format("%02d:%02d", m, s);
    }

    public static synchronized boolean isUnlocked(String id) {
        ensureLoaded();
        return id != null && data.unlocked.contains(id);
    }

    public static synchronized String getEquippedId() {
        ensureLoaded();
        return data.equipped != null ? data.equipped : "";
    }

    public static AccessoryDef findAccessory(String id) {
        if (id == null) return null;
        for (AccessoryDef def : ACCESSORIES) {
            if (def.id.equals(id)) return def;
        }
        return null;
    }

    public static synchronized ActionResult purchaseOrEquip(String id) {
        ensureLoaded();
        AccessoryDef def = findAccessory(id);
        if (def == null) return ActionResult.INVALID;

        if (data.unlocked.contains(id)) {
            if (id.equals(data.equipped)) {
                data.equipped = "";
                save();
                return ActionResult.UNEQUIPPED;
            }
            data.equipped = id;
            save();
            return ActionResult.EQUIPPED;
        }

        if (def.price < 0 || data.coins < def.price) {
            return ActionResult.INSUFFICIENT_COINS;
        }

        data.coins -= def.price;
        Set<String> set = new LinkedHashSet<String>(data.unlocked);
        set.add(id);
        data.unlocked = new ArrayList<String>(set);
        data.equipped = id;
        save();
        return ActionResult.PURCHASED;
    }

    private static synchronized void save() {
        try {
            String devId = computeDeviceId();
            data.deviceId = devId;
            data.sig = sign(data, devId);
            Files.createDirectories(WALLET_PATH.getParent());
            Path tmp = WALLET_PATH.resolveSibling("moon_coins.json.tmp");
            Files.write(tmp, GSON.toJson(data).getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(tmp, WALLET_PATH, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (Throwable atomicUnsupported) {
                Files.move(tmp, WALLET_PATH, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Throwable ignored) {}
    }

    private static String computeDeviceId() {
        String comp = System.getenv("COMPUTERNAME");
        if (comp == null || comp.isEmpty()) comp = System.getenv("HOSTNAME");
        if (comp == null) comp = "unknown-host";
        String user = System.getProperty("user.name", "user");
        String os = System.getProperty("os.name", "os");
        String arch = System.getProperty("os.arch", "arch");
        return sha256Hex(comp + "|" + user + "|" + os + "|" + arch).substring(0, 24);
    }

    private static String sign(WalletData w, String devId) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(devId).append('|').append(w.coins).append('|').append(w.totalPlaySeconds).append('|');
            if (w.unlocked != null) {
                for (String u : w.unlocked) sb.append(u).append(',');
            }
            sb.append('|').append(w.equipped != null ? w.equipped : "");
            Mac mac = Mac.getInstance("HmacSHA256");
            byte[] key = ("MoonCoins#2026!" + devId).getBytes(StandardCharsets.UTF_8);
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return toHex(mac.doFinal(sb.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (Throwable t) {
            return "";
        }
    }

    private static boolean verifySignature(WalletData w, String devId) {
        if (w.sig == null || w.sig.isEmpty()) return false;
        String expected = sign(w, devId);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                w.sig.getBytes(StandardCharsets.UTF_8)
        );
    }

    private static String sha256Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return toHex(md.digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Throwable t) {
            return "fallbackdeviceid00000000";
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}
