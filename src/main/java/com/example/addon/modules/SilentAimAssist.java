package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.AttackEntityEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.mob.*;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.passive.*;
import net.minecraft.entity.passive.VillagerEntity;
import meteordevelopment.meteorclient.settings.EnumSetting;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import java.util.Random;

public class SilentAimAssist extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    public boolean sendToggleMsg() {
        return false;
    }

    private final Setting<Integer> speed = sgGeneral.add(new IntSetting.Builder()
        .name("speed")
        .description("How fast to aim at target.")
        .defaultValue(50)
        .min(1)
        .max(100)
        .sliderMax(100)
        .build()
    );

    private final Setting<Integer> smoothing = sgGeneral.add(new IntSetting.Builder()
        .name("smoothing")
        .description("How smooth the aim movement is (higher = smoother).")
        .defaultValue(100)
        .min(1)
        .max(100)
        .sliderMax(100)
        .build()
    );

    private final Setting<Boolean> players = sgGeneral.add(new BoolSetting.Builder()
        .name("players")
        .description("Target players.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> hostileMobs = sgGeneral.add(new BoolSetting.Builder()
        .name("hostile-mobs")
        .description("Target hostile mobs (zombies, skeletons, etc.).")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> passiveMobs = sgGeneral.add(new BoolSetting.Builder()
        .name("passive-mobs")
        .description("Target passive mobs (cows, pigs, sheep, etc.).")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> villagers = sgGeneral.add(new BoolSetting.Builder()
        .name("villagers")
        .description("Target villagers.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> neutralMobs = sgGeneral.add(new BoolSetting.Builder()
        .name("neutral-mobs")
        .description("Target neutral mobs (wolves, iron golems, etc.).")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> distance = sgGeneral.add(new IntSetting.Builder()
        .name("distance")
        .description("Maximum distance to target entities.")
        .defaultValue(4)
        .min(1)
        .max(6)
        .sliderMax(6)
        .build()
    );

    private final Setting<Boolean> onlyOnAttack = sgGeneral.add(new BoolSetting.Builder()
        .name("only-on-attack")
        .description("Only aim when attacking.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> throughWalls = sgGeneral.add(new BoolSetting.Builder()
        .name("through-walls")
        .description("Aim at entities through walls.")
        .defaultValue(false)
        .build()
    );

    public enum TargetPart {
        Head,
        Body,
        Legs
    }

    private final Setting<TargetPart> targetPart = sgGeneral.add(new EnumSetting.Builder<TargetPart>()
        .name("target-part")
        .description("Which part of the entity to aim at.")
        .defaultValue(TargetPart.Body)
        .build()
    );

    private LivingEntity target = null;
    private long lastAttackTime = 0;
    private final Random random = new Random();
    private long lastAimTime = 0;
    private long lastTargetCheck = 0;
    private double humanErrorX = 0;
    private double humanErrorY = 0;
    private float smoothTargetYaw = Float.NaN;
    private float smoothTargetPitch = Float.NaN;

    public SilentAimAssist() {
        super(AddonTemplate.CATEGORY_PVP, "silent-aim-assist", "Silent aim assist that helps you aim at entities.");
    }

    @Override
    public void onDeactivate() {
        target = null;
        lastAttackTime = 0;
        lastAimTime = 0;
        lastTargetCheck = 0;
        humanErrorX = 0;
        humanErrorY = 0;
        smoothTargetYaw = Float.NaN;
        smoothTargetPitch = Float.NaN;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.world == null) return;

        if (onlyOnAttack.get() && lastAttackTime == 0) {
            target = null;
            return;
        }

        if (lastAttackTime > 0 && System.currentTimeMillis() - lastAttackTime > 1700) {
            target = null;
            lastAttackTime = 0;
            return;
        }

        long currentTime = System.currentTimeMillis();
        if (currentTime - lastTargetCheck > 200) {
            lastTargetCheck = currentTime;
            LivingEntity newTarget = findTarget();
            if (newTarget != null) {
                if (target == null || !target.isAlive() ||
                    mc.player.squaredDistanceTo(newTarget) < mc.player.squaredDistanceTo(target) * 0.8) {
                    target = newTarget;
                }
            }
        }

        if (target != null && target.isAlive()) {
            aimAtTarget();
            return;
        }

        if (!onlyOnAttack.get()) {
            target = findTarget();
            if (target != null && target.isAlive()) {
                aimAtTarget();
            }
        }
    }

    @EventHandler
    private void onAttack(AttackEntityEvent event) {
        if (mc.player == null || mc.world == null) return;

        lastAttackTime = System.currentTimeMillis();

        target = findTarget();
        if (target != null && target.isAlive()) {
            aimAtTarget();
        }
    }

    private LivingEntity findTarget() {
        LivingEntity closestTarget = null;
        double closestDistance = Double.MAX_VALUE;
        Vec3d playerPos = mc.player.getEyePos();
        double maxDistanceSq = distance.get() * distance.get();

        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity)) continue;
            if (entity == mc.player) continue;
            if (!entity.isAlive()) continue;

            LivingEntity livingEntity = (LivingEntity) entity;

            double distanceSq = playerPos.squaredDistanceTo(entity.getEyePos());
            if (distanceSq > maxDistanceSq) continue;

            if (!shouldTarget(livingEntity)) continue;

            if (!throughWalls.get() && !mc.player.canSee(livingEntity)) continue;

            if (distanceSq < closestDistance) {
                closestDistance = distanceSq;
                closestTarget = livingEntity;
            }
        }

        return closestTarget;
    }

    private boolean shouldTarget(LivingEntity entity) {
        if (entity instanceof PlayerEntity) {
            return players.get();
        } else if (isHostileMob(entity)) {
            return hostileMobs.get();
        } else if (isPassiveMob(entity)) {
            return passiveMobs.get();
        } else if (isVillager(entity)) {
            return villagers.get();
        } else if (isNeutralMob(entity)) {
            return neutralMobs.get();
        }
        return false;
    }

    private boolean isHostileMob(LivingEntity entity) {
        return entity instanceof ZombieEntity ||
               entity instanceof SkeletonEntity ||
               entity instanceof SpiderEntity ||
               entity instanceof CreeperEntity ||
               entity instanceof EndermanEntity ||
               entity instanceof WitchEntity ||
               entity instanceof BlazeEntity ||
               entity instanceof GhastEntity ||
               entity instanceof SlimeEntity ||
               entity instanceof MagmaCubeEntity ||
               entity instanceof PiglinEntity ||
               entity instanceof HoglinEntity ||
               entity instanceof ZoglinEntity ||
               entity instanceof PhantomEntity ||
               entity instanceof GuardianEntity ||
               entity instanceof ElderGuardianEntity ||
               entity instanceof ShulkerEntity ||
               entity instanceof VexEntity ||
               entity instanceof EvokerEntity ||
               entity instanceof VindicatorEntity ||
               entity instanceof PillagerEntity ||
               entity instanceof RavagerEntity ||
               entity instanceof WitherEntity ||
               entity instanceof EnderDragonEntity;
    }

    private boolean isPassiveMob(LivingEntity entity) {
        return entity instanceof CowEntity ||
               entity instanceof PigEntity ||
               entity instanceof SheepEntity ||
               entity instanceof ChickenEntity ||
               entity instanceof RabbitEntity ||
               entity instanceof HorseEntity ||
               entity instanceof DonkeyEntity ||
               entity instanceof MuleEntity ||
               entity instanceof LlamaEntity ||
               entity instanceof CatEntity ||
               entity instanceof WolfEntity ||
               entity instanceof ParrotEntity ||
               entity instanceof BatEntity ||
               entity instanceof SquidEntity ||
               entity instanceof FishEntity ||
               entity instanceof FrogEntity ||
               entity instanceof TurtleEntity ||
               entity instanceof AxolotlEntity ||
               entity instanceof GlowSquidEntity ||
               entity instanceof GoatEntity ||
               entity instanceof OcelotEntity ||
               entity instanceof FoxEntity ||
               entity instanceof PandaEntity ||
               entity instanceof PolarBearEntity ||
               entity instanceof BeeEntity;
    }

    private boolean isVillager(LivingEntity entity) {
        return entity instanceof VillagerEntity ||
               entity instanceof WanderingTraderEntity;
    }

    private boolean isNeutralMob(LivingEntity entity) {
        return entity instanceof IronGolemEntity ||
               entity instanceof SnowGolemEntity ||
               entity instanceof EndermiteEntity ||
               entity instanceof ZombifiedPiglinEntity ||
               entity instanceof TraderLlamaEntity ||
               entity instanceof DolphinEntity ||
               entity instanceof PufferfishEntity ||
               entity instanceof TropicalFishEntity;
    }


    private void aimAtTarget() {
        if (target == null || !target.isAlive()) return;

        Vec3d targetPos;
        double targetHeight = target.getStandingEyeHeight();
        double entityHeight = target.getHeight();

        switch (targetPart.get()) {
            case Head:
                targetPos = target.getEyePos();
                break;
            case Body:
                double bodyY = target.getY() + entityHeight * 0.6;
                targetPos = new Vec3d(target.getX(), bodyY, target.getZ());
                break;
            case Legs:
                double legsY = target.getY() + entityHeight * 0.25;
                targetPos = new Vec3d(target.getX(), legsY, target.getZ());
                break;
            default:
                targetPos = target.getEyePos();
        }
        Vec3d playerPos = mc.player.getEyePos();

        double deltaX = targetPos.x - playerPos.x;
        double deltaY = targetPos.y - playerPos.y;
        double deltaZ = targetPos.z - playerPos.z;
        double horizontalDistance = Math.sqrt(deltaX * deltaX + deltaZ * deltaZ);

        if (horizontalDistance > distance.get()) return;

        Vec3d targetVelocity = target.getVelocity();
        Vec3d playerVelocity = mc.player.getVelocity();
        double predictionTime = 0.5;
        deltaX += (targetVelocity.x - playerVelocity.x) * predictionTime;
        deltaY += (targetVelocity.y - playerVelocity.y) * predictionTime;
        deltaZ += (targetVelocity.z - playerVelocity.z) * predictionTime;

        double predictedHorizontal = Math.sqrt(deltaX * deltaX + deltaZ * deltaZ);

        float targetYaw = (float) Math.toDegrees(Math.atan2(deltaZ, deltaX)) - 90.0f;
        float targetPitch = (float) -Math.toDegrees(Math.atan2(deltaY, predictedHorizontal));

        if (Float.isNaN(smoothTargetYaw)) {
            smoothTargetYaw = targetYaw;
            smoothTargetPitch = targetPitch;
        } else {
            float targetSmoothLerp = 0.6f;
            float yawDelta = MathHelper.wrapDegrees(targetYaw - smoothTargetYaw);
            float pitchDelta = MathHelper.wrapDegrees(targetPitch - smoothTargetPitch);
            smoothTargetYaw += yawDelta * targetSmoothLerp;
            smoothTargetPitch += pitchDelta * targetSmoothLerp;
        }

        float currentYaw = mc.player.getYaw();
        float currentPitch = mc.player.getPitch();

        float yawDiff = MathHelper.wrapDegrees(smoothTargetYaw - currentYaw);
        float pitchDiff = MathHelper.wrapDegrees(smoothTargetPitch - currentPitch);

        float smoothFactor = smoothing.get() / 100.0f;
        float baseLerp = 0.15f + smoothFactor * 0.40f;

        float yawStep = yawDiff * baseLerp;
        float pitchStep = pitchDiff * baseLerp;

        float minStep = 0.3f;
        if (Math.abs(yawDiff) > 0.5f && Math.abs(yawStep) < minStep) {
            yawStep = Math.signum(yawDiff) * minStep;
        }
        if (Math.abs(pitchDiff) > 0.5f && Math.abs(pitchStep) < minStep) {
            pitchStep = Math.signum(pitchDiff) * minStep;
        }

        yawStep += (random.nextFloat() - 0.5f) * 0.15f;
        pitchStep += (random.nextFloat() - 0.5f) * 0.1f;

        float maxStep = 15.0f;
        yawStep = MathHelper.clamp(yawStep, -maxStep, maxStep);
        pitchStep = MathHelper.clamp(pitchStep, -maxStep, maxStep);

        mc.player.setYaw(currentYaw + yawStep);
        mc.player.setPitch(currentPitch + pitchStep);
    }
}
