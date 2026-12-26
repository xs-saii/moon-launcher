package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.worldhost.MoonWorldHostManager;
import net.minecraft.server.PlayerConfigEntry;
import net.minecraft.server.PlayerManager;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.net.SocketAddress;

/**
 * Enforces Moon World Host's Accept/Reject whitelist and 8-player cap
 * whenever hosting a singleplayer world over the internet (even in offline mode).
 */
@Mixin(PlayerManager.class)
public abstract class PlayerManagerWorldHostMixin {
    @Shadow
    public abstract int getCurrentPlayerCount();

    @Inject(method = "checkCanJoin", at = @At("HEAD"), cancellable = true)
    private void fluxmod$worldHostGate(SocketAddress address, PlayerConfigEntry entry, CallbackInfoReturnable<Text> cir) {
        if (!MoonWorldHostManager.isHosting()) return;
        String name = entry != null ? entry.name() : "";
        if (!MoonWorldHostManager.isAcceptedPlayer(name)) {
            cir.setReturnValue(Text.literal("Ask the host to accept your join request in Moon World Host."));
            return;
        }
        if (getCurrentPlayerCount() >= MoonWorldHostManager.getMaxPlayers()) {
            cir.setReturnValue(Text.literal("This hosted world is full (max " + MoonWorldHostManager.getMaxPlayers() + " players)."));
        }
    }
}
