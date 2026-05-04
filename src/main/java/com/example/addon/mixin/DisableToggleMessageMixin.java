package com.example.addon.mixin;

import meteordevelopment.meteorclient.systems.modules.Module;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Module.class)
public class DisableToggleMessageMixin {
    @Inject(method = "sendToggledMsg", at = @At("HEAD"), cancellable = true)
    private void onSendToggledMsg(CallbackInfo ci) {
        ci.cancel();
    }
}
