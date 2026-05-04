package com.example.addon.mixin;

import com.example.addon.modules.PaperRig;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public class ItemStackMixin {

    @Inject(method = "getName", at = @At("RETURN"), cancellable = true)
    private void onGetName(CallbackInfoReturnable<Text> cir) {
        try {
            PaperRig paperRig = PaperRig.get();
            if (paperRig != null && paperRig.isActive()) {
                Text original = cir.getReturnValue();
                if (original != null) {
                    String originalString = original.getString();
                    String riggedName = paperRig.getRiggedName((ItemStack)(Object)this, originalString);
                    if (riggedName != null) {
                        cir.setReturnValue(Text.literal(riggedName));
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

}
