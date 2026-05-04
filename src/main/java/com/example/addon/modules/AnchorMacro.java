package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class AnchorMacro extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgUndetect = settings.createGroup("Anti-Detect");

    public boolean sendToggleMsg() {
        return false;
    }

    private final Setting<Integer> basePlaceDelay = sgGeneral.add(new IntSetting.Builder()
        .name("base-place-delay")
        .description("Base delay after placing anchor (ticks).")
        .defaultValue(3)
        .min(0)
        .max(20)
        .sliderMax(10)
        .build()
    );

    private final Setting<Integer> maxPlaceDelayRandom = sgGeneral.add(new IntSetting.Builder()
        .name("place-delay-random")
        .description("Max random delay added to place delay.")
        .defaultValue(3)
        .min(0)
        .max(10)
        .sliderMax(8)
        .build()
    );

    private final Setting<Integer> baseClickDelay = sgGeneral.add(new IntSetting.Builder()
        .name("base-click-delay")
        .description("Base delay between clicks (ticks).")
        .defaultValue(1)
        .min(0)
        .max(20)
        .sliderMax(10)
        .build()
    );

    private final Setting<Integer> maxClickDelayRandom = sgGeneral.add(new IntSetting.Builder()
        .name("click-delay-random")
        .description("Max random delay added between clicks.")
        .defaultValue(3)
        .min(0)
        .max(10)
        .sliderMax(8)
        .build()
    );

    private final Setting<Boolean> smoothRotate = sgUndetect.add(new BoolSetting.Builder()
        .name("smooth-rotate")
        .description("Smoothly rotate instead of snapping to target.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> rotateTicks = sgUndetect.add(new IntSetting.Builder()
        .name("rotate-ticks")
        .description("Ticks to complete smooth rotation.")
        .defaultValue(4)
        .min(1)
        .max(15)
        .sliderMax(10)
        .visible(smoothRotate::get)
        .build()
    );

    private final Setting<Boolean> blockWhileEating = sgUndetect.add(new BoolSetting.Builder()
        .name("block-while-eating")
        .description("Pause while using items.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> blockWhileMoving = sgUndetect.add(new BoolSetting.Builder()
        .name("block-while-moving")
        .description("Pause while moving.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> jitterClick = sgUndetect.add(new BoolSetting.Builder()
        .name("jitter-click")
        .description("Add tiny random offsets to click positions.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> returnToSlot = sgUndetect.add(new BoolSetting.Builder()
        .name("return-to-slot")
        .description("Return to original hotbar slot after completing macro.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> randomizeItems = sgUndetect.add(new BoolSetting.Builder()
        .name("randomize-items")
        .description("Randomize order of glowstone/anchor in hotbar selection when multiple exist.")
        .defaultValue(true)
        .build()
    );

    private int step = 0;
    private int timer = 0;
    private int currentDelay = 0;
    private BlockPos anchorPos = null;
    private int foundAnchorSlot = -1;
    private int foundGlowstoneSlot = -1;
    private int originalSlot = -1;

    private final Random random = new Random();
    private boolean rotating = false;

    public AnchorMacro() {
        super(AddonTemplate.CATEGORY_PVP, "anchor-macro", "Places anchor, charges with glowstone, and explodes it.");
    }

    @Override
    public void onActivate() {
        step = 0;
        timer = 0;
        currentDelay = 0;
        anchorPos = null;
        foundAnchorSlot = -1;
        foundGlowstoneSlot = -1;
        originalSlot = mc.player != null ? mc.player.getInventory().getSelectedSlot() : 0;
        rotating = false;
    }

    @Override
    public void onDeactivate() {
        step = 0;
        timer = 0;
        anchorPos = null;
        foundAnchorSlot = -1;
        foundGlowstoneSlot = -1;
        rotating = false;
    }

    private void smoothRotateTo(Vec3d pos) {
        if (!smoothRotate.get()) {
            Vec3d eye = mc.player.getEyePos();
            Vec3d dir = pos.subtract(eye).normalize();
            double yaw = Math.toDegrees(Math.atan2(dir.z, dir.x)) - 90;
            double pitch = -Math.toDegrees(Math.asin(dir.y));
            mc.player.setYaw((float) yaw);
            mc.player.setPitch((float) pitch);
            rotating = false;
            return;
        }

        Vec3d eye = mc.player.getEyePos();
        Vec3d dir = pos.subtract(eye).normalize();
        double yaw = Math.toDegrees(Math.atan2(dir.z, dir.x)) - 90;
        double pitch = -Math.toDegrees(Math.asin(dir.y));

        float startYaw = mc.player.getYaw();
        float startPitch = mc.player.getPitch();
        float targetYaw = (float) yaw;
        float targetPitch = (float) pitch;

        int ticks = rotateTicks.get();
        float yawDiff = targetYaw - startYaw;
        float pitchDiff = targetPitch - startPitch;
        while (yawDiff > 180) yawDiff -= 360;
        while (yawDiff < -180) yawDiff += 360;

        for (int i = 1; i <= ticks; i++) {
            float t = i / (float) ticks;
            mc.player.setYaw(startYaw + yawDiff * t);
            mc.player.setPitch(Math.min(90f, Math.max(-90f, startPitch + pitchDiff * t)));
        }

        mc.player.setYaw(targetYaw);
        mc.player.setPitch(targetPitch);
        rotating = false;
    }

    private int nextDelay(int base, int maxRand) {
        return base + random.nextInt(maxRand + 1);
    }

    private boolean isMoving() {
        return Math.abs(mc.player.getVelocity().x) > 0.001
            || Math.abs(mc.player.getVelocity().z) > 0.001
            || mc.player.isSprinting();
    }

    private boolean shouldBlock() {
        if (blockWhileEating.get() && mc.player.isUsingItem()) return true;
        if (blockWhileMoving.get() && isMoving()) return true;
        return false;
    }

    private void findItems() {
        if (mc.player == null) return;

        foundAnchorSlot = -1;
        foundGlowstoneSlot = -1;

        List<Integer> anchorSlots = new ArrayList<>();
        List<Integer> glowstoneSlots = new ArrayList<>();

        for (int i = 0; i < 9; i++) {
            try {
                Item item = mc.player.getInventory().getStack(i).getItem();
                if (item == Items.RESPAWN_ANCHOR) anchorSlots.add(i);
                if (item == Items.GLOWSTONE) glowstoneSlots.add(i);
            } catch (Exception ignored) {}
        }

        if (anchorSlots.isEmpty() || glowstoneSlots.isEmpty()) return;

        if (randomizeItems.get() && anchorSlots.size() > 1) {
            foundAnchorSlot = anchorSlots.get(random.nextInt(anchorSlots.size()));
        } else {
            foundAnchorSlot = anchorSlots.get(0);
        }

        if (randomizeItems.get() && glowstoneSlots.size() > 1) {
            foundGlowstoneSlot = glowstoneSlots.get(random.nextInt(glowstoneSlots.size()));
        } else {
            foundGlowstoneSlot = glowstoneSlots.get(0);
        }
    }

    private Vec3d getHitVec(BlockPos pos) {
        double jx = jitterClick.get() ? (random.nextDouble() - 0.5) * 0.08 : 0;
        double jy = jitterClick.get() ? (random.nextDouble() - 0.5) * 0.08 : 0;
        double jz = jitterClick.get() ? (random.nextDouble() - 0.5) * 0.08 : 0;
        return Vec3d.ofCenter(pos).add(jx, jy, jz);
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (mc.currentScreen != null) return;
        if (shouldBlock()) return;

        timer++;
        if (timer < currentDelay) return;

        if (rotating) {
            return;
        }

        switch (step) {
            case 0 -> {
                findItems();
                if (foundAnchorSlot == -1 || foundGlowstoneSlot == -1) {
                    toggle();
                    return;
                }

                if (mc.crosshairTarget == null || mc.crosshairTarget.getType() != HitResult.Type.BLOCK) {
                    toggle();
                    return;
                }

                BlockHitResult hit = (BlockHitResult) mc.crosshairTarget;
                BlockPos targetPos = hit.getBlockPos();

                BlockPos placePos;
                if (mc.world.getBlockState(targetPos).isReplaceable()) {
                    placePos = targetPos;
                } else {
                    placePos = targetPos.offset(hit.getSide());
                }

                anchorPos = placePos;
                Vec3d hitVec = getHitVec(anchorPos);

                switchToSlot(foundAnchorSlot);
                smoothRotateTo(hitVec);

                mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
                mc.player.swingHand(Hand.MAIN_HAND);

                step = 1;
                timer = 0;
                currentDelay = nextDelay(basePlaceDelay.get(), maxPlaceDelayRandom.get());
            }

            case 1 -> {
                switchToSlot(foundGlowstoneSlot);
                Vec3d glowVec = getHitVec(anchorPos);

                smoothRotateTo(glowVec);
                mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND,
                    new BlockHitResult(glowVec, Direction.UP, anchorPos, false));
                mc.player.swingHand(Hand.MAIN_HAND);

                step = 2;
                timer = 0;
                currentDelay = nextDelay(baseClickDelay.get(), maxClickDelayRandom.get());
            }

            case 2 -> {
                switchToSlot(foundAnchorSlot);
                Vec3d hitVec = getHitVec(anchorPos);

                smoothRotateTo(hitVec);
                mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND,
                    new BlockHitResult(hitVec, Direction.UP, anchorPos, false));
                mc.player.swingHand(Hand.MAIN_HAND);

                step = 3;
                timer = 0;
                currentDelay = 2;
            }

            case 3 -> {
                if (returnToSlot.get()) {
                    switchToSlot(originalSlot);
                }
                toggle();
            }
        }
    }

    private void switchToSlot(int slot) {
        if (mc.player.getInventory().getSelectedSlot() != slot) {
            mc.player.getInventory().setSelectedSlot(slot);
        }
    }
}
