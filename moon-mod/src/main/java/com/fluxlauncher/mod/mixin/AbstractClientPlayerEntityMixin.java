package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.feature.FluxCapeManager;
import com.fluxlauncher.mod.feature.FluxCosmeticsSync;
import com.fluxlauncher.mod.feature.FluxSkinManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.AssetInfo;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Applies custom Flux Client skin and selected custom cape to the local player in-game.
 */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin {

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void flux$applyCustomSkinAndCape(CallbackInfoReturnable<SkinTextures> cir) {
        if (!FluxConfigManager.get().masterEnabled) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null) return;

        SkinTextures orig = cir.getReturnValue();
        if (orig == null) return;

        AbstractClientPlayerEntity self = (AbstractClientPlayerEntity) (Object) this;
        SkinTextures customSkin;
        Identifier capeId;
        if (self == mc.player) {
            customSkin = FluxSkinManager.hasCustomSkin() ? FluxSkinManager.getCustomSkin() : null;
            capeId = FluxCapeManager.getActiveCapeId();
        } else {
            String peerName = self.getNameForScoreboard();
            customSkin = FluxCosmeticsSync.getRemoteSkin(self.getUuid(), peerName);
            capeId = FluxCosmeticsSync.getRemoteCape(self.getUuid(), peerName);
        }
        if (customSkin == null && capeId == null) return;

        AssetInfo.TextureAsset body = customSkin != null ? customSkin.body() : orig.body();
        AssetInfo.TextureAsset cape = capeId != null ? new AssetInfo.SkinAssetInfo(capeId, null) : orig.cape();
        AssetInfo.TextureAsset elytra = orig.elytra() != null
                ? orig.elytra()
                : new AssetInfo.SkinAssetInfo(Identifier.ofVanilla("textures/entity/equipment/wings/elytra.png"), null);
        var model = customSkin != null ? customSkin.model() : orig.model();

        cir.setReturnValue(new SkinTextures(body, cape, elytra, model, orig.secure()));
    }
}
