package com.fluxlauncher.mod.mixin;

import com.fluxlauncher.mod.config.FluxConfig;
import com.fluxlauncher.mod.config.FluxConfigManager;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.client.gui.hud.MessageIndicator;
import net.minecraft.network.message.MessageSignatureData;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

@Mixin(ChatHud.class)
public class ChatHudMixin {

    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static Pattern cachedSpamPattern = null;
    private static String cachedSpamRegex = null;

    @Inject(method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
            at = @At("HEAD"), cancellable = true)
    private void onAddMessage(Text message, MessageSignatureData signatureData, MessageIndicator indicator, CallbackInfo ci) {
        FluxConfig cfg = FluxConfigManager.get();
        if (!cfg.masterEnabled || !cfg.chat.filterSpam) return;

        String rawRegex = cfg.chat.spamFilterRegex;
        if (rawRegex != null && !rawRegex.trim().isEmpty()) {
            try {
                String trimmed = rawRegex.trim();
                if (!trimmed.equals(cachedSpamRegex) || cachedSpamPattern == null) {
                    cachedSpamRegex = trimmed;
                    cachedSpamPattern = Pattern.compile(".*(" + trimmed + ").*", Pattern.CASE_INSENSITIVE);
                }
                String str = message.getString();
                if (cachedSpamPattern.matcher(str).matches()) {
                    ci.cancel();
                }
            } catch (Exception ignored) {}
        }
    }

    @ModifyVariable(method = "addMessage(Lnet/minecraft/text/Text;Lnet/minecraft/network/message/MessageSignatureData;Lnet/minecraft/client/gui/hud/MessageIndicator;)V",
            at = @At("HEAD"), argsOnly = true)
    private Text modifyChatMessage(Text message) {
        FluxConfig cfg = FluxConfigManager.get();
        if (cfg.masterEnabled && cfg.chat.timestamps) {
            String time = LocalTime.now().format(TIME_FORMATTER);
            MutableText prefix = Text.literal("[" + time + "] ").formatted(Formatting.GRAY);
            return prefix.append(message);
        }
        return message;
    }
}
