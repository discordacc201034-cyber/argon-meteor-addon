package com.example.addon.mixin;

import com.example.addon.modules.PaperRig;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(ItemRenderer.class)
public class ItemRendererMixin {

    @Inject(method = "renderGuiItemModel", at = @At("HEAD"))
    private void onRenderGuiItemModel(ItemStack stack, CallbackInfo ci) {
        PaperRig paperRig = PaperRig.get();
        if (paperRig != null && paperRig.isActive() && paperRig.isRiggingEnabled()) {
            String originalName = stack.getName().getString();
            String riggedName = paperRig.getRiggedName(stack, originalName);
            if (riggedName != null) {
            }
        }
    }

}
