package com.fluxlauncher.mod.vector;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.GlTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * High-performance hardware texture filtering helper for Flux Client Vector Engine.
 * Loads fluxmod assets directly via STBImage with full mipmap chains (GL_LINEAR_MIPMAP_LINEAR)
 * so logos and icons are smooth at every scale, while keeping skins/capes crisp with GL_NEAREST.
 */
public final class FluxTextureHelper {

    private FluxTextureHelper() {}

    private static final Set<Integer> FILTERED_TEXTURES = new HashSet<>();
    private static final Set<Integer> PIXEL_TEXTURES = new HashSet<>();
    private static final Map<String, Integer> DIRECT_MIPMAP_CACHE = new HashMap<>();

    private static final Map<String, Integer> DIRECT_PIXEL_CACHE = new HashMap<>();

    public static int getPixelTextureId(Identifier id) {
        if (id == null) return 0;
        // Direct STBImage GL_NEAREST load for bundled minecraft/fluxmod static textures
        // so TextureManager.getTexture() never hands back the magenta MissingTextureSprite.
        String path = id.getPath();
        if ("minecraft".equals(id.getNamespace()) && path.contains("entity/player/")) {
            String key = id.toString();
            Integer cached = DIRECT_PIXEL_CACHE.get(key);
            if (cached != null && cached != 0) return cached;
            if (!DIRECT_PIXEL_CACHE.containsKey(key)) {
                String resPath = path;
                if (!resPath.startsWith("textures/")) resPath = "textures/" + resPath;
                if (!resPath.endsWith(".png")) resPath = resPath + ".png";
                int directId = loadNearestFromClasspath("/assets/minecraft/" + resPath);
                if (directId == 0) {
                    directId = loadNearestFromClasspath("/assets/minecraft/textures/entity/player/wide/steve.png");
                }
                DIRECT_PIXEL_CACHE.put(key, directId);
                if (directId != 0) return directId;
            }
        } else if ("fluxmod".equals(id.getNamespace()) && !path.startsWith("textures/cape/") && !path.startsWith("textures/skin/")) {
            String key = id.toString();
            Integer cached = DIRECT_PIXEL_CACHE.get(key);
            if (cached != null && cached != 0) return cached;
            if (!DIRECT_PIXEL_CACHE.containsKey(key)) {
                int directId = loadNearestFromClasspath("/assets/" + id.getNamespace() + "/" + path);
                DIRECT_PIXEL_CACHE.put(key, directId);
                if (directId != 0) return directId;
            }
        }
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
                if (glId > 0 && !PIXEL_TEXTURES.contains(glId)) {
                    int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                    try {
                        GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
                        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                        PIXEL_TEXTURES.add(glId);
                    } catch (Throwable ignored) {
                    } finally {
                        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
                    }
                }
                return glId;
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    public static int getSmoothTextureId(Identifier id) {
        if (id == null) return 0;

        // Direct STBImage mipmapped load for bundled fluxmod UI assets (skip dynamic runtime cape/skin textures)
        if ("fluxmod".equals(id.getNamespace()) && !id.getPath().startsWith("textures/cape/") && !id.getPath().startsWith("textures/skin/")) {
            String key = id.toString();
            Integer cached = DIRECT_MIPMAP_CACHE.get(key);
            if (cached != null && cached != 0) return cached;
            if (!DIRECT_MIPMAP_CACHE.containsKey(key)) {
                int directId = loadMipmappedFromClasspath("/assets/" + id.getNamespace() + "/" + id.getPath());
                DIRECT_MIPMAP_CACHE.put(key, directId);
                if (directId != 0) return directId;
            }
        }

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
                    int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                    try {
                        // Minecraft 1.21.11 GlTextures allocate 1 mip level; use GL_LINEAR without glGenerateMipmap
                        // so dynamic NativeImageBackedTextures (animated capes/skins) never become mipmap-incomplete or flicker.
                        GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
                        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                        FILTERED_TEXTURES.add(glId);
                    } catch (Throwable ignored) {
                    } finally {
                        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
                    }
                }
                return glId;
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    private static int loadNearestFromClasspath(String resourcePath) {
        try (InputStream is = FluxTextureHelper.class.getResourceAsStream(resourcePath)) {
            if (is == null) return 0;
            byte[] bytes = is.readAllBytes();
            ByteBuffer buf = BufferUtils.createByteBuffer(bytes.length);
            buf.put(bytes);
            buf.flip();

            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer w = stack.mallocInt(1);
                IntBuffer h = stack.mallocInt(1);
                IntBuffer comp = stack.mallocInt(1);
                STBImage.stbi_set_flip_vertically_on_load(false);
                ByteBuffer pixels = STBImage.stbi_load_from_memory(buf, w, h, comp, 4);
                if (pixels == null) return 0;

                int prevRowLen = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
                int prevSkipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
                int prevSkipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
                int prevAlign = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);

                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);

                int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                int tex = GL11.glGenTextures();
                try {
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                    GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w.get(0), h.get(0), 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                } finally {
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
                }

                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, prevRowLen);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, prevSkipRows);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, prevSkipPixels);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, prevAlign);

                STBImage.stbi_image_free(pixels);
                return tex;
            }
        } catch (Throwable ignored) {}
        return 0;
    }

    private static int loadMipmappedFromClasspath(String resourcePath) {
        try (InputStream is = FluxTextureHelper.class.getResourceAsStream(resourcePath)) {
            if (is == null) return 0;
            byte[] bytes = is.readAllBytes();
            ByteBuffer buf = BufferUtils.createByteBuffer(bytes.length);
            buf.put(bytes);
            buf.flip();

            try (MemoryStack stack = MemoryStack.stackPush()) {
                IntBuffer w = stack.mallocInt(1);
                IntBuffer h = stack.mallocInt(1);
                IntBuffer comp = stack.mallocInt(1);
                STBImage.stbi_set_flip_vertically_on_load(false);
                ByteBuffer pixels = STBImage.stbi_load_from_memory(buf, w, h, comp, 4);
                if (pixels == null) return 0;

                int prevRowLen = GL11.glGetInteger(GL11.GL_UNPACK_ROW_LENGTH);
                int prevSkipRows = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_ROWS);
                int prevSkipPixels = GL11.glGetInteger(GL11.GL_UNPACK_SKIP_PIXELS);
                int prevAlign = GL11.glGetInteger(GL11.GL_UNPACK_ALIGNMENT);

                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);

                int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                int tex = GL11.glGenTextures();
                try {
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
                    GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                    GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w.get(0), h.get(0), 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                    GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
                } finally {
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
                }

                GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, prevRowLen);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, prevSkipRows);
                GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, prevSkipPixels);
                GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, prevAlign);

                STBImage.stbi_image_free(pixels);
                return tex;
            }
        } catch (Throwable ignored) {}
        return 0;
    }
}
