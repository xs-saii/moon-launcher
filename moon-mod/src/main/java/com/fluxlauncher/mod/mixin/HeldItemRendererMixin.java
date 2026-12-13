package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.feature.animations.ItemAnimationEngine;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.Item;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Unified first-person Item Animations pipeline for Moon Client.
 * Integrates viewmodel customization, camera inertia, idle/walk sway, sprint/jump/landing,
 * smooth equip transitions, CS-inspired inspection, and 6 combat swing styles without double transforms.
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {

    @Shadow private float equipProgressMainHand;
    @Shadow private float lastEquipProgressMainHand;
    @Shadow private float equipProgressOffHand;
    @Shadow private float lastEquipProgressOffHand;
    @Shadow private ItemStack mainHand;
    @Shadow private ItemStack offHand;

    @Unique
    private boolean flux$pushedItemTransform = false;

    @Unique
    private boolean flux$pushedHandTranslation = false;

    @Inject(
        method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
        at = @At("HEAD")
    )
    private void flux$onRenderFrame(
            float tickProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            ClientPlayerEntity player,
            int light,
            CallbackInfo ci) {
        ItemAnimationEngine.onRenderFrame(player);
    }

    @Inject(
        method = "renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
        at = @At("HEAD")
    )
    private void flux$handTranslateHead(
            AbstractClientPlayerEntity player,
            float tickProgress,
            float pitch,
            Hand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            int light,
            CallbackInfo ci) {
        flux$pushedHandTranslation = false;
        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.masterEnabled && cfg.animations.enabled && !player.isUsingSpyglass()) {
            Arm arm = hand == Hand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
            matrices.push();
            ItemAnimationEngine.applyHandTranslation(matrices, hand, arm, item);
            flux$pushedHandTranslation = true;
        }
    }

    @Inject(
        method = "renderFirstPersonItem(Lnet/minecraft/client/network/AbstractClientPlayerEntity;FFLnet/minecraft/util/Hand;FLnet/minecraft/item/ItemStack;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
        at = @At("RETURN")
    )
    private void flux$handTranslateReturn(
            AbstractClientPlayerEntity player,
            float tickProgress,
            float pitch,
            Hand hand,
            float swingProgress,
            ItemStack item,
            float equipProgress,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            int light,
            CallbackInfo ci) {
        if (flux$pushedHandTranslation) {
            matrices.pop();
            flux$pushedHandTranslation = false;
        }
    }

    @Inject(
        method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
        at = @At("HEAD")
    )
    private void flux$itemTransformHead(
            net.minecraft.entity.LivingEntity entity,
            ItemStack stack,
            ItemDisplayContext renderMode,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            int light,
            CallbackInfo ci) {
        flux$pushedItemTransform = false;
        if (renderMode != null && renderMode.isFirstPerson()) {
            Arm arm = (renderMode == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND) ? Arm.RIGHT : Arm.LEFT;
            MinecraftClient mc = MinecraftClient.getInstance();
            boolean isMainHand = (mc.player != null) ? (mc.player.getMainArm() == arm) : (arm == Arm.RIGHT);
            flux$pushedItemTransform = ItemAnimationEngine.applyItemTransform(matrices, stack, isMainHand, arm);
        }
    }

    @Inject(
        method = "renderItem(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemDisplayContext;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;I)V",
        at = @At("RETURN")
    )
    private void flux$itemTransformReturn(
            net.minecraft.entity.LivingEntity entity,
            ItemStack stack,
            ItemDisplayContext renderMode,
            MatrixStack matrices,
            OrderedRenderCommandQueue queue,
            int light,
            CallbackInfo ci) {
        if (flux$pushedItemTransform) {
            matrices.pop();
            flux$pushedItemTransform = false;
        }
    }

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
        float swInt = MathHelper.clamp(cfg.animations.swingIntensity * cfg.animations.animIntensity, 0.25f, 2.0f);

        // Prestige baseline translation (silky smooth, zero jerky oscillation)
        matrices.translate(side * 0.56F, -0.52F, -0.72F);

        switch (mode) {
            case 1 -> {
                // Mode 1: 1.7 Classic Slash
                float slashProgress = MathHelper.sin(swingProgress * swingProgress * (float) Math.PI);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (45.0F + slashProgress * -20.0F * swInt)));
                float rotProgress = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * rotProgress * -10.0F * swInt));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rotProgress * -80.0F * swInt));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45.0F));
                ci.cancel();
            }
            case 2 -> {
                // Mode 2: Smooth Slide
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 45.0F));
                float slideProgress = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * slideProgress * -10.0F * swInt));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(slideProgress * -40.0F * swInt));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45.0F));
                ci.cancel();
            }
            case 3 -> {
                // Mode 3: 1.7 Blockhit / Swipe
                MinecraftClient client = MinecraftClient.getInstance();
                boolean isSword = false;
                if (client.player != null) {
                    ItemStack mainStack = client.player.getMainHandStack();
                    if (mainStack != null && !mainStack.isEmpty()) {
                        String path = net.minecraft.registry.Registries.ITEM.getId(mainStack.getItem()).getPath();
                        isSword = path.endsWith("_sword");
                    }
                }

                if (arm == Arm.RIGHT && isSword) {
                    matrices.translate(0.0F, 0.1F, -0.2F);
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 65.0F));
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(side * -100.0F));
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * 20.0F));
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -220.0F));
                    float blockhitSwipe = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * blockhitSwipe * -40.0F * swInt));
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45.0F));
                } else {
                    float slashProgress = MathHelper.sin(swingProgress * swingProgress * (float) Math.PI);
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (45.0F + slashProgress * -20.0F * swInt)));
                    float rotProgress = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * rotProgress * -20.0F * swInt));
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rotProgress * -80.0F * swInt));
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45.0F));
                }
                ci.cancel();
            }
            case 4 -> {
                // Mode 4: Spin Slash (tactical wrist roll + diagonal cut)
                float arc = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                float spin = swingProgress * 360.0F * swInt;
                matrices.translate(side * -0.06F * arc * swInt, 0.04F * arc * swInt, -0.08F * arc * swInt);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (45.0F - arc * 25.0F * swInt)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(arc * -68.0F * swInt));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * (arc * -28.0F * swInt + spin * 0.25F)));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45.0F));
                ci.cancel();
            }
            case 5 -> {
                // Mode 5: Crisp Jab (fast forward thrust with minimal screen clutter)
                float jab = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                matrices.translate(side * -0.04F * jab * swInt, 0.02F * jab * swInt, -0.22F * jab * swInt);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * 45.0F));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(jab * -26.0F * swInt));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * jab * -8.0F * swInt));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45.0F));
                ci.cancel();
            }
            case 6 -> {
                // Mode 6: Heavy Cleave (expressive wind-up & wide follow-through)
                float cleave = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                float sweep = MathHelper.sin(swingProgress * (float) Math.PI);
                matrices.translate(side * -0.14F * sweep * swInt, -0.06F * cleave * swInt, -0.10F * cleave * swInt);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * (45.0F + sweep * 35.0F * swInt)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(cleave * -92.0F * swInt));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(side * cleave * -32.0F * swInt));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(side * -45.0F));
                ci.cancel();
            }
        }
    }
}
