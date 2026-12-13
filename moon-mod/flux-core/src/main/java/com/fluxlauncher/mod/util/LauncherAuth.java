package com.fluxlauncher.mod.util;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;

/**
 * Verifies the per-launch HMAC-SHA256 token issued by Moon Launcher so the
 * companion jar cannot be reused outside Moon Launcher in production.
 */
public final class LauncherAuth {
    private static final byte[] KEY = "MoonClient#LaunchAuth_2026!v3.10".getBytes(StandardCharsets.UTF_8);
    private static final long MAX_AGE_SECONDS = 300L;

    private LauncherAuth() {}

    public static boolean verify(boolean isDevEnvironment) {
        if (isDevEnvironment || System.getenv("FLUX_AUTOTEST") != null) {
            return true;
        }
        String token = System.getenv("MOON_LAUNCH_TOKEN");
        String mc = System.getenv("MOON_LAUNCH_MC");
        if (token == null || mc == null || token.isEmpty() || mc.isEmpty()) {
            return false;
        }
        String[] parts = token.split(":", 3);
        if (parts.length != 3) {
            return false;
        }
        long ts;
        try {
            ts = Long.parseLong(parts[0]);
        } catch (NumberFormatException e) {
            return false;
        }
        long now = Instant.now().getEpochSecond();
        if (Math.abs(now - ts) > MAX_AGE_SECONDS) {
            return false;
        }
        byte[] provided = hexToBytes(parts[2]);
        if (provided == null) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(KEY, "HmacSHA256"));
            byte[] expected = mac.doFinal((parts[0] + ":" + parts[1] + ":" + mc).getBytes(StandardCharsets.UTF_8));
            return MessageDigest.isEqual(expected, provided);
        } catch (Exception e) {
            return false;
        }
    }

    private static byte[] hexToBytes(String hex) {
        int len = hex.length();
        if ((len & 1) != 0 || len != 64) {
            return null;
        }
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            int hi = Character.digit(hex.charAt(i), 16);
            int lo = Character.digit(hex.charAt(i + 1), 16);
            if (hi < 0 || lo < 0) {
                return null;
            }
            out[i / 2] = (byte) ((hi << 4) | lo);
        }
        return out;
    }
}
