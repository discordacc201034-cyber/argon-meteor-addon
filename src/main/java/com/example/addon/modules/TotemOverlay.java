package com.example.addon.modules;

import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.item.Items;

public class TotemOverlay extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    public boolean sendToggleMsg() {
        return false;
    }

    private final Setting<Double> opacity = sgGeneral.add(new DoubleSetting.Builder()
        .name("opacity")
        .description("Opacity of the red overlay.")
        .defaultValue(0.3)
        .min(0.0)
        .max(1.0)
        .sliderMin(0.0)
        .sliderMax(1.0)
        .build()
    );

    private final Setting<SettingColor> overlayColor = sgGeneral.add(new ColorSetting.Builder()
        .name("overlay-color")
        .description("Color of the overlay when no totem is in offhand.")
        .defaultValue(new SettingColor(255, 0, 0))
        .build()
    );

    public TotemOverlay() {
        super(AddonTemplate.CATEGORY_MAIN, "totem-overlay", "Shows a red screen when you don't have a totem in your offhand.");
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if (mc.player == null) return;

        boolean hasTotem = mc.player.getOffHandStack().getItem() == Items.TOTEM_OF_UNDYING;

        if (!hasTotem) {
            SettingColor color = overlayColor.get();
            color = new SettingColor(color.r, color.g, color.b, opacity.get().floatValue());

            int width = mc.getWindow().getScaledWidth();
            int height = mc.getWindow().getScaledHeight();
            event.drawContext.fill(0, 0, width, height, color.getPacked());
        }
    }
}
