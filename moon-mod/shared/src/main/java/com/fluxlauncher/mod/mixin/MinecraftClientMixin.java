package com.fluxlauncher.mod.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.RunArgs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {

    @Inject(method = "getWindowTitle", at = @At("HEAD"), cancellable = true)
    private void flux$modifyWindowTitle(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue("Flux Minecraft " + SharedConstants.getGameVersion().name());
    }

    @Inject(method = "createUserApiService", at = @At("HEAD"), cancellable = true)
    private void flux$createUserApiService(YggdrasilAuthenticationService authService, RunArgs runArgs, CallbackInfoReturnable<UserApiService> cir) {
        if (runArgs != null && runArgs.network != null && runArgs.network.session != null) {
            String token = runArgs.network.session.getAccessToken();
            if (token == null || token.isEmpty() || token.equals("0") || !token.contains(".")) {
                cir.setReturnValue(UserApiService.OFFLINE);
            }
        }
    }
}
