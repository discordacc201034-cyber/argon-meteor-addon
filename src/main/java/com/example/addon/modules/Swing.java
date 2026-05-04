package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;

public class Swing extends Module {

    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    public boolean sendToggleMsg() {
        return false;
    }

    private final Setting<Integer> swingSpeed = sgGeneral.add(
        new IntSetting.Builder()
            .name("swing-speed")
            .description("Changes the swing animation.")
            .defaultValue(4)
            .min(1)
            .max(15)
            .sliderMax(15)
            .build()
    );

    private static final double BLUR_STRENGTH = 0.25;
    private static final int    BLUR_SAMPLES  = 10;
    private static final boolean MOTION_BLUR  = true;

    private final float[] swingHistory = new float[10];
    private int   historyIndex      = 0;
    private float lastSwingProgress = 0;

    public Swing() {
        super(AddonTemplate.CATEGORY_MAIN, "swing", "Custom swing animation with motion blur.");
    }

    @Override
    public void onDeactivate() {
        if (mc.player == null) return;
        mc.player.handSwingTicks = 0;
    }

    public int getSwingSpeed() {
        return swingSpeed.get();
    }

    public boolean isMotionBlurEnabled() {
        return MOTION_BLUR;
    }

    public double getBlurStrength() {
        return BLUR_STRENGTH;
    }

    public int getBlurSamples() {
        return BLUR_SAMPLES;
    }

    public void trackSwingProgress(float progress) {
        swingHistory[historyIndex % 10] = progress;
        historyIndex++;
        lastSwingProgress = progress;
    }

    public float getHistoryProgress(int stepsBack) {
        int index = ((historyIndex - 1 - stepsBack) % 10 + 10) % 10;
        return swingHistory[index];
    }

    public float getLastSwingProgress() {
        return lastSwingProgress;
    }
}
