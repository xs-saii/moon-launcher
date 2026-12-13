package com.fluxlauncher.mod.feature.animations;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.FilledMapItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.ShieldItem;
import net.minecraft.item.TridentItem;
import net.minecraft.registry.Registries;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/**
 * Unified, allocation-free, frame-rate-independent first-person Item Animation engine.
 * Combines camera-responsive damped spring inertia, idle/walk sway, sprint/jump/landing
 * physics, smooth equip transitions, and Counter-Strike-inspired weapon inspection.
 */
public final class ItemAnimationEngine {
    private ItemAnimationEngine() {}

    public enum ItemCategory {
        SWORD, AXE, TOOL, BOW, CROSSBOW, SHIELD, SPEAR, GENERIC
    }

    // Frame timing
    private static long lastFrameNanos = 0L;
    private static float totalTime = 0f;

    // Camera inertia damped spring state
    private static float lastYaw = 0f;
    private static float lastPitch = 0f;
    private static boolean hasLastCamera = false;
    private static float inertiaYaw = 0f;
    private static float inertiaYawVel = 0f;
    private static float inertiaPitch = 0f;
    private static float inertiaPitchVel = 0f;

    // Movement & sway state
    private static float walkPhase = 0f;
    private static float moveSpeedBlend = 0f;
    private static float sprintBlend = 0f;
    private static float jumpY = 0f;
    private static float landY = 0f;
    private static float landVelY = 0f;
    private static boolean wasOnGround = true;
    private static float prevVelY = 0f;

    // Equip / switch transition state
    private static int lastMainSlot = -1;
    private static Item lastMainItem = Items.AIR;
    private static Item lastOffItem = Items.AIR;
    private static float mainEquipAnim = 0f;
    private static float offEquipAnim = 0f;

    // Inspection state
    private static boolean inspectActive = false;
    private static boolean inspectCancelling = false;
    private static float inspectProgress = 0f;
    private static float inspectBlend = 0f;
    private static ItemCategory inspectCategory = ItemCategory.GENERIC;

    // Computed per-frame output (primitive fields to avoid allocations)
    private static float outSwayX, outSwayY, outSwayRotZ;
    private static float outInertiaX, outInertiaY, outInertiaRotY, outInertiaRotZ;
    private static float outMoveY, outSprintRotX, outSprintRotY, outSprintRotZ;
    private static float outInspectTx, outInspectTy, outInspectTz;
    private static float outInspectRx, outInspectRy, outInspectRz;

    public static void reset() {
        hasLastCamera = false;
        inertiaYaw = inertiaYawVel = inertiaPitch = inertiaPitchVel = 0f;
        moveSpeedBlend = sprintBlend = jumpY = landY = landVelY = 0f;
        mainEquipAnim = offEquipAnim = 0f;
        inspectActive = false;
        inspectCancelling = false;
        inspectProgress = 0f;
        inspectBlend = 0f;
        lastMainSlot = -1;
        lastMainItem = Items.AIR;
        lastOffItem = Items.AIR;
    }

    public static void triggerInspect(ClientPlayerEntity player) {
        if (player == null) return;
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || !cfg.animations.enabled || !cfg.animations.inspectionEnabled) return;
        ItemStack main = player.getMainHandStack();
        if (main == null || main.isEmpty() || main.getItem() instanceof FilledMapItem) return;
        if (player.isUsingItem() || player.handSwinging) return;

        inspectCategory = classifyItem(main);
        inspectActive = true;
        inspectCancelling = false;
        inspectProgress = 0f;
    }

    public static boolean isInspecting() {
        return inspectActive || inspectBlend > 0.005f;
    }

    public static void onRenderFrame(ClientPlayerEntity player) {
        if (player == null) return;

        long now = System.nanoTime();
        if (lastFrameNanos == 0L) {
            lastFrameNanos = now;
            return;
        }
        long elapsedNanos = now - lastFrameNanos;
        // Guard against duplicate calls within the same render frame (e.g. Iris shadow/water passes)
        if (elapsedNanos < 200_000L) {
            return;
        }
        lastFrameNanos = now;
        float dt = Math.max(0.0001f, Math.min(0.05f, elapsedNanos * 1e-9f));
        totalTime += dt;

        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || !cfg.animations.enabled) {
            reset();
            return;
        }

        FluxConfig.AnimationsConfig anim = cfg.animations;
        float globalInt = Math.max(0f, Math.min(2f, anim.animIntensity));

        // 1. Camera-responsive damped spring inertia
        float curYaw = player.getYaw();
        float curPitch = player.getPitch();
        if (!hasLastCamera) {
            lastYaw = curYaw;
            lastPitch = curPitch;
            hasLastCamera = true;
        }
        float dYaw = MathHelper.wrapDegrees(curYaw - lastYaw);
        float dPitch = curPitch - lastPitch;
        lastYaw = curYaw;
        lastPitch = curPitch;

        float inertiaScale = Math.max(0f, anim.inertiaIntensity) * globalInt;
        if (inertiaScale > 0.001f) {
            float targetYaw = MathHelper.clamp(dYaw * 0.45f, -14f, 14f);
            float targetPitch = MathHelper.clamp(dPitch * 0.45f, -12f, 12f);

            // Second-order damped spring
            float stiffness = 260f;
            float damping = 24.0f;
            inertiaYawVel += (targetYaw - inertiaYaw) * stiffness * dt;
            inertiaYawVel *= (float) Math.exp(-damping * dt);
            inertiaYaw += inertiaYawVel * dt;

            inertiaPitchVel += (targetPitch - inertiaPitch) * stiffness * dt;
            inertiaPitchVel *= (float) Math.exp(-damping * dt);
            inertiaPitch += inertiaPitchVel * dt;

            // Decay target impulse cleanly when mouse stops
            float decay = (float) Math.exp(-14f * dt);
            inertiaYaw *= (1f - 0.12f * (1f - decay));
            inertiaPitch *= (1f - 0.12f * (1f - decay));

            outInertiaX = MathHelper.clamp(-inertiaYaw * 0.0055f * inertiaScale, -0.085f, 0.085f);
            outInertiaY = MathHelper.clamp(inertiaPitch * 0.0050f * inertiaScale, -0.075f, 0.075f);
            outInertiaRotY = MathHelper.clamp(-inertiaYaw * 0.55f * inertiaScale, -9f, 9f);
            outInertiaRotZ = MathHelper.clamp(-inertiaYaw * 0.40f * inertiaScale, -7f, 7f);
        } else {
            inertiaYaw = inertiaYawVel = inertiaPitch = inertiaPitchVel = 0f;
            outInertiaX = outInertiaY = outInertiaRotY = outInertiaRotZ = 0f;
        }

        // 2. Idle breathing & walking figure-8 sway
        double vx = player.getVelocity().x;
        double vy = player.getVelocity().y;
        double vz = player.getVelocity().z;
        float horizSpeed = (float) Math.sqrt(vx * vx + vz * vz);
        boolean onGround = player.isOnGround();

        float targetMove = onGround ? MathHelper.clamp(horizSpeed * 4.2f, 0f, 1.35f) : 0f;
        moveSpeedBlend = smooth(moveSpeedBlend, targetMove, dt, 10f);
        walkPhase += dt * (4.2f + moveSpeedBlend * 5.8f);

        float swayScale = Math.max(0f, anim.swayIntensity) * globalInt;
        if (swayScale > 0.001f) {
            float idleX = 0f;
            float idleY = 0f;
            float idleRz = 0f;

            float walkX = (float) Math.sin(walkPhase) * 0.007f * moveSpeedBlend;
            float walkY = (float) (-Math.abs(Math.cos(walkPhase)) * 0.006f + 0.002f) * moveSpeedBlend;
            float walkRz = (float) Math.cos(walkPhase) * 1.45f * moveSpeedBlend;

            outSwayX = (idleX + walkX) * swayScale;
            outSwayY = (idleY + walkY) * swayScale;
            outSwayRotZ = (idleRz + walkRz) * swayScale;
        } else {
            outSwayX = outSwayY = outSwayRotZ = 0f;
        }

        // 3. Smooth sprinting, jumping & landing impulse
        float moveScale = Math.max(0f, anim.movementIntensity) * globalInt;
        if (moveScale > 0.001f) {
            float targetSprint = (player.isSprinting() && !player.isUsingItem() && !player.handSwinging) ? 1f : 0f;
            sprintBlend = smooth(sprintBlend, targetSprint, dt, 10f);

            float targetJump = MathHelper.clamp((float) -vy * 0.065f, -0.045f, 0.045f);
            jumpY = smooth(jumpY, targetJump, dt, 12f);

            if (!wasOnGround && onGround && prevVelY < -0.10f) {
                float impact = MathHelper.clamp(-prevVelY * 0.42f, 0.04f, 0.30f);
                landVelY -= impact * 2.4f;
            }
            // Landing spring
            landVelY += (0f - landY) * 240f * dt;
            landVelY *= (float) Math.exp(-16f * dt);
            landY += landVelY * dt;
            landY = MathHelper.clamp(landY, -0.075f, 0.04f);

            outMoveY = (jumpY + landY - sprintBlend * 0.025f) * moveScale;
            outSprintRotX = -sprintBlend * 4.5f * moveScale;
            outSprintRotY = sprintBlend * 6.0f * moveScale;
            outSprintRotZ = sprintBlend * 4.5f * moveScale;
        } else {
            sprintBlend = jumpY = landY = landVelY = 0f;
            outMoveY = outSprintRotX = outSprintRotY = outSprintRotZ = 0f;
        }
        wasOnGround = onGround;
        prevVelY = (float) vy;

        // 4. Smooth item equipping & switching
        int curSlot = player.getInventory().getSelectedSlot();
        Item curMainItem = player.getMainHandStack().getItem();
        Item curOffItem = player.getOffHandStack().getItem();
        if (lastMainSlot != -1 && (curSlot != lastMainSlot || curMainItem != lastMainItem)) {
            if (anim.smoothEquip) {
                mainEquipAnim = 1.0f;
            }
            if (inspectActive) {
                inspectCancelling = true;
            }
        }
        if (lastMainSlot != -1 && curOffItem != lastOffItem && anim.smoothEquip) {
            offEquipAnim = 1.0f;
        }
        lastMainSlot = curSlot;
        lastMainItem = curMainItem;
        lastOffItem = curOffItem;

        mainEquipAnim = anim.smoothEquip ? mainEquipAnim * (float) Math.exp(-18.5f * dt) : 0f;
        offEquipAnim = anim.smoothEquip ? offEquipAnim * (float) Math.exp(-18.5f * dt) : 0f;
        if (mainEquipAnim < 0.002f) mainEquipAnim = 0f;
        if (offEquipAnim < 0.002f) offEquipAnim = 0f;

        // 5. Weapon inspection state machine
        MinecraftClient mc = MinecraftClient.getInstance();
        boolean attackPressed = mc != null && mc.options != null && mc.options.attackKey.isPressed();
        boolean usePressed = mc != null && mc.options != null && mc.options.useKey.isPressed();
        boolean shouldCancelInspect = !anim.inspectionEnabled
                || player.handSwinging
                || player.isUsingItem()
                || attackPressed
                || usePressed
                || player.getMainHandStack().isEmpty()
                || player.getMainHandStack().getItem() instanceof FilledMapItem;

        if (inspectActive) {
            if (shouldCancelInspect) {
                inspectCancelling = true;
            }
            if (inspectCancelling) {
                inspectBlend = smooth(inspectBlend, 0f, dt, 16f);
                if (inspectBlend < 0.005f) {
                    inspectBlend = 0f;
                    inspectActive = false;
                    inspectCancelling = false;
                    inspectProgress = 0f;
                }
            } else {
                inspectBlend = smooth(inspectBlend, 1f, dt, 14f);
                float durationSec = getInspectionDuration(inspectCategory) / Math.max(0.4f, anim.inspectionSpeed);
                inspectProgress += dt / durationSec;
                if (inspectProgress >= 1.0f) {
                    inspectProgress = 1.0f;
                    inspectActive = false;
                    inspectCancelling = false;
                    inspectBlend = 0f;
                }
            }
        } else {
            inspectBlend = smooth(inspectBlend, 0f, dt, 16f);
        }

        if (inspectBlend > 0.002f) {
            computeInspectionPose(inspectCategory, inspectProgress, inspectBlend * globalInt);
        } else {
            outInspectTx = outInspectTy = outInspectTz = 0f;
            outInspectRx = outInspectRy = outInspectRz = 0f;
        }
    }

    /**
     * Applies camera-space position offsets (viewmodel XYZ + sway + inertia + jump/land + equip slide)
     * once at the start of HeldItemRenderer.renderFirstPersonItem.
     */
    public static void applyHandTranslation(MatrixStack matrices, Hand hand, Arm arm, ItemStack stack) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || !cfg.animations.enabled) return;

        FluxConfig.AnimationsConfig anim = cfg.animations;
        boolean isMain = hand == Hand.MAIN_HAND;
        int side = arm == Arm.RIGHT ? 1 : -1;

        float posX = isMain ? anim.mainX : anim.offX;
        float posY = isMain ? anim.mainY : anim.offY;
        float posZ = isMain ? anim.mainZ : anim.offZ;

        float equipT = isMain ? mainEquipAnim : offEquipAnim;
        float equipX = side * 0.045f * equipT;
        float equipY = -0.025f * equipT;
        float equipZ = 0.05f * equipT;

        // Suppress excessive sway/sprint displacement while inspecting so inspection stays centered & crisp
        float inspectDamp = isMain ? (1f - inspectBlend * 0.75f) : 1f;

        float tx = side * posX + (outSwayX + outInertiaX) * inspectDamp + equipX;
        float ty = posY + (outSwayY + outInertiaY + outMoveY) * inspectDamp + equipY;
        float tz = posZ + equipZ;

        matrices.translate(tx, ty, tz);
    }

    /**
     * Applies item-local scale, user rotation, sprint cant, inertia roll, and weapon inspection
     * once inside HeldItemRenderer.renderItem when renderMode.isFirstPerson().
     * Returns true if matrices.push() was called and must be popped at RETURN.
     */
    public static boolean applyItemTransform(MatrixStack matrices, ItemStack stack, boolean isMainHand, Arm arm) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || !cfg.animations.enabled) return false;
        if (stack == null || stack.isEmpty() || stack.getItem() instanceof FilledMapItem) return false;

        FluxConfig.AnimationsConfig anim = cfg.animations;
        int side = arm == Arm.RIGHT ? 1 : -1;

        float userScale = isMainHand ? anim.mainScale : anim.offScale;
        float spearScale = (anim.smallSpear && isSpearOrTrident(stack)) ? 0.62f : 1.0f;
        float finalScale = MathHelper.clamp(userScale * spearScale, 0.35f, 2.0f);

        float rotX = isMainHand ? anim.mainRotX : anim.offRotX;
        float rotY = isMainHand ? anim.mainRotY : anim.offRotY;
        float rotZ = isMainHand ? anim.mainRotZ : anim.offRotZ;

        float equipT = isMainHand ? mainEquipAnim : offEquipAnim;
        float inspectDamp = isMainHand ? (1f - inspectBlend * 0.85f) : 1f;

        matrices.push();

        // 1. CS-style inspection offset (in item-local space, respecting user scale & base position)
        if (isMainHand && inspectBlend > 0.002f) {
            matrices.translate(side * outInspectTx, outInspectTy, outInspectTz);
        }
        if (spearScale < 0.99f) {
            matrices.translate(0.0f, 0.06f, 0.04f);
        }

        // 2. Rotations (inspection + user rotation + sprint cant + inertia roll + equip tilt)
        float rx = rotX + (outSprintRotX) * inspectDamp;
        float ry = side * rotY + side * (outSprintRotY + outInertiaRotY) * inspectDamp;
        float rz = side * rotZ + side * (outSprintRotZ + outSwayRotZ + outInertiaRotZ) * inspectDamp;

        if (isMainHand && inspectBlend > 0.002f) {
            rx += outInspectRx;
            ry += side * outInspectRy;
            rz += side * outInspectRz;
        }

        if (Math.abs(ry) > 0.01f) matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(ry));
        if (Math.abs(rx) > 0.01f) matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rx));
        if (Math.abs(rz) > 0.01f) matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rz));

        // 3. Unified scale
        if (Math.abs(finalScale - 1.0f) > 0.001f) {
            matrices.scale(finalScale, finalScale, finalScale);
        }
        return true;
    }

    public static boolean isSpearOrTrident(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Item item = stack.getItem();
        if (item == Items.TRIDENT || item instanceof TridentItem) return true;
        String path = Registries.ITEM.getId(item).getPath();
        return path.endsWith("_spear") || path.equals("spear");
    }

    public static ItemCategory classifyItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return ItemCategory.GENERIC;
        Item item = stack.getItem();
        if (item instanceof ShieldItem) return ItemCategory.SHIELD;
        if (item instanceof BowItem) return ItemCategory.BOW;
        if (item instanceof CrossbowItem) return ItemCategory.CROSSBOW;
        if (isSpearOrTrident(stack)) return ItemCategory.SPEAR;
        String path = Registries.ITEM.getId(item).getPath();
        if (path.endsWith("_sword")) return ItemCategory.SWORD;
        if (path.endsWith("_axe")) return ItemCategory.AXE;
        if (path.endsWith("_pickaxe") || path.endsWith("_shovel") || path.endsWith("_hoe")) return ItemCategory.TOOL;
        return ItemCategory.GENERIC;
    }

    private static float getInspectionDuration(ItemCategory cat) {
        return switch (cat) {
            case SWORD -> 2.65f;
            case AXE -> 2.50f;
            case TOOL -> 2.35f;
            case BOW, CROSSBOW -> 2.45f;
            case SHIELD -> 2.20f;
            case SPEAR -> 2.55f;
            case GENERIC -> 2.05f;
        };
    }

    /**
     * Handcrafted, multi-phase Counter-Strike-inspired inspection keyframes per item type.
     */
    private static void computeInspectionPose(ItemCategory cat, float p, float intensity) {
        float enter = smoothstep(0.0f, 0.16f, p);
        float exit = 1.0f - smoothstep(0.80f, 1.0f, p);
        float env = enter * exit * intensity;
        float mid = smoothstep(0.22f, 0.56f, p);
        float flip = smoothstep(0.45f, 0.72f, p);
        float gleam = (float) Math.sin(p * Math.PI * 2.0);

        switch (cat) {
            case SWORD -> {
                // CS knife-style inspect: lift & bring forward, show flat of blade, flip to opposite bevel
                outInspectTx = (-0.08f + 0.03f * flip) * env;
                outInspectTy = (0.06f + 0.02f * gleam) * env;
                outInspectTz = (-0.06f) * env;
                outInspectRx = (-22f + 16f * mid - 12f * flip) * env;
                outInspectRy = (58f - 106f * flip) * env;
                outInspectRz = (20f - 44f * flip + 6f * gleam) * env;
            }
            case AXE -> {
                // Heavy tactical axe inspect: cant head toward camera, admire bevel, heft roll
                outInspectTx = (-0.06f) * env;
                outInspectTy = (0.07f + 0.015f * gleam) * env;
                outInspectTz = (-0.05f) * env;
                outInspectRx = (-28f + 10f * mid) * env;
                outInspectRy = (44f - 76f * flip) * env;
                outInspectRz = (32f - 48f * flip) * env;
            }
            case TOOL -> {
                // Pickaxe / shovel / hoe: raise head into center-left, inspect tip & edge
                outInspectTx = (-0.07f) * env;
                outInspectTy = (0.06f) * env;
                outInspectTz = (-0.05f) * env;
                outInspectRx = (-34f + 14f * mid) * env;
                outInspectRy = (52f - 80f * flip) * env;
                outInspectRz = (18f - 32f * flip) * env;
            }
            case BOW, CROSSBOW -> {
                // Cant bow horizontally across view to inspect limbs and string tension
                outInspectTx = (-0.09f) * env;
                outInspectTy = (0.05f + 0.015f * gleam) * env;
                outInspectTz = (-0.04f) * env;
                outInspectRx = (-12f + 8f * gleam) * env;
                outInspectRy = (28f - 42f * flip) * env;
                outInspectRz = (52f - 22f * mid) * env;
            }
            case SHIELD -> {
                // Bring shield forward and angle face toward camera to admire trim/banner
                outInspectTx = (-0.11f) * env;
                outInspectTy = (0.03f + 0.015f * gleam) * env;
                outInspectTz = (-0.08f) * env;
                outInspectRx = (-10f + 8f * gleam) * env;
                outInspectRy = (-42f + 22f * flip) * env;
                outInspectRz = (-12f + 14f * mid) * env;
            }
            case SPEAR -> {
                // Diagonal polearm showcase with axial wrist roll
                outInspectTx = (-0.07f) * env;
                outInspectTy = (0.06f) * env;
                outInspectTz = (-0.06f) * env;
                outInspectRx = (-42f + 14f * mid) * env;
                outInspectRy = (38f - 64f * flip) * env;
                outInspectRz = (26f - 38f * flip) * env;
            }
            case GENERIC -> {
                // Clean profile turn for blocks, potions, totems, food, etc.
                outInspectTx = (-0.05f) * env;
                outInspectTy = (0.05f + 0.015f * gleam) * env;
                outInspectTz = (-0.04f) * env;
                outInspectRx = (-18f + 10f * gleam) * env;
                outInspectRy = (46f - 82f * flip) * env;
                outInspectRz = (14f - 26f * flip) * env;
            }
        }
    }

    private static float smooth(float cur, float target, float dt, float speed) {
        return cur + (target - cur) * (1f - (float) Math.exp(-speed * dt));
    }

    private static float smoothstep(float edge0, float edge1, float x) {
        float t = MathHelper.clamp((x - edge0) / Math.max(0.0001f, edge1 - edge0), 0f, 1f);
        return t * t * (3f - 2f * t);
    }
}
