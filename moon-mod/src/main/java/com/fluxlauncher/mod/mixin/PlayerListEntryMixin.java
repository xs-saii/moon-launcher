package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.feature.FluxSkinManager;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.player.SkinTextures;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerListEntry.class)
public abstract class PlayerListEntryMixin {

    @Shadow @Final private GameProfile profile;

    @Inject(method = "getSkinTextures", at = @At("RETURN"), cancellable = true)
    private void flux$getSkinTextures(CallbackInfoReturnable<SkinTextures> cir) {
        if (FluxSkinManager.hasCustomSkin()) {
            MinecraftClient client = MinecraftClient.getInstance();
            boolean isLocalPlayer = false;
            if (this.profile != null) {
                if (client.player != null && this.profile.id().equals(client.player.getUuid())) {
                    isLocalPlayer = true;
                } else if (client.getSession() != null && this.profile.name().equalsIgnoreCase(client.getSession().getUsername())) {
                    isLocalPlayer = true;
                }
            }
            if (isLocalPlayer) {
                cir.setReturnValue(FluxSkinManager.getCustomSkin());
            }
        }
    }
}
