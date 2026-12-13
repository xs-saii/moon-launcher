package com.fluxlauncher.mod.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientLoginNetworkHandler;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Universal Cracked & Offline Session Handshake Handler.
 * Intercepts joinServerSession when running with an offline/cracked account,
 * preventing bogus client-side "Invalid session" disconnects and enabling
 * seamless connection to cracked servers and offline networks.
 */
@Mixin(ClientLoginNetworkHandler.class)
public abstract class ClientLoginNetworkHandlerMixin {

    @Inject(method = "joinServerSession", at = @At("HEAD"), cancellable = true)
    private void flux$bypassJoinServerSession(String serverHash, CallbackInfoReturnable<Text> cir) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.getSession() != null) {
            String token = client.getSession().getAccessToken();
            // If token is null, empty, "0", or not a Microsoft JWT (doesn't contain dots)
            if (token == null || token.isEmpty() || token.equals("0") || !token.contains(".")) {
                // Return null so the client proceeds with the AES encryption handshake
                // without querying Mojang's session server.
                cir.setReturnValue(null);
            }
        }
    }
}
