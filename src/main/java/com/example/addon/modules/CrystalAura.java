package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.EndCrystalItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

public class CrystalAura extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgPlace = settings.createGroup("Place");
    private final SettingGroup sgBreak = settings.createGroup("Break");
    private final SettingGroup sgUndetect = settings.createGroup("Anti-Detect");

    public boolean sendToggleMsg() {
        return false;
    }

    private final Setting<Double> targetRange = sgGeneral.add(new DoubleSetting.Builder()
        .name("target-range")
        .description("Range to target players.")
        .defaultValue(6.0)
        .min(1.0)
        .max(12.0)
        .sliderMax(8.0)
        .build()
    );

    private final Setting<Double> placeRange = sgGeneral.add(new DoubleSetting.Builder()
        .name("place-range")
        .description("Range to place crystals.")
        .defaultValue(4.5)
        .min(1.0)
        .max(6.0)
        .sliderMax(5.0)
        .build()
    );

    private final Setting<Double> breakRange = sgGeneral.add(new DoubleSetting.Builder()
        .name("break-range")
        .description("Range to break crystals.")
        .defaultValue(4.5)
        .min(1.0)
        .max(6.0)
        .sliderMax(5.0)
        .build()
    );

    private final Setting<Boolean> autoSwitch = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-switch")
        .description("Automatically switch to crystals.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> breakDelay = sgBreak.add(new IntSetting.Builder()
        .name("break-delay")
        .description("Base delay between breaking crystals (ticks).")
        .defaultValue(2)
        .min(0)
        .max(10)
        .sliderMax(5)
        .build()
    );

    private final Setting<Integer> breakDelayRandom = sgBreak.add(new IntSetting.Builder()
        .name("break-delay-random")
        .description("Max random delay added to break delay.")
        .defaultValue(2)
        .min(0)
        .max(5)
        .sliderMax(4)
        .build()
    );

    private final Setting<Integer> placeDelay = sgPlace.add(new IntSetting.Builder()
        .name("place-delay")
        .description("Base delay between placing crystals (ticks).")
        .defaultValue(3)
        .min(0)
        .max(10)
        .sliderMax(6)
        .build()
    );

    private final Setting<Integer> placeDelayRandom = sgPlace.add(new IntSetting.Builder()
        .name("place-delay-random")
        .description("Max random delay added to place delay.")
        .defaultValue(2)
        .min(0)
        .max(5)
        .sliderMax(4)
        .build()
    );

    private final Setting<Boolean> placeOnObsidian = sgPlace.add(new BoolSetting.Builder()
        .name("obsidian-only")
        .description("Only place on obsidian/bedrock.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Double> minDamage = sgPlace.add(new DoubleSetting.Builder()
        .name("min-damage")
        .description("Minimum damage to place crystal.")
        .defaultValue(3.0)
        .min(0.0)
        .max(10.0)
        .sliderMax(6.0)
        .build()
    );

    private final Setting<Boolean> breakAll = sgBreak.add(new BoolSetting.Builder()
        .name("break-all")
        .description("Break all crystals in range.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> blockWhileEating = sgUndetect.add(new BoolSetting.Builder()
        .name("block-while-eating")
        .description("Pause while eating or using an item.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> blockWhileMining = sgUndetect.add(new BoolSetting.Builder()
        .name("block-while-mining")
        .description("Pause while actively mining.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> onlyInCombat = sgUndetect.add(new BoolSetting.Builder()
        .name("only-in-combat")
        .description("Only crystal-pvp when taking damage recently.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> combatTimeout = sgUndetect.add(new IntSetting.Builder()
        .name("combat-timeout")
        .description("Ticks after last damage to consider 'in combat'.")
        .defaultValue(80)
        .min(10)
        .max(200)
        .sliderMax(120)
        .visible(onlyInCombat::get)
        .build()
    );



    private int placeTimer = 0;
    private int breakTimer = 0;
    private int currentBreakDelay = 0;
    private int currentPlaceDelay = 0;
    private LivingEntity target = null;
    private final Random random = new Random();
    private int lastDamageTick = 0;
    private int tickCount = 0;

    public CrystalAura() {
        super(AddonTemplate.CATEGORY_PVP, "crystal-aura", "Advanced crystal aura with anti-detect features.");
    }

    @Override
    public void onActivate() {
        placeTimer = 0;
        breakTimer = 0;
        currentBreakDelay = calcDelay(breakDelay.get(), breakDelayRandom.get());
        currentPlaceDelay = calcDelay(placeDelay.get(), placeDelayRandom.get());
        target = null;
        lastDamageTick = 0;
        tickCount = 0;
    }

    private int calcDelay(int base, int randMax) {
        return base + random.nextInt(randMax + 1);
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.world == null) return;
        if (mc.interactionManager.isBreakingBlock()) return;

        tickCount++;

        if (mc.player.hurtTime > 0) {
            lastDamageTick = tickCount;
        }

        if (onlyInCombat.get() && (tickCount - lastDamageTick) > combatTimeout.get()) {
            return;
        }

        if (blockWhileEating.get() && mc.player.isUsingItem()) {
            return;
        }

        if (blockWhileMining.get() && mc.interactionManager.isBreakingBlock()) {
            return;
        }

        target = findTarget();
        if (target == null) return;

        if (breakTimer <= 0) {
            breakCrystals();
            breakTimer = currentBreakDelay;
            currentBreakDelay = calcDelay(breakDelay.get(), breakDelayRandom.get());
        } else {
            breakTimer--;
        }

        if (placeTimer <= 0) {
            placeCrystal();
            placeTimer = currentPlaceDelay;
            currentPlaceDelay = calcDelay(placeDelay.get(), placeDelayRandom.get());
        } else {
            placeTimer--;
        }
    }

    private LivingEntity findTarget() {
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;

        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof LivingEntity && entity != mc.player) {
                LivingEntity living = (LivingEntity) entity;
                double dist = mc.player.squaredDistanceTo(living);
                if (dist > targetRange.get() * targetRange.get()) continue;

                double score = dist;
                if (living instanceof PlayerEntity) {
                    score *= 0.5;
                }

                if (score < bestScore) {
                    best = living;
                    bestScore = score;
                }
            }
        }
        return best;
    }

    private void placeCrystal() {
        if (!hasCrystals()) return;
        if (target != null && target.getY() < mc.player.getY() - 1.0) return;

        BlockPos bestPlacement = findBestPlacePosition();
        if (bestPlacement == null) return;

        int crystalSlot = findCrystalSlot();
        if (crystalSlot == -1) return;

        if (autoSwitch.get() && mc.player.getInventory().getSelectedSlot() != crystalSlot) {
            mc.player.getInventory().setSelectedSlot(crystalSlot);
        }

        BlockPos placeAgainst = bestPlacement.down();
        Direction direction = Direction.UP;

        double jitterX = (random.nextDouble() - 0.5) * 0.08;
        double jitterY = (random.nextDouble() - 0.5) * 0.08;
        double jitterZ = (random.nextDouble() - 0.5) * 0.08;
        Vec3d hitPos = Vec3d.ofCenter(placeAgainst).add(jitterX, jitterY + 1.0, jitterZ);
        BlockHitResult hitResult = new BlockHitResult(hitPos, direction, placeAgainst, false);

        rotateTowards(hitPos);

        mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hitResult);
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    private BlockPos findBestPlacePosition() {
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;

        if (target == null) return null;

        BlockPos targetPos = target.getBlockPos();

        for (int x = -2; x <= 2; x++) {
            for (int y = -1; y <= 2; y++) {
                for (int z = -2; z <= 2; z++) {
                    BlockPos pos = targetPos.add(x, y, z);
                    if (!isValidPlacePosition(pos)) continue;

                    double damage = calculateDamage(pos, target);
                    if (damage < minDamage.get()) continue;

                    double distToPlayer = mc.player.squaredDistanceTo(Vec3d.ofCenter(pos));
                    double score = -damage * 10 + distToPlayer * 0.1;

                    if (score < bestScore) {
                        best = pos;
                        bestScore = score;
                    }
                }
            }
        }
        return best;
    }

    private boolean isValidPlacePosition(BlockPos pos) {
        if (mc.player.squaredDistanceTo(Vec3d.ofCenter(pos)) > placeRange.get() * placeRange.get()) {
            return false;
        }

        if (!mc.world.getBlockState(pos).isOf(Blocks.AIR)) {
            return false;
        }

        for (Entity entity : mc.world.getEntities()) {
            if (entity instanceof EndCrystalEntity && entity.getBlockPos().equals(pos)) {
                return false;
            }
        }

        BlockPos below = pos.down();
        Block baseBlock = mc.world.getBlockState(below).getBlock();

        if (placeOnObsidian.get()) {
            if (baseBlock != Blocks.OBSIDIAN && baseBlock != Blocks.BEDROCK && baseBlock != Blocks.END_STONE) {
                return false;
            }
        }

        if (!mc.world.getBlockState(pos.up()).isOf(Blocks.AIR)) {
            return false;
        }

        return true;
    }

    private void breakCrystals() {
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof EndCrystalEntity)) continue;

            double distance = mc.player.squaredDistanceTo(entity);
            if (distance > breakRange.get() * breakRange.get()) continue;

            if (target != null && target.getY() >= mc.player.getY() - 0.5) {
                Vec3d crystalCenter = new Vec3d(entity.getX(), entity.getY(), entity.getZ());
                rotateTowards(crystalCenter);

                if (breakAll.get()) {
                    mc.interactionManager.attackEntity(mc.player, entity);
                    mc.player.swingHand(Hand.MAIN_HAND);
                }
            }
        }
    }

    private boolean hasCrystals() {
        return findCrystalSlot() != -1;
    }

    private int findCrystalSlot() {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (stack.getItem() instanceof EndCrystalItem || stack.getItem() == Items.END_CRYSTAL) {
                return i;
            }
        }
        return -1;
    }

    private double calculateDamage(BlockPos crystalPos, LivingEntity target) {
        double distance = Math.sqrt(target.squaredDistanceTo(Vec3d.ofCenter(crystalPos)));
        if (distance > 6) return 0;

        double damage = 6.0 * (1.0 - distance / 6.0);

        int armor = target.getArmor();
        if (armor > 0) {
            damage *= (1.0 - armor / 25.0);
        }

        return Math.max(0, damage);
    }

    private void rotateTowards(Vec3d targetPos) {
        Vec3d eyePos = mc.player.getEyePos();
        Vec3d direction = targetPos.subtract(eyePos).normalize();

        double yaw = Math.toDegrees(Math.atan2(direction.z, direction.x)) - 90;
        double pitch = -Math.toDegrees(Math.asin(direction.y));

        mc.player.setYaw((float) yaw);
        mc.player.setPitch((float) pitch);
    }

}
