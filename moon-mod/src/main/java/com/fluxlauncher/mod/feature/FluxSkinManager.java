package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.player.PlayerSkinType;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

/**
 * Native Offline Skin & Skin Changer Support for Flux Client.
 * Loads custom skin PNGs directly into OpenGL memory as a native dynamic texture
 * and supports runtime switching, slim/classic model toggle, and reset.
 */
public class FluxSkinManager {
    private static SkinTextures cachedSkin = null;
    private static boolean attemptedLoad = false;
    private static volatile String activeSkinFilePath = "";
    private static final Identifier OFFLINE_SKIN_ID = Identifier.of("fluxmod", "textures/skin/flux_offline_skin.png");

    public static boolean hasCustomSkin() {
        if (!attemptedLoad) {
            loadSkin();
        }
        return cachedSkin != null;
    }

    public static SkinTextures getCustomSkin() {
        if (!attemptedLoad) {
            loadSkin();
        }
        return cachedSkin;
    }

    public static Identifier getCustomSkinId() {
        return hasCustomSkin() ? OFFLINE_SKIN_ID : null;
    }

    public static String getActiveSkinFilePath() {
        return activeSkinFilePath != null ? activeSkinFilePath : "";
    }

    public static synchronized void resetSkin() {
        cachedSkin = null;
        attemptedLoad = true;
        FluxConfig cfg = FluxConfigManager.get();
        cfg.customSkinPath = "";
        FluxConfigManager.save();
        FluxCosmeticsSync.publishLocalCosmetics();
    }

    public static synchronized void setSlim(boolean slim) {
        FluxConfig cfg = FluxConfigManager.get();
        cfg.customSkinSlim = slim;
        FluxConfigManager.save();
        if (cachedSkin != null) {
            cachedSkin = new SkinTextures(
                    cachedSkin.body(),
                    cachedSkin.cape(),
                    cachedSkin.elytra(),
                    slim ? PlayerSkinType.SLIM : PlayerSkinType.WIDE,
                    true
            );
        }
        FluxCosmeticsSync.publishLocalCosmetics();
    }

    public static synchronized void loadSkin() {
        attemptedLoad = true;
        FluxConfig cfg = FluxConfigManager.get();

        // Always prefer instance flux_skin.png copied by launcher if it exists and is newer (or no custom skin set)
        File def = new File("flux_skin.png");
        File cfgFile = (cfg.customSkinPath != null && !cfg.customSkinPath.isEmpty()) ? new File(cfg.customSkinPath) : null;
        boolean cfgExists = cfgFile != null && cfgFile.exists() && cfgFile.isFile();
        boolean defExists = def.exists() && def.isFile();

        if (defExists && (!cfgExists || def.lastModified() >= cfgFile.lastModified())) {
            if (loadSkinFromFile(def, false)) {
                return;
            }
        }
        if (cfgExists && loadSkinFromFile(cfgFile, false)) {
            return;
        }

        // Fallback: check ~/.fluxlauncher/skins/<username>.png and ~/.moonlauncher/skins/<username>.png
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc != null && mc.getSession() != null && mc.getSession().getUsername() != null) {
                String uname = mc.getSession().getUsername().trim().toLowerCase().replaceAll("[^a-z0-9_]", "_");
                String home = System.getProperty("user.home");
                File[] candidates = {
                        new File(home + File.separator + ".fluxlauncher" + File.separator + "skins" + File.separator + uname + ".png"),
                        new File(home + File.separator + ".moonlauncher" + File.separator + "skins" + File.separator + uname + ".png")
                };
                for (File c : candidates) {
                    if (c.exists() && c.isFile() && loadSkinFromFile(c, false)) {
                        return;
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    public static synchronized boolean loadSkinFromFile(File skinFile) {
        return loadSkinFromFile(skinFile, true);
    }

    private static synchronized boolean loadSkinFromFile(File skinFile, boolean persist) {
        try {
            if (skinFile == null || !skinFile.exists() || !skinFile.isFile()) {
                return false;
            }

            try (InputStream in = new FileInputStream(skinFile)) {
                NativeImage raw = NativeImage.read(in);
                NativeImage image = normalizeSkinTo64x64(raw);
                if (image != raw) {
                    raw.close();
                }

                FluxConfig cfg = FluxConfigManager.get();
                boolean isSlim = cfg.customSkinSlim;
                if (persist && image.getHeight() >= 64 && image.getWidth() >= 64) {
                    int pixel = image.getColorArgb(54, 20);
                    int alpha = (pixel >> 24) & 0xFF;
                    isSlim = (alpha == 0);
                    cfg.customSkinSlim = isSlim;
                }

                final boolean finalSlim = isSlim;
                final MinecraftClient client = MinecraftClient.getInstance();
                // Persist a per-username normalized 64x64 copy so shared instances never overwrite each other's skin
                try {
                    String uname = (client != null && client.getSession() != null && client.getSession().getUsername() != null)
                            ? client.getSession().getUsername().trim().toLowerCase().replaceAll("[^a-z0-9_]", "_")
                            : "default";
                    java.nio.file.Path skinsDir = java.nio.file.Paths.get(System.getProperty("user.home"), ".fluxlauncher", "skins");
                    java.nio.file.Files.createDirectories(skinsDir);
                    java.nio.file.Path perUserFile = skinsDir.resolve(uname + ".png");
                    image.writeTo(perUserFile);
                    activeSkinFilePath = perUserFile.toAbsolutePath().toString();
                } catch (Throwable ignored) {
                    activeSkinFilePath = skinFile.getAbsolutePath();
                }

                Runnable uploadTask = () -> {
                    NativeImageBackedTexture dynamicTexture = new NativeImageBackedTexture(() -> "Flux Offline Skin", image);
                    dynamicTexture.upload();
                    client.getTextureManager().registerTexture(OFFLINE_SKIN_ID, dynamicTexture);

                    PlayerSkinType skinType = finalSlim ? PlayerSkinType.SLIM : PlayerSkinType.WIDE;
                    cachedSkin = new SkinTextures(
                            new AssetInfo.SkinAssetInfo(OFFLINE_SKIN_ID, null),
                            null,
                            null,
                            skinType,
                            true
                    );
                };

                if (client.isOnThread()) {
                    uploadTask.run();
                } else {
                    client.execute(uploadTask);
                }

                attemptedLoad = true;
                if (persist) {
                    cfg.customSkinPath = activeSkinFilePath;
                    FluxConfigManager.save();
                }
                FluxCosmeticsSync.publishLocalCosmetics();
                return true;
            }
        } catch (Throwable t) {
            System.err.println("[FluxSkinManager] Failed to load skin: " + t.getMessage());
            return false;
        }
    }

    /**
     * Normalizes 64x32 legacy skins and HD skins (e.g. 128x128) to standard 64x64
     * so both Minecraft 1.21.11 and the 3D live preview render every skin cleanly.
     */
    public static NativeImage normalizeSkinTo64x64(NativeImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w == 64 && h == 64) return src;

        NativeImage dst = new NativeImage(NativeImage.Format.RGBA, 64, 64, false);
        if (w == 64 && h == 32) {
            for (int y = 0; y < 32; y++) {
                for (int x = 0; x < 64; x++) {
                    dst.setColorArgb(x, y, src.getColorArgb(x, y));
                }
            }
            // Copy right leg (0,16..16,32) to left leg (16,48..32,64) & right arm (40,16..56,32) to left arm (32,48..48,64)
            copyRegion(src, dst, 0, 16, 16, 48, 16, 16);
            copyRegion(src, dst, 40, 16, 32, 48, 16, 16);
            return dst;
        }

        for (int y = 0; y < 64; y++) {
            int sy = Math.min(h - 1, (y * h) / 64);
            for (int x = 0; x < 64; x++) {
                int sx = Math.min(w - 1, (x * w) / 64);
                dst.setColorArgb(x, y, src.getColorArgb(sx, sy));
            }
        }
        return dst;
    }

    private static void copyRegion(NativeImage src, NativeImage dst, int sx0, int sy0, int dx0, int dy0, int rw, int rh) {
        for (int y = 0; y < rh; y++) {
            for (int x = 0; x < rw; x++) {
                dst.setColorArgb(dx0 + x, dy0 + y, src.getColorArgb(sx0 + x, sy0 + y));
            }
        }
    }
}
