package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.feature.FluxSkinManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin {

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void flux$getSkin(CallbackInfoReturnable<SkinTextures> cir) {
        if (FluxSkinManager.hasCustomSkin()) {
            MinecraftClient client = MinecraftClient.getInstance();
            AbstractClientPlayerEntity player = (AbstractClientPlayerEntity) (Object) this;
            boolean isLocalPlayer = false;
            if (client.player != null && (player == client.player || player.getUuid().equals(client.player.getUuid()))) {
                isLocalPlayer = true;
            } else if (client.getSession() != null && player.getNameForScoreboard().equalsIgnoreCase(client.getSession().getUsername())) {
                isLocalPlayer = true;
            }
            if (isLocalPlayer) {
                cir.setReturnValue(FluxSkinManager.getCustomSkin());
            }
        }
    }
}
