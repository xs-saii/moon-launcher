package com.fluxlauncher.mod.feature;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * High-quality 1-1 Elytra wingtip contrail ribbon.
 * Uses the exact ElytraEntityModel matrix-stack transform with elytratrails'
 * VANILLA_LEFT_WING_TIP / VANILLA_RIGHT_WING_TIP constants, camera-facing billboarded
 * ribbon normals, dual-layer volumetric core + soft outer haze, and time-based vortex fade.
 */
public final class ElytraEffectsManager {
    private ElytraEffectsManager() {}

    public static final Vec3d VANILLA_LEFT_WING_TIP = new Vec3d(-11.0 / 16.0, 21.0 / 16.0, 3.0 / 16.0);
    public static final Vec3d VANILLA_RIGHT_WING_TIP = new Vec3d(11.0 / 16.0, 21.0 / 16.0, 3.0 / 16.0);

    public static final class TrailPoint {
        public final double x;
        public final double y;
        public final double z;
        public final long timeMs;

        public TrailPoint(double x, double y, double z, long timeMs) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.timeMs = timeMs;
        }
    }

    private static final Deque<TrailPoint> LEFT_TRAIL = new ArrayDeque<>();
    private static final Deque<TrailPoint> RIGHT_TRAIL = new ArrayDeque<>();
    private static final Identifier WHITE_TEX = Identifier.of("fluxmod", "textures/accessory/white.png");
    private static volatile boolean whiteTexRegistered = false;
    private static final double MIN_SAMPLE_DIST_SQ = 0.09 * 0.09;

    private static Identifier getWhiteTex() {
        if (!whiteTexRegistered) {
            whiteTexRegistered = true;
            try {
                NativeImage img = new NativeImage(NativeImage.Format.RGBA, 1, 1, false);
                img.setColorArgb(0, 0, 0xFFFFFFFF);
                MinecraftClient.getInstance().getTextureManager().registerTexture(
                        WHITE_TEX, new NativeImageBackedTexture(() -> "Moon Trail White", img));
            } catch (Throwable ignored) {}
        }
        return WHITE_TEX;
    }

    public static void clear() {
        LEFT_TRAIL.clear();
        RIGHT_TRAIL.clear();
    }

    public static void tick(MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) {
            clear();
            return;
        }
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || cfg.elytraEffects == null || !cfg.elytraEffects.enabled || !client.player.isGliding()) {
            if (!LEFT_TRAIL.isEmpty() || !RIGHT_TRAIL.isEmpty()) {
                clear();
            }
        }
    }

    private static Vec3d transformPoint(Matrix4f mat, Vec3d local) {
        Vector4f v = new Vector4f((float) local.x, (float) local.y, (float) local.z, 1.0f);
        v.mul(mat);
        return new Vec3d(v.x(), v.y(), v.z());
    }

    private static void pushSample(Deque<TrailPoint> trail, Vec3d worldPos, long now, int maxLen, long maxAgeMs) {
        TrailPoint sample = new TrailPoint(worldPos.x, worldPos.y, worldPos.z, now);
        if (trail.isEmpty()) {
            trail.addLast(sample);
            return;
        }
        // Evict naturally aged points for smooth vortex dissipation
        while (trail.size() > 1 && now - trail.peekFirst().timeMs > maxAgeMs) {
            trail.removeFirst();
        }
        TrailPoint last = trail.peekLast();
        double dx = worldPos.x - last.x;
        double dy = worldPos.y - last.y;
        double dz = worldPos.z - last.z;
        if (dx * dx + dy * dy + dz * dz >= MIN_SAMPLE_DIST_SQ) {
            trail.addLast(sample);
            while (trail.size() > maxLen) {
                trail.removeFirst();
            }
        } else {
            // Live-snap the tip directly to the wing corner every frame (zero gap)
            trail.pollLast();
            trail.addLast(sample);
        }
    }

    public static void renderRibbon(MatrixStack matrices, OrderedRenderCommandQueue queue, PlayerEntityRenderState state) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || state == null || state.id != mc.player.getId()) return;
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || cfg.elytraEffects == null || !cfg.elytraEffects.enabled) return;
        if (!mc.player.isGliding()) return;

        Vec3d camPos = mc.gameRenderer.getCamera().getCameraPos();
        float sneakY = (state.isInSneakingPose ? 3.0f : 0.0f) / 16.0f;

        // Exact ElytraFeatureRenderer + ElytraEntityModel transform stack
        matrices.push();
        matrices.translate(0.0f, 0.0f, 0.125f);

        matrices.push();
        matrices.translate(5.0f / 16.0f, sneakY, 0.0f);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(state.leftWingRoll));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(state.leftWingYaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(state.leftWingPitch));
        Vec3d leftTipWorld = transformPoint(matrices.peek().getPositionMatrix(), VANILLA_LEFT_WING_TIP).add(camPos);
        matrices.pop();

        matrices.push();
        matrices.translate(-5.0f / 16.0f, sneakY, 0.0f);
        matrices.multiply(RotationAxis.POSITIVE_Z.rotation(-state.leftWingRoll));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotation(-state.leftWingYaw));
        matrices.multiply(RotationAxis.POSITIVE_X.rotation(state.leftWingPitch));
        Vec3d rightTipWorld = transformPoint(matrices.peek().getPositionMatrix(), VANILLA_RIGHT_WING_TIP).add(camPos);
        matrices.pop();

        matrices.pop();

        long now = System.currentTimeMillis();
        // Generous long contrail length (default 72 -> 144 samples ~= 13+ blocks; max 260)
        int maxLen = Math.max(48, Math.min(260, cfg.elytraEffects.trailLength * 2));
        long maxAgeMs = 1600L + (long) maxLen * 14L;

        pushSample(LEFT_TRAIL, leftTipWorld, now, maxLen, maxAgeMs);
        pushSample(RIGHT_TRAIL, rightTipWorld, now, maxLen, maxAgeMs);

        if (LEFT_TRAIL.size() < 2 && RIGHT_TRAIL.size() < 2) return;

        final List<TrailPoint> leftPts = new ArrayList<>(LEFT_TRAIL);
        final List<TrailPoint> rightPts = new ArrayList<>(RIGHT_TRAIL);
        final double px = state.x;
        final double py = state.y;
        final double pz = state.z;
        final double cx = camPos.x;
        final double cy = camPos.y;
        final double cz = camPos.z;
        final float maxAlpha = Math.max(0.1f, Math.min(1.0f, cfg.elytraEffects.opacity));
        final int baseColor = cfg.elytraEffects.rainbow ? computeRainbowColor(now) : (cfg.elytraEffects.trailColor & 0xFFFFFF);
        final int r = (baseColor >> 16) & 0xFF;
        final int g = (baseColor >> 8) & 0xFF;
        final int b = baseColor & 0xFF;

        MatrixStack worldMatrices = new MatrixStack();
        worldMatrices.translate(px - cx, py - cy, pz - cz);
        queue.submitCustom(worldMatrices, RenderLayers.entityTranslucentEmissive(getWhiteTex()), (entry, vc) -> {
            // Layer 1: Soft wide outer haze (realistic vapor dispersion)
            emitBillboardRibbon(vc, entry, leftPts, px, py, pz, cx, cy, cz, r, g, b, maxAlpha * 0.28f, 2.25f, now, maxAgeMs);
            emitBillboardRibbon(vc, entry, rightPts, px, py, pz, cx, cy, cz, r, g, b, maxAlpha * 0.28f, 2.25f, now, maxAgeMs);
            // Layer 2: Crisp bright inner contrail core
            emitBillboardRibbon(vc, entry, leftPts, px, py, pz, cx, cy, cz, r, g, b, maxAlpha, 1.0f, now, maxAgeMs);
            emitBillboardRibbon(vc, entry, rightPts, px, py, pz, cx, cy, cz, r, g, b, maxAlpha, 1.0f, now, maxAgeMs);
        });
    }

    private static void emitBillboardRibbon(VertexConsumer vc, MatrixStack.Entry entry, List<TrailPoint> pts,
                                            double ox, double oy, double oz,
                                            double camX, double camY, double camZ,
                                            int r, int g, int b, float maxAlpha, float widthScale,
                                            long now, long maxAgeMs) {
        int n = pts.size();
        if (n < 2) return;
        int fullBright = 0xF000F0;
        float invN = 1.0f / (float) (n - 1);
        float invMaxAge = 1.0f / (float) maxAgeMs;

        float prevPx = 0f, prevPy = 0f, prevPz = 0f;
        float prevSx = 0f, prevSy = 0f, prevSz = 0f;
        float prevT = 0f;
        int prevA = 0;

        for (int i = 0; i < n; i++) {
            TrailPoint cur = pts.get(i);
            TrailPoint pPrev = pts.get(Math.max(0, i - 1));
            TrailPoint pNext = pts.get(Math.min(n - 1, i + 1));

            double tx = pNext.x - pPrev.x;
            double ty = pNext.y - pPrev.y;
            double tz = pNext.z - pPrev.z;
            double tLen = Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tLen < 1e-5) {
                tx = 0.0; ty = 0.0; tz = 1.0;
            } else {
                tx /= tLen; ty /= tLen; tz /= tLen;
            }

            double vx = camX - cur.x;
            double vy = camY - cur.y;
            double vz = camZ - cur.z;
            double sideX = ty * vz - tz * vy;
            double sideY = tz * vx - tx * vz;
            double sideZ = tx * vy - ty * vx;
            double sLen = Math.sqrt(sideX * sideX + sideY * sideY + sideZ * sideZ);
            if (sLen < 1e-5) {
                sideX = 0.0; sideY = 1.0; sideZ = 0.0;
            } else {
                sideX /= sLen; sideY /= sLen; sideZ /= sLen;
            }

            float t = i * invN;
            float ageFade = 1.0f - Math.min(1.0f, Math.max(0.0f, (now - cur.timeMs) * invMaxAge));
            float smoothT = (float) Math.pow(t, 1.25);
            float halfW = (0.010f + 0.056f * (float) Math.sin(Math.min(1.0f, t * 1.15f) * (Math.PI * 0.5))) * widthScale;
            int curA = Math.max(0, Math.min(255, Math.round(maxAlpha * smoothT * ageFade * 255f)));

            float curPx = (float) (cur.x - ox);
            float curPy = (float) (cur.y - oy);
            float curPz = (float) (cur.z - oz);
            float curSx = (float) (sideX * halfW);
            float curSy = (float) (sideY * halfW);
            float curSz = (float) (sideZ * halfW);

            if (i > 0 && (prevA > 0 || curA > 0)) {
                vc.vertex(entry, prevPx - prevSx, prevPy - prevSy, prevPz - prevSz).color(r, g, b, prevA).texture(0f, prevT).overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(entry, 0f, 1f, 0f);
                vc.vertex(entry, prevPx + prevSx, prevPy + prevSy, prevPz + prevSz).color(r, g, b, prevA).texture(1f, prevT).overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(entry, 0f, 1f, 0f);
                vc.vertex(entry, curPx + curSx, curPy + curSy, curPz + curSz).color(r, g, b, curA).texture(1f, t).overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(entry, 0f, 1f, 0f);
                vc.vertex(entry, curPx - curSx, curPy - curSy, curPz - curSz).color(r, g, b, curA).texture(0f, t).overlay(OverlayTexture.DEFAULT_UV).light(fullBright).normal(entry, 0f, 1f, 0f);
            }

            prevPx = curPx; prevPy = curPy; prevPz = curPz;
            prevSx = curSx; prevSy = curSy; prevSz = curSz;
            prevT = t; prevA = curA;
        }
    }

    public static int computeRainbowColor(long timeMs) {
        float hue = (timeMs % 3000L) / 3000.0f;
        return java.awt.Color.HSBtoRGB(hue, 0.72f, 1.0f) & 0xFFFFFF;
    }
}
