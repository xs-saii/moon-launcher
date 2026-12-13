package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.feature.FreelookManager;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @Shadow
    protected abstract void moveBy(float x, float y, float z);

    @Shadow
    private float clipToSpace(float desiredCameraDistance) {
        throw new AssertionError();
    }

    @Shadow
    private float cameraY;

    @Shadow
    private float lastCameraY;

    @Inject(method = "update", at = @At("TAIL"))
    private void onUpdate(World area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
        if (FreelookManager.isActive()) {
            double eyeX = MathHelper.lerp((double) tickDelta, focusedEntity.lastX, focusedEntity.getX());
            double eyeY = MathHelper.lerp((double) tickDelta, focusedEntity.lastY, focusedEntity.getY()) + (double) MathHelper.lerp(tickDelta, this.lastCameraY, this.cameraY);
            double eyeZ = MathHelper.lerp((double) tickDelta, focusedEntity.lastZ, focusedEntity.getZ());

            setPos(eyeX, eyeY, eyeZ);
            setRotation(FreelookManager.getFreelookYaw(), FreelookManager.getFreelookPitch());
            moveBy(-clipToSpace(4.0f), 0.0f, 0.0f);
        }
    }
}
