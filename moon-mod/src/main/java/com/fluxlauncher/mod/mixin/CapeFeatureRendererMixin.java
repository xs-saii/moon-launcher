package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.util.MoonCoinsManager;
import com.fluxlauncher.mod.util.MoonObjMesh;
import com.fluxlauncher.mod.vector.FluxTextureHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.CapeFeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WaveyCapes-style 16-segment 3D volumetric cloth simulation for in-game capes.
 * Features Verlet-like spring physics, gravity, movement drag, subtle breeze,
 * strict body collision clamping (never clips into player), and closed 1px 3D thickness.
 */
@Mixin(CapeFeatureRenderer.class)
public abstract class CapeFeatureRendererMixin extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {

    protected CapeFeatureRendererMixin(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
        super(context);
    }

    private static final int SEGMENTS = 20;
    private static final float CAPE_LEN = 1.0f;
    private static final float SEG_LEN = CAPE_LEN / SEGMENTS;
    private static final float HALF_W = 0.3125f;   // 5/16
    private static final float THICKNESS = 0.058f; // ~1 Minecraft pixel thick
    private static final float BASE_Z = 0.168f;    // strictly behind torso & jacket (+0.15625f)

    private static final Map<Integer, CapeCloth> SIMS = new ConcurrentHashMap<>();

    private static final class CapeCloth {
        final float[] px = new float[SEGMENTS + 1];
        final float[] py = new float[SEGMENTS + 1];
        final float[] pz = new float[SEGMENTS + 1];
        final float[] vx = new float[SEGMENTS + 1];
        final float[] vy = new float[SEGMENTS + 1];
        final float[] vz = new float[SEGMENTS + 1];
        long lastNano = System.nanoTime();
        boolean inited = false;

        void step(float liftDeg, float yawLeanDeg, float rollLeanDeg, boolean sneaking) {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, Math.max(0.001f, (now - lastNano) / 1_000_000_000.0f));
            lastNano = now;

            if (!inited) {
                for (int i = 0; i <= SEGMENTS; i++) {
                    px[i] = 0f;
                    py[i] = i * SEG_LEN;
                    pz[i] = BASE_Z + i * 0.014f;
                }
                inited = true;
            }

            // Pin shoulder anchor
            px[0] = 0f;
            py[0] = 0f;
            pz[0] = BASE_Z;

            float timeSec = (now / 1_000_000_000.0f);
            // Normalized sprint/fall intensity from Minecraft's cape pitch (6 idle .. 65+ sprint/fall)
            float speedNorm = Math.max(0f, Math.min(1.65f, (liftDeg - 6f) / 36.0f));
            float targetPitchRad = (float) Math.toRadians(Math.max(8f, Math.min(78f, liftDeg * 0.96f + (sneaking ? 15f : 0f))));

            // Realistic Verlet-like damped spring cloth with gravity, air drag, and multi-harmonic wind flutter
            float waveFreq = 2.6f + speedNorm * 4.4f;
            float waveAmp = 0.016f + speedNorm * 0.062f;
            float sideSway = Math.max(-0.11f, Math.min(0.11f, yawLeanDeg * 0.0032f));

            float drag = (float) Math.exp(-dt * 8.5f);
            float springK = 220.0f + speedNorm * 90.0f;
            float curX = 0f, curY = 0f, curZ = BASE_Z;

            for (int i = 1; i <= SEGMENTS; i++) {
                float frac = (float) i / SEGMENTS;
                // Traveling cloth wave down the cape length (stronger toward bottom hem)
                float wave1 = (float) Math.sin(timeSec * waveFreq - frac * 4.6f) * waveAmp * frac;
                float wave2 = (float) Math.cos(timeSec * (waveFreq * 1.55f) - frac * 7.2f) * (waveAmp * 0.34f) * frac * frac;
                float wave = wave1 + wave2;
                float latWave = (float) Math.cos(timeSec * (waveFreq * 0.72f) - frac * 3.2f) * (0.009f + speedNorm * 0.022f) * frac;

                // Gravity droop at low speed + aerodynamic lift at sprint/fall speed
                float segAngle = targetPitchRad * (0.58f + 0.62f * frac) + wave * 2.15f;
                segAngle = Math.max(0.12f, Math.min(1.42f, segAngle));

                curY += (float) Math.cos(segAngle) * SEG_LEN;
                curZ += (float) Math.sin(segAngle) * SEG_LEN;
                curX = sideSway * frac * frac + latWave;

                // Damped spring velocity integration for organic inertia & whip on stops/turns
                float ax = (curX - px[i]) * springK;
                float ay = (curY - py[i]) * springK + 1.2f * (1.0f - speedNorm * 0.6f);
                float az = (curZ - pz[i]) * springK;
                vx[i] = (vx[i] + ax * dt) * drag;
                vy[i] = (vy[i] + ay * dt) * drag;
                vz[i] = (vz[i] + az * dt) * drag;
                px[i] += vx[i] * dt;
                py[i] += vy[i] * dt;
                pz[i] += vz[i] * dt;
            }

            // Inextensible distance + strict body-collision constraints
            for (int iter = 0; iter < 5; iter++) {
                px[0] = 0f;
                py[0] = 0f;
                pz[0] = BASE_Z;
                for (int i = 1; i <= SEGMENTS; i++) {
                    float dx = px[i] - px[i - 1];
                    float dy = py[i] - py[i - 1];
                    float dz = pz[i] - pz[i - 1];
                    float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (dist > 1e-5f) {
                        float diff = (dist - SEG_LEN) / dist;
                        px[i] -= dx * diff;
                        py[i] -= dy * diff;
                        pz[i] -= dz * diff;
                    }
                    float minZ = BASE_Z + ((float) i / SEGMENTS) * (sneaking ? 0.13f : 0.055f);
                    if (pz[i] < minZ) {
                        pz[i] = minZ;
                        if (vz[i] < 0f) vz[i] *= 0.25f;
                    }
                    px[i] = Math.max(-0.12f, Math.min(0.12f, px[i]));
                }
            }
        }
    }

    private static final Identifier WHITE_TEX = Identifier.of("fluxmod", "textures/accessory/white.png");
    private static volatile boolean whiteTexRegistered = false;

    private static Identifier getWhiteTex() {
        if (!whiteTexRegistered) {
            whiteTexRegistered = true;
            try {
                NativeImage img = new NativeImage(NativeImage.Format.RGBA, 1, 1, false);
                img.setColorArgb(0, 0, 0xFFFFFFFF);
                MinecraftClient.getInstance().getTextureManager().registerTexture(
                        WHITE_TEX, new NativeImageBackedTexture(() -> "Moon Accessory White", img));
            } catch (Throwable ignored) {}
        }
        return WHITE_TEX;
    }

    private static void emitBox(VertexConsumer vc, MatrixStack.Entry entry, int light,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                int r, int g, int b) {
        float s = 0.0625f;
        x0 *= s; y0 *= s; z0 *= s; x1 *= s; y1 *= s; z1 *= s;
        emitColQuad(vc, entry, light, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, r, g, b);
        emitColQuad(vc, entry, light, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, r, g, b);
        emitColQuad(vc, entry, light, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, r, g, b);
        emitColQuad(vc, entry, light, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, r, g, b);
        emitColQuad(vc, entry, light, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f, r, g, b);
        emitColQuad(vc, entry, light, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f, r, g, b);
    }

    private static void emitColQuad(VertexConsumer vc, MatrixStack.Entry entry, int light,
                                    float x0, float y0, float z0, float x1, float y1, float z1,
                                    float x2, float y2, float z2, float x3, float y3, float z3,
                                    float nx, float ny, float nz, int r, int g, int b) {
        vc.vertex(entry, x0, y0, z0).color(r, g, b, 255).texture(0f, 0f).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, nx, ny, nz);
        vc.vertex(entry, x1, y1, z1).color(r, g, b, 255).texture(1f, 0f).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, nx, ny, nz);
        vc.vertex(entry, x2, y2, z2).color(r, g, b, 255).texture(1f, 1f).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, nx, ny, nz);
        vc.vertex(entry, x3, y3, z3).color(r, g, b, 255).texture(0f, 1f).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, nx, ny, nz);
    }

    private void renderEquippedAccessory(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || state.id != mc.player.getId()) return;
        String eq = MoonCoinsManager.getEquippedId();
        if (eq == null || eq.isEmpty()) return;
        MoonObjMesh mesh = MoonObjMesh.loadResource(eq);
        if (mesh == null) return;

        final boolean isWings = "wings".equals(eq);
        final boolean isHalo = "halo".equals(eq);
        final double tSec = System.currentTimeMillis() * 0.001;
        final float bob = isHalo ? (float) Math.sin(tSec * 2.4) * 0.42f : 0f;
        final float spin = isHalo ? (float) (tSec * 0.7) : 0f;
        final float cosS = (float) Math.cos(spin), sinS = (float) Math.sin(spin);

        matrices.push();
        if (isWings) {
            this.getContextModel().body.applyTransform(matrices);
        } else {
            this.getContextModel().head.applyTransform(matrices);
        }
        queue.submitCustom(matrices, RenderLayers.entitySolid(getWhiteTex()), (entry, vc) -> {
            float s = 0.0625f;
            for (int t = 0; t < mesh.triCount; t++) {
                float[] px = new float[3], py = new float[3], pz = new float[3];
                for (int k = 0; k < 3; k++) {
                    int vi = t * 3 + k;
                    float vx = mesh.vx[vi];
                    float vy = mesh.vy[vi] + 8.0f + bob;
                    float vz = -mesh.vz[vi];
                    if (isHalo) {
                        float rx = vx * cosS + vz * sinS;
                        float rz = -vx * sinS + vz * cosS;
                        vx = rx; vz = rz;
                    } else if (isWings) {
                        float span = Math.max(0f, (Math.abs(vx) - 1.5f) / 11.5f);
                        float flap = (float) Math.sin(tSec * 2.8 - span * 0.9) * (0.45f + 1.35f * span);
                        vy += flap * 0.55f;
                        vz += flap * 0.65f;
                    }
                    px[k] = vx * s; py[k] = vy * s; pz[k] = vz * s;
                }
                int r = Math.min(255, Math.max(0, Math.round(mesh.r[t] * 255f)));
                int g = Math.min(255, Math.max(0, Math.round(mesh.g[t] * 255f)));
                int b = Math.min(255, Math.max(0, Math.round(mesh.b[t] * 255f)));
                emitColQuad(vc, entry, light,
                        px[0], py[0], pz[0], px[1], py[1], pz[1],
                        px[2], py[2], pz[2], px[2], py[2], pz[2],
                        mesh.nx[t], mesh.ny[t], -mesh.nz[t], r, g, b);
            }
        });
        matrices.pop();
    }
    @Inject(method = "render(Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;ILnet/minecraft/client/render/entity/state/PlayerEntityRenderState;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void flux$renderWaveyCape(MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                                      PlayerEntityRenderState state, float limbAngle, float limbDistance,
                                      CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled || state == null || state.invisible) return;
        renderEquippedAccessory(matrices, queue, light, state);
        com.fluxlauncher.mod.feature.ElytraEffectsManager.renderRibbon(matrices, queue, state);

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.player != null && state.id == mc.player.getId() && FluxConfigManager.get().selectedCape == 0) {
            ci.cancel();
            return;
        }

        SkinTextures skin = state.skinTextures;
        if (skin == null) return;
        AssetInfo.TextureAsset capeAsset = skin.cape();
        if (capeAsset == null) return;

        Identifier capeId = capeAsset.texturePath();
        if (capeId == null) return;

        boolean isFluxCape = "fluxmod".equals(capeId.getNamespace());
        if (isFluxCape) {
            state.capeVisible = true;
        } else if (!state.capeVisible) {
            return;
        }

        ItemStack chest = state.equippedChestStack;
        if (chest != null && !chest.isEmpty()) {
            EquippableComponent eq = chest.get(DataComponentTypes.EQUIPPABLE);
            if (eq != null && eq.assetId().isPresent() && chest.getItem().toString().contains("elytra")) {
                return;
            }
        }

        if (isFluxCape) {
            FluxTextureHelper.getSmoothTextureId(capeId);
        }

        float liftDeg = Math.max(4.0f, 6.0f + state.field_53537 * 0.5f + state.field_53536);
        float sideDeg = state.field_53538 * 0.5f;
        CapeCloth cloth = SIMS.computeIfAbsent(state.id, k -> new CapeCloth());
        cloth.step(liftDeg, sideDeg, 0f, state.isInSneakingPose);

        // Snapshot positions for deferred render lambda
        final float[] sx = cloth.px.clone();
        final float[] sy = cloth.py.clone();
        final float[] sz = cloth.pz.clone();

        matrices.push();
        this.getContextModel().body.applyTransform(matrices);
        if (chest != null && !chest.isEmpty()) {
            matrices.translate(0.0f, -0.053125f, 0.06875f);
        }

        queue.submitCustom(matrices, RenderLayers.entitySolid(capeId), (entry, vc) -> {
            // Top cap (y = 0)
            emitQuad(vc, entry, light,
                    sx[0] - HALF_W, sy[0], sz[0] - THICKNESS, 1f / 64f, 0f,
                    sx[0] + HALF_W, sy[0], sz[0] - THICKNESS, 11f / 64f, 0f,
                    sx[0] + HALF_W, sy[0], sz[0],             11f / 64f, 1f / 32f,
                    sx[0] - HALF_W, sy[0], sz[0],             1f / 64f, 1f / 32f,
                    0f, -1f, 0f);

            for (int s = 0; s < SEGMENTS; s++) {
                float x0 = sx[s], y0 = sy[s], z0 = sz[s];
                float x1 = sx[s + 1], y1 = sy[s + 1], z1 = sz[s + 1];

                float v0 = (1.0f + s * (16.0f / SEGMENTS)) / 32.0f;
                float v1 = (1.0f + (s + 1) * (16.0f / SEGMENTS)) / 32.0f;

                // Smooth outward normal from segment tangent
                float dy = y1 - y0;
                float dz = z1 - z0;
                float len = Math.max(1e-4f, (float) Math.sqrt(dy * dy + dz * dz));
                float ny = -dz / len;
                float nz = dy / len;

                // 1. Outer Back Face (+Z)
                emitQuad(vc, entry, light,
                        x0 + HALF_W, y0, z0, 11f / 64f, v0,
                        x0 - HALF_W, y0, z0, 1f / 64f, v0,
                        x1 - HALF_W, y1, z1, 1f / 64f, v1,
                        x1 + HALF_W, y1, z1, 11f / 64f, v1,
                        0f, ny, nz);

                // 2. Inner Front Face (-Z)
                emitQuad(vc, entry, light,
                        x0 - HALF_W, y0, z0 - THICKNESS, 22f / 64f, v0,
                        x0 + HALF_W, y0, z0 - THICKNESS, 12f / 64f, v0,
                        x1 + HALF_W, y1, z1 - THICKNESS, 12f / 64f, v1,
                        x1 - HALF_W, y1, z1 - THICKNESS, 22f / 64f, v1,
                        0f, -ny, -nz);

                // 3. Left Side Edge (-X)
                emitQuad(vc, entry, light,
                        x0 - HALF_W, y0, z0 - THICKNESS, 0f, v0,
                        x0 - HALF_W, y0, z0,             1f / 64f, v0,
                        x1 - HALF_W, y1, z1,             1f / 64f, v1,
                        x1 - HALF_W, y1, z1 - THICKNESS, 0f, v1,
                        -1f, 0f, 0f);

                // 4. Right Side Edge (+X)
                emitQuad(vc, entry, light,
                        x0 + HALF_W, y0, z0,             11f / 64f, v0,
                        x0 + HALF_W, y0, z0 - THICKNESS, 12f / 64f, v0,
                        x1 + HALF_W, y1, z1 - THICKNESS, 12f / 64f, v1,
                        x1 + HALF_W, y1, z1,             11f / 64f, v1,
                        1f, 0f, 0f);
            }

            // Bottom cap
            int last = SEGMENTS;
            emitQuad(vc, entry, light,
                    sx[last] - HALF_W, sy[last], sz[last],             11f / 64f, 0f,
                    sx[last] + HALF_W, sy[last], sz[last],             21f / 64f, 0f,
                    sx[last] + HALF_W, sy[last], sz[last] - THICKNESS, 21f / 64f, 1f / 32f,
                    sx[last] - HALF_W, sy[last], sz[last] - THICKNESS, 11f / 64f, 1f / 32f,
                    0f, 1f, 0f);
        });

        matrices.pop();
        ci.cancel();
    }

    private static void emitQuad(VertexConsumer vc, MatrixStack.Entry entry, int light,
                                 float x0, float y0, float z0, float u0, float v0,
                                 float x1, float y1, float z1, float u1, float v1,
                                 float x2, float y2, float z2, float u2, float v2,
                                 float x3, float y3, float z3, float u3, float v3,
                                 float nx, float ny, float nz) {
        vc.vertex(entry, x0, y0, z0).color(255, 255, 255, 255).texture(u0, v0).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, nx, ny, nz);
        vc.vertex(entry, x1, y1, z1).color(255, 255, 255, 255).texture(u1, v1).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, nx, ny, nz);
        vc.vertex(entry, x2, y2, z2).color(255, 255, 255, 255).texture(u2, v2).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, nx, ny, nz);
        vc.vertex(entry, x3, y3, z3).color(255, 255, 255, 255).texture(u3, v3).overlay(OverlayTexture.DEFAULT_UV).light(light).normal(entry, nx, ny, nz);
    }
}
