package com.example.addon.mixin;

import com.example.addon.modules.Swing;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public class MixinLivingEntity {

    @Inject(method = "getHandSwingDuration", at = @At("HEAD"), cancellable = true)
    private void modifySwingDuration(CallbackInfoReturnable<Integer> cir) {
        Swing swing = Modules.get().get(Swing.class);
        if (swing == null || !swing.isActive()) return;

        int duration = 21 - swing.getSwingSpeed();
        cir.setReturnValue(duration);
    }
}
