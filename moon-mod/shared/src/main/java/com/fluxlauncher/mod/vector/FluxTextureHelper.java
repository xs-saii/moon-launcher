package com.fluxlauncher.mod.vector;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.HashSet;
import java.util.Set;

/**
 * High-performance hardware texture filtering helper for Flux Client Vector Engine.
 * Automatically generates OpenGL mipmaps and applies bilinear/trilinear filtering
 * (GL_LINEAR_MIPMAP_LINEAR) so high-resolution 512x512 icons and logos render with
 * retinal sharpness and zero pixelation or aliased stair-stepping when scaled down.
 */
public final class FluxTextureHelper {

    private FluxTextureHelper() {}

    private static final Set<Integer> FILTERED_TEXTURES = new HashSet<>();

    public static int getSmoothTextureId(Identifier id) {
        if (id == null) return 0;
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null) return 0;
            TextureManager tm = mc.getTextureManager();
            if (tm == null) return 0;

            AbstractTexture tex = tm.getTexture(id);
            if (tex == null) {
                tm.registerTexture(id);
                tex = tm.getTexture(id);
            }
            if (tex != null && tex.getGlTexture() instanceof GlTexture glTex) {
                int glId = glTex.getGlId();
                if (glId > 0 && !FILTERED_TEXTURES.contains(glId)) {
                    try {
                        GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
                        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
                        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
                        FILTERED_TEXTURES.add(glId);
                    } catch (Throwable t) {
                        // Fallback to simple bilinear
                        try {
                            GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
                            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                            GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
                            FILTERED_TEXTURES.add(glId);
                        } catch (Throwable ignored) {}
                    }
                }
                return glId;
            }
        } catch (Throwable ignored) {}
        return 0;
    }
}
