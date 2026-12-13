package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Authentic Prestige-Grade Combat & Swing Animations for Flux Client.
 * Implements silky-smooth, fluid slash, slide, and blockhit kinematics matching OpenPrestige:
 * - Direct arm translation: matrices.translate(side * 0.56F, -0.52F, -0.72F) without bouncy wavy displacement
 * - Exact rotational curves for Mode 1 (Slash), Mode 2 (Slide), and Mode 3 (Blockhit)
 * - Locks equipProgress at 1.0F every update to eliminate awkward re-equip dip during weapon swaps
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {

    @Shadow private float equipProgressMainHand;
    @Shadow private float lastEquipProgressMainHand;
    @Shadow private float equipProgressOffHand;
    @Shadow private float lastEquipProgressOffHand;
    @Shadow private ItemStack mainHand;
    @Shadow private ItemStack offHand;

    @Inject(method = "updateHeldItems", at = @At("TAIL"))
    private void flux$lockEquipProgress(CallbackInfo ci) {
        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.masterEnabled && cfg.animations.enabled && cfg.animations.oldReequip) {
            // Vanilla only swaps its cached hand stack after equip progress falls
            // below 0.1. Since this option pins that progress at 1, keep the
            // renderer's cached stacks synchronized directly on hotbar changes.
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player != null) {
                this.mainHand = client.player.getMainHandStack();
                this.offHand = client.player.getOffHandStack();
            }
            this.equipProgressMainHand = 1.0F;
            this.lastEquipProgressMainHand = 1.0F;
            this.equipProgressOffHand = 1.0F;
            this.lastEquipProgressOffHand = 1.0F;
        }
    }

    @Inject(method = "swingArm", at = @At("HEAD"), cancellable = true)
    private void flux$swingArm(float swingProgress, MatrixStack matrices, int light, Arm arm, CallbackInfo ci) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || !cfg.animations.enabled) {
            return;
        }

        int side = arm == Arm.RIGHT ? 1 : -1;
        int mode = cfg.animations.mode;

        // Prestige baseline translation (silky smooth, zero jerky oscillation)
        matrices.translate(side * 0.56F, -0.52F, -0.72F);

        switch (mode) {
            case 1 -> {
                // Mode 1: Prestige Slash
                float slashProgress = MathHelper.sin(swingProgress * swingProgress * (float) Math.PI);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (45.0F + slashProgress * -20.0F)));
                float rotProgress = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * rotProgress * -10.0F));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rotProgress * -80.0F));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45.0F));
                ci.cancel();
            }
            case 2 -> {
                // Mode 2: Prestige Smooth Slide
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 45.0F));
                float slideProgress = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * slideProgress * -10.0F));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(slideProgress * -40.0F));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45.0F));
                ci.cancel();
            }
            case 3 -> {
                // Mode 3: Prestige Blockhit / Swipe
                MinecraftClient client = MinecraftClient.getInstance();
                boolean isSword = false;
                if (client.player != null) {
                    ItemStack mainStack = client.player.getMainHandStack();
                    if (mainStack != null && !mainStack.isEmpty()) {
                        Item item = mainStack.getItem();
                        isSword = item == Items.DIAMOND_SWORD
                                || item == Items.NETHERITE_SWORD
                                || item == Items.IRON_SWORD
                                || item == Items.GOLDEN_SWORD
                                || item == Items.STONE_SWORD
                                || item == Items.WOODEN_SWORD;
                    }
                }

                if (arm == Arm.RIGHT && isSword) {
                    matrices.translate(0.0F, 0.1F, -0.2F);
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 65.0F));
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(side * -100.0F));
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 20.0F));
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -220.0F));
                    float blockhitSwipe = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * blockhitSwipe * -40.0F));
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45.0F));
                } else {
                    float slashProgress = MathHelper.sin(swingProgress * swingProgress * (float) Math.PI);
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (45.0F + slashProgress * -20.0F)));
                    float rotProgress = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * rotProgress * -20.0F));
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rotProgress * -80.0F));
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45.0F));
                }
                ci.cancel();
            }
        }
    }
}
