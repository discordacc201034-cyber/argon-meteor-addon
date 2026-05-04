package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.LivingEntity;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class SpawnerProtect extends Module {
    private static final double BREAK_REACH = 5.0;

    public boolean sendToggleMsg() {
        return false;
    }
    private static final long LEAVE_DELAY_MS = 1000L;
    private static final float ROTATION_STEP = 12.0f;
    private static final long CHECK_DELAY_MS = 250L;
    private static final long CHECK_DELAY_MS_NEW_PILE = 500L;
    private static final int SPAWNERS_PER_STACK = 64;

    private static final int ENDER_CHEST_SIZE = 27;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRender = settings.createGroup("Visuals");

    private final Setting<Boolean> notificationSound = sgGeneral.add(
        new BoolSetting.Builder()
            .name("notification-sound")
            .description("Play a sound when a player is detected.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> storeInEnderChest = sgGeneral.add(
        new BoolSetting.Builder()
            .name("store-in-ender-chest")
            .description("Store spawners in ender chest before leaving.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> enableDiscordWebhook = sgGeneral.add(
        new BoolSetting.Builder()
            .name("discord-webhook")
            .description("Send notification via Discord webhook when leaving.")
            .defaultValue(false)
            .build()
    );

    private final Setting<String> discordWebhookUrl = sgGeneral.add(
        new StringSetting.Builder()
            .name("webhook-url")
            .description("Discord webhook URL to send notifications to.")
            .defaultValue("")
            .visible(enableDiscordWebhook::get)
            .build()
    );

    private final Setting<Boolean> renderSpawners = sgRender.add(
        new BoolSetting.Builder()
            .name("render-spawners")
            .description("Render all detected spawners with a scanning effect.")
            .defaultValue(true)
            .build()
    );

    private final Setting<SettingColor> spawnerColor = sgRender.add(
        new ColorSetting.Builder()
            .name("spawner-color")
            .description("Color for spawner boxes.")
            .defaultValue(new SettingColor(0, 200, 255, 255))
            .build()
    );

    private final Setting<Boolean> renderTarget = sgRender.add(
        new BoolSetting.Builder()
            .name("render-target-player")
            .description("Render detected player with an alert box.")
            .defaultValue(true)
            .build()
    );

    private final Setting<SettingColor> targetColor = sgRender.add(
        new ColorSetting.Builder()
            .name("target-color")
            .description("Color for the detected player alert.")
            .defaultValue(new SettingColor(255, 40, 40, 255))
            .build()
    );

    private final Setting<Boolean> renderEnderChest = sgRender.add(
        new BoolSetting.Builder()
            .name("render-ender-chest")
            .description("Render ender chest with a storage glow.")
            .defaultValue(true)
            .build()
    );

    private final Setting<SettingColor> enderChestColor = sgRender.add(
        new ColorSetting.Builder()
            .name("ender-chest-color")
            .description("Color for ender chest box.")
            .defaultValue(new SettingColor(130, 0, 200, 255))
            .build()
    );

    private final Setting<Boolean> renderCurrentBreak = sgRender.add(
        new BoolSetting.Builder()
            .name("render-breaking")
            .description("Render the currently breaking spawner with a crack effect.")
            .defaultValue(true)
            .build()
    );

    private final Setting<SettingColor> breakColor = sgRender.add(
        new ColorSetting.Builder()
            .name("break-color")
            .description("Color for the breaking spawner.")
            .defaultValue(new SettingColor(255, 165, 0, 255))
            .build()
    );

    private final Setting<Boolean> showStateHUD = sgRender.add(
        new BoolSetting.Builder()
            .name("state-hud")
            .description("Show current state as a HUD overlay.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> renderTracers = sgRender.add(
        new BoolSetting.Builder()
            .name("render-tracers")
            .description("Draw tracers to spawners and target.")
            .defaultValue(true)
            .build()
    );

    private enum State {
        IDLE,
        BREAKING,
        WAITING_FOR_CHECK,
        OPENING_ENDER_CHEST,
        STORING,
        LEAVING
    }

    private State state = State.IDLE;
    private List<BlockPos> allSpawners = new ArrayList<>();
    private BlockPos currentSpawner = null;
    private BlockPos breakingSpawner = null;
    private long leaveAt = -1L;
    private boolean notifiedThisDetection = false;
    private boolean brokeAnySpawner = false;
    private BlockPos enderChestPos = null;
    private int storeTick = 0;
    private long checkAt = -1L;
    private int spawnersBrokenAtCurrentPile = 0;
    private boolean isNewPileCheck = false;
    private String detectedPlayerName = null;
    private float pulsePhase = 0f;
    private PlayerEntity detectedPlayer = null;

    public SpawnerProtect() {
        super(AddonTemplate.CATEGORY_MAIN, "spawner-protect", "Breaks spawners, stores in ender chest, then leaves.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.world == null || mc.player == null || mc.interactionManager == null) return;

        switch (state) {
            case IDLE, BREAKING -> handleBreaking();
            case WAITING_FOR_CHECK -> handleWaitingForCheck();
            case OPENING_ENDER_CHEST -> handleOpeningEnderChest();
            case STORING -> handleStoring();
            case LEAVING -> handleLeaving();
        }
    }

    private void handleBreaking() {
        if (!isOtherPlayerDetected()) {
            resetState();
            return;
        }

        if (detectedPlayerName == null) {
            detectedPlayerName = getDetectedPlayerName();
        }

        mc.options.sneakKey.setPressed(true);

        if (!notifiedThisDetection && notificationSound.get()) {
            notifiedThisDetection = true;
            mc.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), 1.0f, 1.15f);
        }

        if (allSpawners.isEmpty()) {
            allSpawners = findAllReachableSpawners();
        }

        if (!allSpawners.isEmpty()) {
            leaveAt = -1L;
            state = State.BREAKING;

            if (!switchToPickaxe()) return;

            currentSpawner = allSpawners.get(0);
            smoothLookAtBlock(currentSpawner);
            mineSpawner(currentSpawner);
            return;
        }

        currentSpawner = null;
        stopBreaking();

        if (!brokeAnySpawner) return;

        if (storeInEnderChest.get() && hasSpawnersInInventory()) {
            mc.options.sneakKey.setPressed(false);
            BlockPos ec = findEnderChest();
            if (ec != null) {
                enderChestPos = ec;
                state = State.OPENING_ENDER_CHEST;
                storeTick = 0;
                return;
            } else {
                ChatUtils.info("SpawnerProtect", "No Ender Chest found nearby - leaving without storing.");
            }
        }

        state = State.LEAVING;
        leaveAt = System.currentTimeMillis() + LEAVE_DELAY_MS;
    }

    private void handleOpeningEnderChest() {
        if (enderChestPos == null) {
            state = State.LEAVING;
            leaveAt = System.currentTimeMillis() + LEAVE_DELAY_MS;
            return;
        }

        mc.options.sneakKey.setPressed(false);
        smoothLookAtBlock(enderChestPos);

        mc.interactionManager.interactBlock(
            mc.player,
            Hand.MAIN_HAND,
            new net.minecraft.util.hit.BlockHitResult(
                Vec3d.ofCenter(enderChestPos),
                Direction.UP,
                enderChestPos,
                false
            )
        );

        storeTick = 0;
        state = State.STORING;
    }

    private void handleStoring() {
        storeTick++;

        if (!(mc.currentScreen instanceof HandledScreen screen)) {
            if (storeTick > 20) {
                state = State.LEAVING;
                leaveAt = System.currentTimeMillis() + LEAVE_DELAY_MS;
            }
            return;
        }

        if (storeTick < 3) return;

        ScreenHandler handler = screen.getScreenHandler();
        int totalSlots = handler.slots.size();

        int chestSize = ENDER_CHEST_SIZE;

        if (totalSlots < chestSize) {
            mc.player.closeHandledScreen();
            state = State.LEAVING;
            leaveAt = System.currentTimeMillis() + LEAVE_DELAY_MS;
            return;
        }

        for (int guiSlot = chestSize; guiSlot < totalSlots; guiSlot++) {
            ItemStack stack = handler.slots.get(guiSlot).getStack();

            if (stack.isEmpty()) continue;
            if (stack.getItem() != Items.SPAWNER) continue;

            mc.interactionManager.clickSlot(
                handler.syncId,
                guiSlot,
                0,
                SlotActionType.QUICK_MOVE,
                mc.player
            );

            return;
        }

        mc.player.closeHandledScreen();
        state = State.LEAVING;
        leaveAt = System.currentTimeMillis() + LEAVE_DELAY_MS;
    }

    private void handleWaitingForCheck() {
        if (checkAt == -1L) {
            long delay = isNewPileCheck ? CHECK_DELAY_MS_NEW_PILE : CHECK_DELAY_MS;
            checkAt = System.currentTimeMillis() + delay;
            isNewPileCheck = false;
            return;
        }

        if (System.currentTimeMillis() >= checkAt) {
            checkAt = -1L;

            if (mc.world.getBlockState(currentSpawner).isOf(Blocks.SPAWNER)) {
                state = State.BREAKING;
                mineSpawner(currentSpawner);
            } else {
                allSpawners.removeIf(pos -> pos.equals(currentSpawner));

                if (!allSpawners.isEmpty()) {
                    currentSpawner = allSpawners.get(0);
                    state = State.BREAKING;
                    mineSpawner(currentSpawner);
                } else {
                    currentSpawner = null;
                    stopBreaking();

                    if (!brokeAnySpawner) return;

                    if (storeInEnderChest.get() && hasSpawnersInInventory()) {
                        mc.options.sneakKey.setPressed(false);
                        BlockPos ec = findEnderChest();
                        if (ec != null) {
                            enderChestPos = ec;
                            state = State.OPENING_ENDER_CHEST;
                            storeTick = 0;
                            return;
                        } else {
                            ChatUtils.info("SpawnerProtect", "No Ender Chest found nearby - leaving without storing.");
                        }
                    }

                    state = State.LEAVING;
                    leaveAt = System.currentTimeMillis() + LEAVE_DELAY_MS;
                }
            }
        }
    }

    private void handleLeaving() {
        if (leaveAt == -1L) {
            leaveAt = System.currentTimeMillis() + LEAVE_DELAY_MS;
            return;
        }

        if (hasSpawnersNearby()) {
            allSpawners.clear();
            state = State.BREAKING;
            leaveAt = -1L;
            return;
        }

        if (System.currentTimeMillis() >= leaveAt && mc.getNetworkHandler() != null) {
            if (detectedPlayerName != null) {
                sendDiscordWebhook(detectedPlayerName);
            }
            mc.getNetworkHandler().getConnection().disconnect(
                Text.of("Spawner Protect"));
            this.toggle();
        }
    }

    private BlockPos findEnderChest() {
        if (mc.player == null || mc.world == null) return null;
        BlockPos playerPos = mc.player.getBlockPos();

        BlockPos nearest = null;
        double nearestDist = Double.MAX_VALUE;

        for (int x = -10; x <= 10; x++) {
            for (int y = -5; y <= 5; y++) {
                for (int z = -10; z <= 10; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    if (!mc.world.getBlockState(pos).isOf(Blocks.ENDER_CHEST)) continue;

                    double dist = mc.player.squaredDistanceTo(
                        pos.getX() + 0.5,
                        pos.getY() + 0.5,
                        pos.getZ() + 0.5
                    );

                    if (dist < nearestDist) {
                        nearestDist = dist;
                        nearest = pos.toImmutable();
                    }
                }
            }
        }
        return nearest;
    }

    private boolean hasSpawnersInInventory() {
        if (mc.player == null) return false;
        for (int i = 0; i < mc.player.getInventory().size(); i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!stack.isEmpty() && stack.getItem() == Items.SPAWNER) return true;
        }
        return false;
    }

    private boolean isOtherPlayerDetected() {
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player != mc.player) {
                detectedPlayer = player;
                return true;
            }
        }
        detectedPlayer = null;
        return false;
    }

    private String getDetectedPlayerName() {
        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player != mc.player) return player.getName().getString();
        }
        return "Unknown";
    }

    private List<BlockPos> findAllReachableSpawners() {
        List<BlockPos> spawners = new ArrayList<>();
        BlockPos playerPos = mc.player.getBlockPos();

        for (int x = -5; x <= 5; x++) {
            for (int y = -5; y <= 5; y++) {
                for (int z = -5; z <= 5; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    if (!mc.world.getBlockState(pos).isOf(Blocks.SPAWNER)) continue;

                    double distance = mc.player.squaredDistanceTo(
                        pos.getX() + 0.5,
                        pos.getY() + 0.5,
                        pos.getZ() + 0.5
                    );

                    if (distance <= BREAK_REACH * BREAK_REACH) {
                        spawners.add(pos.toImmutable());
                    }
                }
            }
        }

        spawners.sort((a, b) -> {
            double distA = mc.player.squaredDistanceTo(
                a.getX() + 0.5, a.getY() + 0.5, a.getZ() + 0.5);
            double distB = mc.player.squaredDistanceTo(
                b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5);
            return Double.compare(distA, distB);
        });

        return spawners;
    }

    private boolean hasSpawnersNearby() {
        BlockPos playerPos = mc.player.getBlockPos();
        for (int x = -5; x <= 5; x++) {
            for (int y = -5; y <= 5; y++) {
                for (int z = -5; z <= 5; z++) {
                    BlockPos pos = playerPos.add(x, y, z);
                    if (!mc.world.getBlockState(pos).isOf(Blocks.SPAWNER)) continue;
                    double distance = mc.player.squaredDistanceTo(
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (distance <= BREAK_REACH * BREAK_REACH) return true;
                }
            }
        }
        return false;
    }

    private boolean switchToPickaxe() {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            Item item = stack.getItem();
            if (item == Items.WOODEN_PICKAXE
                || item == Items.STONE_PICKAXE
                || item == Items.IRON_PICKAXE
                || item == Items.GOLDEN_PICKAXE
                || item == Items.DIAMOND_PICKAXE
                || item == Items.NETHERITE_PICKAXE) {
                mc.player.getInventory().setSelectedSlot(i);
                return true;
            }
        }
        return false;
    }

    private void smoothLookAtBlock(BlockPos pos) {
        Vec3d eyes = mc.player.getEyePos();
        Vec3d target = new Vec3d(
            pos.getX() + 0.5,
            pos.getY() + 0.5,
            pos.getZ() + 0.5
        );

        double dx = target.x - eyes.x;
        double dy = target.y - eyes.y;
        double dz = target.z - eyes.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);

        float targetYaw   = (float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        float targetPitch = (float)(-Math.toDegrees(Math.atan2(dy, horizontal)));

        float newYaw   = stepAngle(mc.player.getYaw(), targetYaw, ROTATION_STEP);
        float newPitch = stepAngle(mc.player.getPitch(), targetPitch, ROTATION_STEP);

        mc.player.setYaw(newYaw);
        mc.player.setPitch(MathHelper.clamp(newPitch, -90.0f, 90.0f));
    }

    private float stepAngle(float current, float target, float maxStep) {
        float delta = MathHelper.wrapDegrees(target - current);
        delta = MathHelper.clamp(delta, -maxStep, maxStep);
        return current + delta;
    }

    private void mineSpawner(BlockPos pos) {
        if (!mc.world.getBlockState(pos).isOf(Blocks.SPAWNER)) {
            brokeAnySpawner = true;
            spawnersBrokenAtCurrentPile++;

            if (spawnersBrokenAtCurrentPile >= SPAWNERS_PER_STACK) {
                isNewPileCheck = true;
                spawnersBrokenAtCurrentPile = 0;
                state = State.WAITING_FOR_CHECK;
                checkAt = -1L;
            } else {
                state = State.WAITING_FOR_CHECK;
                checkAt = -1L;
            }

            stopBreaking();
            return;
        }

        Direction side = Direction.UP;

        if (breakingSpawner == null || !breakingSpawner.equals(pos)) {
            stopBreaking();
            breakingSpawner = pos;
            mc.interactionManager.attackBlock(pos, side);
        } else {
            mc.interactionManager.updateBlockBreakingProgress(pos, side);
        }

        mc.player.swingHand(Hand.MAIN_HAND);

        if (!mc.world.getBlockState(pos).isOf(Blocks.SPAWNER)) {
            brokeAnySpawner = true;
            spawnersBrokenAtCurrentPile++;

            if (spawnersBrokenAtCurrentPile >= SPAWNERS_PER_STACK) {
                isNewPileCheck = true;
                state = State.WAITING_FOR_CHECK;
                checkAt = -1L;
            } else {
                state = State.WAITING_FOR_CHECK;
                checkAt = -1L;
            }

            stopBreaking();
        }
    }

    private void stopBreaking() {
        if (mc.interactionManager != null) {
            mc.interactionManager.cancelBlockBreaking();
        }
        breakingSpawner = null;
    }

    private void resetState() {
        mc.options.sneakKey.setPressed(false);
        stopBreaking();
        allSpawners.clear();
        currentSpawner = null;
        state = State.IDLE;
        leaveAt = -1L;
        notifiedThisDetection = false;
        brokeAnySpawner = false;
        enderChestPos = null;
        storeTick = 0;
        checkAt = -1L;
        spawnersBrokenAtCurrentPile = 0;
        isNewPileCheck = false;
        detectedPlayerName = null;
        detectedPlayer = null;
    }

    private void sendDiscordWebhook(String playerName) {
        if (!enableDiscordWebhook.get()) return;
        String url = discordWebhookUrl.get();
        if (url == null || url.isEmpty()) return;

        new Thread(() -> {
            try {
                HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setDoOutput(true);

                String jsonPayload = "{"
                    + "\"content\": \"@everyone\","
                    + "\"embeds\": [{"
                    + "\"title\": \"Spawner Protect Activated\","
                    + "\"description\": \"A player was detected near your spawners. All spawners have been broken and stored.\","
                    + "\"color\": 16711680,"
                    + "\"fields\": [{"
                    + "\"name\": \"Player\","
                    + "\"value\": \"" + playerName + "\","
                    + "\"inline\": true"
                    + "}],"
                    + "\"timestamp\": \"" + java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").format(java.time.Instant.now().atZone(java.time.ZoneId.systemDefault())) + "\""
                    + "}]"
                    + "}";
                try (OutputStream os = connection.getOutputStream()) {
                    byte[] input = jsonPayload.getBytes(StandardCharsets.UTF_8);
                    os.write(input, 0, input.length);
                }

                connection.getResponseCode();
                connection.disconnect();
            } catch (Exception e) {
            }
        }).start();
    }

    @Override
    public void onDeactivate() {
        resetState();
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.world == null || mc.player == null) return;

        pulsePhase += 0.05f;
        float pulse = (float) Math.sin(pulsePhase) * 0.5f + 0.5f;

        Vec3d eyePos = mc.player.getEyePos();

        if (renderSpawners.get() && !allSpawners.isEmpty()) {
            SettingColor line = spawnerColor.get();
            SettingColor fill = new SettingColor(line.r, line.g, line.b, 25);

            for (int i = 0; i < allSpawners.size(); i++) {
                BlockPos pos = allSpawners.get(i);
                float offset = pulse * 0.08f + i * 0.02f;
                float alpha = (float) Math.max(0.1, 0.6 - i * 0.08);
                SettingColor glowColor = new SettingColor(line.r, line.g, line.b, (int) (line.a * alpha));

                event.renderer.box(
                    pos.getX() - offset, pos.getY() - offset, pos.getZ() - offset,
                    pos.getX() + 1 + offset, pos.getY() + 1 + offset, pos.getZ() + 1 + offset,
                    fill, glowColor, ShapeMode.Both, 0
                );

                if (renderTracers.get() && i < 3) {
                    Vec3d center = Vec3d.ofCenter(pos);
                    event.renderer.line(
                        eyePos.x, eyePos.y, eyePos.z,
                        center.x, center.y, center.z,
                        glowColor
                    );
                }
            }
        }

        if (renderCurrentBreak.get() && breakingSpawner != null) {
            BlockPos pos = breakingSpawner;
            SettingColor line = breakColor.get();
            SettingColor fill = new SettingColor(line.r, line.g, line.b, 40);

            float crackOffset = pulse * 0.12f;

            event.renderer.box(
                pos.getX() - crackOffset, pos.getY() - crackOffset, pos.getZ() - crackOffset,
                pos.getX() + 1 + crackOffset, pos.getY() + 1 + crackOffset, pos.getZ() + 1 + crackOffset,
                fill, line, ShapeMode.Both, 0
            );

            for (int i = 0; i < 4; i++) {
                float spread = pulse * 0.3f + i * 0.15f;
                float alpha = (float) (line.a * (0.4 - i * 0.08));
                SettingColor crackColor = new SettingColor(line.r, line.g, line.b, (int) alpha);

                event.renderer.box(
                    pos.getX() - spread, pos.getY() - spread, pos.getZ() - spread,
                    pos.getX() + 1 + spread, pos.getY() + 1 + spread, pos.getZ() + 1 + spread,
                    crackColor, crackColor, ShapeMode.Lines, 0
                );
            }

            if (renderTracers.get()) {
                Vec3d center = Vec3d.ofCenter(pos);
                event.renderer.line(
                    eyePos.x, eyePos.y, eyePos.z,
                    center.x, center.y, center.z,
                    line
                );
            }
        }

        if (renderTarget.get() && detectedPlayer != null && detectedPlayer.isAlive()) {
            Box box = detectedPlayer.getBoundingBox();
            SettingColor line = targetColor.get();

            for (int i = 3; i >= 0; i--) {
                float offset = 0.06f * (i + 1) + pulse * 0.04f;
                float alpha = (float) (line.a * (0.12f - i * 0.025f) * (0.5f + pulse * 0.5f));
                SettingColor glowColor = new SettingColor(line.r, (int) (line.g * 0.5f), (int) (line.b * 0.5f), (int) alpha);

                event.renderer.box(
                    box.minX - offset, box.minY - offset, box.minZ - offset,
                    box.maxX + offset, box.maxY + offset, box.maxZ + offset,
                    glowColor, glowColor, ShapeMode.Lines, 0
                );
            }

            SettingColor inner = new SettingColor(line.r, (int) (line.g * 0.6f), (int) (line.b * 0.6f), line.a);
            event.renderer.box(
                box.minX, box.minY, box.minZ,
                box.maxX, box.maxY, box.maxZ,
                inner, inner, ShapeMode.Lines, 0
            );

            if (renderTracers.get()) {
                Vec3d target = detectedPlayer.getLerpedPos(event.tickDelta).add(0, detectedPlayer.getStandingEyeHeight(), 0);
                event.renderer.line(
                    eyePos.x, eyePos.y, eyePos.z,
                    target.x, target.y, target.z,
                    new SettingColor(line.r, (int) (line.g * 0.4f), (int) (line.b * 0.4f), 180)
                );
            }
        }

        if (renderEnderChest.get() && enderChestPos != null && (state == State.OPENING_ENDER_CHEST || state == State.STORING)) {
            BlockPos pos = enderChestPos;
            SettingColor line = enderChestColor.get();
            SettingColor fill = new SettingColor(line.r, line.g, line.b, 30);

            float glow = pulse * 0.1f;
            event.renderer.box(
                pos.getX() - glow, pos.getY() - glow, pos.getZ() - glow,
                pos.getX() + 1 + glow, pos.getY() + 1 + glow, pos.getZ() + 1 + glow,
                fill, line, ShapeMode.Both, 0
            );

            for (int i = 2; i >= 0; i--) {
                float offset = pulse * 0.05f + i * 0.04f;
                float alpha = line.a * (1.0f - i * 0.25f);
                SettingColor outlineColor = new SettingColor(
                    (int) (line.r * (1.0f + i * 0.05f)),
                    (int) (line.g * (0.8f - i * 0.1f)),
                    (int) (line.b * (1.0f + i * 0.03f)),
                    (int) alpha
                );

                event.renderer.box(
                    pos.getX() - offset, pos.getY() - offset, pos.getZ() - offset,
                    pos.getX() + 1 + offset, pos.getY() + 1 + offset, pos.getZ() + 1 + offset,
                    outlineColor, outlineColor, ShapeMode.Lines, 0
                );
            }
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if (!showStateHUD.get()) return;
        if (mc.player == null || mc.world == null) return;

        String stateText;
        Color stateColor;

        switch (state) {
            case BREAKING:
                stateText = "BREAKING SPAWNERS";
                stateColor = new Color(255, 165, 0, 255);
                break;
            case WAITING_FOR_CHECK:
                stateText = "CHECKING";
                stateColor = new Color(255, 255, 0, 255);
                break;
            case OPENING_ENDER_CHEST:
                stateText = "OPENING ENDER CHEST";
                stateColor = new Color(130, 0, 200, 255);
                break;
            case STORING:
                stateText = "STORING SPAWNERS (" + spawnersBrokenAtCurrentPile + "/" + SPAWNERS_PER_STACK + ")";
                stateColor = new Color(130, 0, 200, 255);
                break;
            case LEAVING:
                stateText = "LEAVING";
                stateColor = new Color(255, 40, 40, 255);
                break;
            default:
                if (detectedPlayer != null) {
                    stateText = "DETECTED: " + detectedPlayerName;
                    stateColor = new Color(255, 40, 40, 255);
                } else {
                    return;
                }
        }

        float pulse = (float) Math.sin(pulsePhase) * 0.5f + 0.5f;
        int textWidth = mc.textRenderer.getWidth(stateText);
        int padding = 6;
        int boxWidth = textWidth + padding * 2;
        int boxHeight = 22;
        int x = event.screenWidth - boxWidth - 10;
        int y = 10;

        float borderAlpha = 0.5f + pulse * 0.5f;
        int borderColor = (int) (stateColor.a * borderAlpha) << 24 | stateColor.r << 16 | stateColor.g << 8 | stateColor.b;
        int textColor = stateColor.a << 24 | stateColor.r << 16 | stateColor.g << 8 | stateColor.b;

        event.drawContext.fill(x, y, x + boxWidth, y + boxHeight, 0xC80F0F19);
        event.drawContext.fill(x, y, x + boxWidth, y + 1, borderColor);
        event.drawContext.fill(x, y + boxHeight - 1, x + boxWidth, y + boxHeight, borderColor);
        event.drawContext.fill(x, y, x + 1, y + boxHeight, borderColor);
        event.drawContext.fill(x + boxWidth - 1, y, x + boxWidth, y + boxHeight, borderColor);

        event.drawContext.drawText(
            mc.textRenderer,
            stateText,
            x + padding,
            y + (boxHeight - mc.textRenderer.fontHeight) / 2,
            textColor,
            true
        );
    }
}
