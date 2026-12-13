package com.fluxlauncher.mod.feature;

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
 * Native Offline Skin Support for Flux Client.
 * Loads the user's custom skin directly from flux_skin.png into OpenGL memory
 * as a native dynamic texture, bypassing all resource packs and options.txt tampering
 * to guarantee zero startup crashes and 100% offline skin rendering.
 */
public class FluxSkinManager {
    private static SkinTextures cachedSkin = null;
    private static boolean attemptedLoad = false;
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

    public static synchronized void loadSkin() {
        attemptedLoad = true;
        try {
            File skinFile = new File("flux_skin.png");
            if (!skinFile.exists() || !skinFile.isFile()) {
                return;
            }

            try (InputStream in = new FileInputStream(skinFile)) {
                NativeImage image = NativeImage.read(in);
                boolean isSlim = false;
                if (image.getHeight() >= 64 && image.getWidth() >= 64) {
                    // Check alpha of right arm layer pixel (54, 20) for slim (Alex) model
                    int pixel = image.getColorArgb(54, 20);
                    int alpha = (pixel >> 24) & 0xFF;
                    if (alpha == 0) {
                        isSlim = true;
                    }
                }

                NativeImageBackedTexture dynamicTexture = new NativeImageBackedTexture(() -> "Flux Offline Skin", image);
                dynamicTexture.upload();
                
                // Register under main offline skin ID and aliases so render engines never miss it
                MinecraftClient client = MinecraftClient.getInstance();
                client.getTextureManager().registerTexture(OFFLINE_SKIN_ID, dynamicTexture);
                client.getTextureManager().registerTexture(Identifier.of("fluxmod", "textures/textures/skin/flux_offline_skin.png.png"), dynamicTexture);
                client.getTextureManager().registerTexture(Identifier.of("fluxmod", "textures/skin/flux_offline_skin"), dynamicTexture);

                PlayerSkinType skinType = isSlim ? PlayerSkinType.SLIM : PlayerSkinType.WIDE;
                cachedSkin = new SkinTextures(
                        new AssetInfo.SkinAssetInfo(OFFLINE_SKIN_ID, null),
                        null,
                        null,
                        skinType,
                        true
                );
            }
        } catch (Throwable t) {
            System.err.println("[FluxSkinManager] Failed to load offline skin: " + t.getMessage());
            t.printStackTrace();
            cachedSkin = null;
        }
    }
}
