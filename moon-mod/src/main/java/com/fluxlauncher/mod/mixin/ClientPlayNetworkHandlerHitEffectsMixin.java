package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.feature.hiteffects.VanillaParticles;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.ParticleS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerHitEffectsMixin {
    @Inject(method = "onParticle", cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/network/NetworkThreadUtils;forceMainThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/listener/PacketListener;Lnet/minecraft/network/PacketApplyBatcher;)V"))
    private void flux$replaceAttackParticles(ParticleS2CPacket packet, CallbackInfo ci) {
        if (VanillaParticles.replacePacket(packet)) ci.cancel();
    }
}
