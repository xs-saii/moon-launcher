package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * High-Definition Animated Cape & GIF Manager for Flux Client.
 * Generates 512x256 (80x128 per face) smooth animated capes and supports
 * high-quality bilinear-scaled animated .gif and .png custom capes.
 */
public final class FluxCapeManager {
    private FluxCapeManager() {}

    public static final String[] CAPE_NAMES = {
            "None", "Eclipse", "Nebula", "Crimson", "Aurora", "Matrix", "Celestial", "Inferno", "Custom GIF"
    };

    private static final int SHEET_W = 512;
    private static final int SHEET_H = 256;
    private static final int FACE_X0 = 8;   // 1 * 8
    private static final int FACE_Y0 = 8;   // 1 * 8
    private static final int FACE_W  = 80;  // 10 * 8
    private static final int FACE_H  = 128; // 16 * 8
    private static final int BACK_X0 = 96;  // 12 * 8

    public static final int CUSTOM_INDEX = 8;
    private static final Identifier[][] CAPE_FRAMES = new Identifier[CAPE_NAMES.length][];
    private static final int[] CAPE_DELAY_MS = { 100, 55, 60, 55, 60, 50, 55, 55, 75 };
    private static boolean initialized = false;
    private static String loadedCustomPath = "";

    public static void ensureInitialized() {
        if (initialized) return;
        initialized = true;
        try {
            generateAnimatedCape(1, "eclipse", 20);
            generateAnimatedCape(2, "nebula", 20);
            generateAnimatedCape(3, "crimson", 20);
            generateAnimatedCape(4, "aurora", 20);
            generateAnimatedCape(5, "matrix", 20);
            generateAnimatedCape(6, "celestial", 20);
            generateAnimatedCape(7, "inferno", 20);

            FluxConfig cfg = FluxConfigManager.get();
            if (cfg.customCapePath != null && !cfg.customCapePath.isEmpty()) {
                loadCustomCapeFile(new File(cfg.customCapePath));
            }
        } catch (Throwable t) {
            System.err.println("[FluxCapeManager] Init error: " + t.getMessage());
        }
    }

    public static Identifier getActiveCapeId() {
        ensureInitialized();
        FluxConfig cfg = FluxConfigManager.get();
        return getCapeId(cfg.selectedCape);
    }

    public static Identifier getCapeId(int idx) {
        ensureInitialized();
        if (idx <= 0 || idx >= CAPE_FRAMES.length) return null;
        if (idx == CUSTOM_INDEX && (CAPE_FRAMES[CUSTOM_INDEX] == null || CAPE_FRAMES[CUSTOM_INDEX].length == 0)) {
            FluxConfig cfg = FluxConfigManager.get();
            if (cfg.customCapePath != null && !cfg.customCapePath.isEmpty()) {
                File f = new File(cfg.customCapePath);
                if (f.exists() && f.isFile()) {
                    loadCustomCapeFile(f);
                }
            }
        }
        Identifier[] frames = CAPE_FRAMES[idx];
        if (frames == null || frames.length == 0) return null;
        if (frames.length == 1) return frames[0];
        int delay = Math.max(25, CAPE_DELAY_MS[idx]);
        int frame = (int) ((System.currentTimeMillis() / delay) % frames.length);
        return frames[frame];
    }

    public static void selectCape(int idx) {
        ensureInitialized();
        FluxConfig cfg = FluxConfigManager.get();
        cfg.selectedCape = Math.max(0, Math.min(CAPE_NAMES.length - 1, idx));
        FluxConfigManager.save();
        FluxCosmeticsSync.publishLocalCosmetics();
    }

    public static boolean loadCustomCapeFile(File file) {
        if (file == null || !file.exists() || !file.isFile()) return false;
        String lower = file.getName().toLowerCase();
        try {
            if (lower.endsWith(".gif")) {
                return loadAnimatedGif(file);
            } else {
                BufferedImage raw = ImageIO.read(file);
                if (raw != null) {
                    NativeImage img = mapBufferedToHdCape(raw);
                    NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> "Flux Custom Cape", img);
                    tex.upload();
                    Identifier id = Identifier.of("fluxmod", "textures/cape/custom_cape_0.png");
                    MinecraftClient.getInstance().getTextureManager().registerTexture(id, tex);
                    CAPE_FRAMES[CUSTOM_INDEX] = new Identifier[]{id};
                    CAPE_DELAY_MS[CUSTOM_INDEX] = 100;
                } else {
                    try (InputStream in = new FileInputStream(file)) {
                        NativeImage img = NativeImage.read(in);
                        NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> "Flux Custom Cape", img);
                        tex.upload();
                        Identifier id = Identifier.of("fluxmod", "textures/cape/custom_cape_0.png");
                        MinecraftClient.getInstance().getTextureManager().registerTexture(id, tex);
                        CAPE_FRAMES[CUSTOM_INDEX] = new Identifier[]{id};
                        CAPE_DELAY_MS[CUSTOM_INDEX] = 100;
                    }
                }
            }
            loadedCustomPath = file.getAbsolutePath();
            FluxConfig cfg = FluxConfigManager.get();
            cfg.customCapePath = loadedCustomPath;
            cfg.selectedCape = CUSTOM_INDEX;
            FluxConfigManager.save();
            FluxCosmeticsSync.publishLocalCosmetics();
            return true;
        } catch (Throwable t) {
            System.err.println("[FluxCapeManager] Failed loading custom cape: " + t.getMessage());
            return false;
        }
    }

    private static NativeImage mapBufferedToHdCape(BufferedImage src) {
        BufferedImage scaled = new BufferedImage(FACE_W, FACE_H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = scaled.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(src, 0, 0, FACE_W, FACE_H, null);
        g.dispose();

        NativeImage img = new NativeImage(NativeImage.Format.RGBA, SHEET_W, SHEET_H, false);
        fillCapeBase(img, SHEET_W, SHEET_H, 0xFF0C0C10);
        for (int py = 0; py < FACE_H; py++) {
            for (int px = 0; px < FACE_W; px++) {
                int argb = scaled.getRGB(px, py);
                img.setColorArgb(FACE_X0 + px, FACE_Y0 + py, argb);
                img.setColorArgb(BACK_X0 + px, FACE_Y0 + py, argb);
            }
        }
        return img;
    }

    private static boolean loadAnimatedGif(File file) throws Exception {
        Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
        if (!readers.hasNext()) return false;
        ImageReader reader = readers.next();
        List<Identifier> ids = new ArrayList<>();
        int avgDelay = 70;

        try (ImageInputStream iis = ImageIO.createImageInputStream(file)) {
            reader.setInput(iis, false);
            int count = reader.getNumImages(true);
            if (count <= 0) return false;

            int masterW = reader.getWidth(0);
            int masterH = reader.getHeight(0);
            BufferedImage canvas = new BufferedImage(masterW, masterH, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = canvas.createGraphics();
            int delaySum = 0;

            int maxFrames = Math.min(count, 64);
            for (int f = 0; f < maxFrames; f++) {
                BufferedImage raw = reader.read(f);
                IIOMetadata meta = reader.getImageMetadata(f);
                int ox = 0, oy = 0, delay = 70;
                String disposal = "none";

                if (meta != null) {
                    String fmt = meta.getNativeMetadataFormatName();
                    Node root = meta.getAsTree(fmt);
                    NodeList children = root.getChildNodes();
                    for (int i = 0; i < children.getLength(); i++) {
                        Node n = children.item(i);
                        if ("ImageDescriptor".equals(n.getNodeName())) {
                            NamedNodeMap attr = n.getAttributes();
                            if (attr.getNamedItem("imageLeftPosition") != null)
                                ox = Integer.parseInt(attr.getNamedItem("imageLeftPosition").getNodeValue());
                            if (attr.getNamedItem("imageTopPosition") != null)
                                oy = Integer.parseInt(attr.getNamedItem("imageTopPosition").getNodeValue());
                        } else if ("GraphicControlExtension".equals(n.getNodeName())) {
                            NamedNodeMap attr = n.getAttributes();
                            if (attr.getNamedItem("delayTime") != null) {
                                int d = Integer.parseInt(attr.getNamedItem("delayTime").getNodeValue()) * 10;
                                if (d >= 20) delay = d;
                            }
                            if (attr.getNamedItem("disposalMethod") != null) {
                                disposal = attr.getNamedItem("disposalMethod").getNodeValue();
                            }
                        }
                    }
                }
                delaySum += delay;

                if ("restoreToBackgroundColor".equals(disposal) && f == 0) {
                    g.setComposite(AlphaComposite.Clear);
                    g.fillRect(0, 0, masterW, masterH);
                    g.setComposite(AlphaComposite.SrcOver);
                }
                g.drawImage(raw, ox, oy, null);

                NativeImage img = mapBufferedToHdCape(canvas);
                final int frameIdx = f;
                NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> "Flux GIF Cape " + frameIdx, img);
                tex.upload();
                Identifier id = Identifier.of("fluxmod", "textures/cape/custom_gif_" + f + ".png");
                MinecraftClient.getInstance().getTextureManager().registerTexture(id, tex);
                ids.add(id);

                if ("restoreToBackgroundColor".equals(disposal)) {
                    g.setComposite(AlphaComposite.Clear);
                    g.fillRect(ox, oy, raw.getWidth(), raw.getHeight());
                    g.setComposite(AlphaComposite.SrcOver);
                }
            }
            g.dispose();
            avgDelay = Math.max(30, delaySum / maxFrames);
        } finally {
            reader.dispose();
        }

        if (ids.isEmpty()) return false;
        CAPE_FRAMES[CUSTOM_INDEX] = ids.toArray(new Identifier[0]);
        CAPE_DELAY_MS[CUSTOM_INDEX] = avgDelay;
        loadedCustomPath = file.getAbsolutePath();
        FluxConfig cfg = FluxConfigManager.get();
        cfg.customCapePath = loadedCustomPath;
        cfg.selectedCape = CUSTOM_INDEX;
        FluxConfigManager.save();
        FluxCosmeticsSync.publishLocalCosmetics();
        return true;
    }

    private static void generateAnimatedCape(int index, String name, int frameCount) {
        Identifier[] frames = new Identifier[frameCount];
        for (int f = 0; f < frameCount; f++) {
            float phase = (float) f / frameCount;
            NativeImage img = new NativeImage(NativeImage.Format.RGBA, SHEET_W, SHEET_H, false);
            fillCapeBase(img, SHEET_W, SHEET_H, 0xFF0C0C10);

            for (int py = 0; py < FACE_H; py++) {
                float ny = py / (float) (FACE_H - 1);
                for (int px = 0; px < FACE_W; px++) {
                    float nx = px / (float) (FACE_W - 1);
                    int argb = switch (name) {
                        case "eclipse"   -> sampleEclipse(nx, ny, phase);
                        case "nebula"    -> sampleNebula(nx, ny, phase);
                        case "crimson"   -> sampleCrimson(nx, ny, phase);
                        case "aurora"    -> sampleAurora(nx, ny, phase);
                        case "celestial" -> sampleCelestial(nx, ny, phase);
                        case "inferno"   -> sampleInferno(nx, ny, phase);
                        default          -> sampleMatrix(px, py, f, frameCount);
                    };
                    if (px < 2 || px >= FACE_W - 2 || py < 2 || py >= FACE_H - 2) {
                        argb = blend(argb, 0xFF08080A, 0.45f);
                    }
                    img.setColorArgb(FACE_X0 + px, FACE_Y0 + py, argb);
                    img.setColorArgb(BACK_X0 + px, FACE_Y0 + py, argb);
                }
            }

            final int frameIdx = f;
            NativeImageBackedTexture tex = new NativeImageBackedTexture(() -> "Flux Cape " + name + " " + frameIdx, img);
            tex.upload();
            Identifier id = Identifier.of("fluxmod", "textures/cape/" + name + "_" + f + ".png");
            MinecraftClient.getInstance().getTextureManager().registerTexture(id, tex);
            frames[f] = id;
        }
        CAPE_FRAMES[index] = frames;
    }

    private static void fillCapeBase(NativeImage img, int w, int h, int col) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                img.setColorArgb(x, y, col);
            }
        }
    }

    private static int sampleEclipse(float nx, float ny, float phase) {
        float dx = (nx - 0.5f);
        float dy = (ny - 0.44f) * 1.6f;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        float angle = (float) Math.atan2(dy, dx) + phase * (float) (Math.PI * 2.0);
        float ring = (float) Math.exp(-Math.pow((dist - 0.27f) * 16.0f, 2));
        float innerHalo = (float) Math.exp(-Math.pow((dist - 0.20f) * 12.0f, 2)) * 0.45f;
        float sweep = 0.55f + 0.45f * (float) Math.sin(angle * 2.0f);
        float glow = ring * sweep + innerHalo;
        float stars = Math.max(0f, (float) Math.sin(nx * 47f + ny * 61f) * (float) Math.cos(phase * 6.283f + nx * 23f) - 0.84f) * 7.0f;
        int r = clamp255(10 + glow * 235 + stars * 190);
        int g = clamp255(10 + glow * 238 + stars * 195);
        int b = clamp255(16 + glow * 248 + stars * 215);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private static int sampleNebula(float nx, float ny, float phase) {
        float t = phase * (float) (Math.PI * 2.0);
        float w1 = (float) Math.sin(nx * 5.0f + t) * (float) Math.cos(ny * 4.0f - t);
        float w2 = (float) Math.sin((nx + ny) * 6.5f + t * 2.0f);
        float w3 = (float) Math.cos((nx * 2.0f - ny * 3.0f) * 4.0f - t);
        float cloud = 0.48f + 0.22f * w1 + 0.18f * w2 + 0.12f * w3;
        float star = Math.max(0f, (float) Math.sin(nx * 43f + ny * 71f) * (float) Math.sin(t + nx * 19f) - 0.86f) * 8.0f;
        int r = clamp255(14 + cloud * 148 + star * 225);
        int g = clamp255(10 + cloud * 72 + star * 225);
        int b = clamp255(36 + cloud * 208 + star * 240);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private static int sampleCrimson(float nx, float ny, float phase) {
        float t = phase * (float) (Math.PI * 2.0);
        float rise = (ny + phase) % 1.0f;
        float wave = 0.5f + 0.5f * (float) Math.sin(nx * 8.5f + rise * 6.283f + (float) Math.cos(t));
        float ember = Math.max(0f, (float) Math.sin(nx * 31f + ny * 47f - t * 2f) - 0.88f) * 6.5f;
        float heat = (1.0f - ny * 0.50f) * wave;
        int r = clamp255(18 + heat * 230 + ember * 220);
        int g = clamp255(6 + Math.max(0f, heat - 0.35f) * 145 + ember * 120);
        int b = clamp255(10 + Math.max(0f, heat - 0.65f) * 85);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private static int sampleAurora(float nx, float ny, float phase) {
        float t = phase * (float) (Math.PI * 2.0);
        float curtain = 0.5f + 0.5f * (float) Math.sin(nx * 9.0f + t + (float) Math.sin(ny * 3.5f - t));
        float ribbon = 0.5f + 0.5f * (float) Math.cos(nx * 5.0f - t + ny * 4.0f);
        float fade = (float) Math.sin(ny * Math.PI);
        float v = (curtain * 0.7f + ribbon * 0.3f) * fade;
        int r = clamp255(8 + v * 65);
        int g = clamp255(16 + v * 224);
        int b = clamp255(28 + v * 195);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private static int sampleCelestial(float nx, float ny, float phase) {
        float dx = nx - 0.5f;
        float dy = (ny - 0.45f) * 1.55f;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        float ang = (float) Math.atan2(dy, dx) + phase * (float) (Math.PI * 2.0);
        float outerRing = (float) Math.exp(-Math.pow((dist - 0.34f) * 18.0f, 2));
        float innerRing = (float) Math.exp(-Math.pow((dist - 0.17f) * 22.0f, 2));
        float rays = (0.5f + 0.5f * (float) Math.cos(ang * 4.0f)) * (float) Math.exp(-dist * 3.2f);
        float star = Math.max(0f, (float) Math.sin(nx * 53f + ny * 79f) * (float) Math.cos(phase * 6.283f + ny * 29f) - 0.85f) * 7.5f;
        float gold = outerRing * 0.9f + innerRing * 0.8f + rays * 0.65f;
        int r = clamp255(10 + gold * 238 + star * 210);
        int g = clamp255(12 + gold * 198 + star * 205);
        int b = clamp255(28 + gold * 115 + star * 235);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private static int sampleInferno(float nx, float ny, float phase) {
        float t = phase * (float) (Math.PI * 2.0);
        float swirl = (float) Math.sin(nx * 7.0f + (float) Math.sin(ny * 5.0f - t) + t);
        float core = Math.max(0f, 1.0f - Math.abs(nx - 0.5f) * 2.2f) * (1.0f - ny * 0.4f);
        float flame = clamp01(0.45f + 0.35f * swirl + 0.35f * core);
        float sparks = Math.max(0f, (float) Math.sin(nx * 39f - t * 2f) * (float) Math.cos(ny * 51f + t * 3f) - 0.87f) * 7.0f;
        int r = clamp255(18 + flame * 235 + sparks * 240);
        int g = clamp255(6 + (float) Math.pow(flame, 1.8) * 165f + sparks * 170f);
        int b = clamp255(6 + (float) Math.pow(flame, 3.0) * 85f + sparks * 60f);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static int sampleMatrix(int px, int py, int frame, int totalFrames) {
        int col = px / 4;
        int colSeed = (col * 7 + 3) % 11;
        int dropY = ((frame * 7 + colSeed * 11) % FACE_H);
        int dist = (dropY - py + FACE_H) % FACE_H;
        float trail = dist < 4 ? 1.0f : (dist < 40 ? (1.0f - dist / 40.0f) * 0.65f : 0.0f);
        int c = clamp255(14 + trail * 238);
        return (0xFF << 24) | (c << 16) | (c << 8) | clamp255(c + 6);
    }

    private static int blend(int c1, int c2, float t) {
        int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        int r = clamp255(r1 + (r2 - r1) * t);
        int g = clamp255(g1 + (g2 - g1) * t);
        int b = clamp255(b1 + (b2 - b1) * t);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private static int clamp255(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }
}
