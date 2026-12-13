package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfigManager;
import com.fluxlauncher.mod.feature.FluxCosmeticsSync;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.PlayerLikeEntity;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lunar Client-style custom player nametag heading using a native bitmap font glyph
 * for the Flux Crescent Star logo at the start of Flux users' usernames.
 */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMixin<AvatarlikeEntity extends PlayerLikeEntity>
        extends LivingEntityRenderer<AvatarlikeEntity, PlayerEntityRenderState, PlayerEntityModel> {

    protected PlayerEntityRendererMixin(EntityRendererFactory.Context ctx, PlayerEntityModel model, float shadowRadius) {
        super(ctx, model, shadowRadius);
    }

    @Unique
    private static final StyleSpriteSource.Font FLUX_NAMETAG_FONT =
            new StyleSpriteSource.Font(Identifier.of("fluxmod", "nametag"));

    @Inject(
        method = "renderLabelIfPresent(Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;Lnet/minecraft/client/render/state/CameraRenderState;)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void flux$renderCustomPlayerNametag(PlayerEntityRenderState pState, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState, CallbackInfo ci) {
        if (!FluxConfigManager.get().masterEnabled) return;
        Text label = pState.playerName != null ? pState.playerName : pState.displayName;
        if (label == null || pState.nameLabelPos == null) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        String playerName = label.getString();
        boolean isLocal = mc != null && mc.player != null && pState.id == mc.player.getId();
        boolean isFluxUser = isLocal || FluxCosmeticsSync.isFluxPeer(playerName);
        if (!isFluxUser) return;

        matrices.push();
        int yOff = pState.extraEars ? -10 : 0;
        Text prefixed = Text.empty()
                .append(Text.literal("\uE100").setStyle(Style.EMPTY.withFont(FLUX_NAMETAG_FONT).withColor(0xFFFFFFFF)))
                .append(Text.literal(" "))
                .append(label);

        queue.submitLabel(matrices, pState.nameLabelPos, yOff, prefixed, !pState.sneaking, pState.light, pState.squaredDistanceToCamera, cameraState);
        matrices.pop();
        ci.cancel();
    }
}
