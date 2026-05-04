package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.Blocks;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

public class SpawnerFinder extends Module {
    private static final int BOX_MARGIN = 6;

    public boolean sendToggleMsg() {
        return false;
    }
    private static final int BOX_PADDING = 5;
    private static final int BOX_HEIGHT = 16;
    private static final long NOTIFICATION_DURATION_MS = 5000L;

    private static final int SCAN_RANGE_XZ = 64;
    private static final int SCAN_RANGE_Y = 32;
    private static final int SCAN_INTERVAL = 20;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRendering = settings.createGroup("Rendering");

    private final Setting<SettingColor> espColor = sgRendering.add(
        new ColorSetting.Builder()
            .name("esp-color")
            .description("Color of the spawner ESP overlay.")
            .defaultValue(new SettingColor(225, 25, 25, 255))
            .build()
    );

    private final Setting<Boolean> notificationSound = sgGeneral.add(new BoolSetting.Builder()
        .name("notification-sound")
        .description("Play a sound when a new spawner is found.")
        .defaultValue(true)
        .build()
    );

    private final Set<BlockPos> trackedSpawners = new HashSet<>();
    private final Set<BlockPos> seenSpawners = new HashSet<>();

    private double menuAnimation = 0.0;
    private double menuTarget = 0.0;
    private double animationAccumulator = 0.0;
    private int scanTimer = 0;
    private long notificationUntil = 0L;

    public SpawnerFinder() {
        super(AddonTemplate.CATEGORY_ESP, "spawner-finder", "Shows tracers and outlines to normal mob spawners.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.world == null || mc.player == null) return;

        scanTimer++;
        if (scanTimer >= SCAN_INTERVAL) {
            scanTimer = 0;
            scanForSpawners();
            pruneTrackedSpawners();
        }

        if (System.currentTimeMillis() < notificationUntil) {
            menuTarget = 1.0;
        } else {
            menuTarget = 0.0;
        }
    }

    private void scanForSpawners() {
        BlockPos playerPos = mc.player.getBlockPos();

        for (int x = -SCAN_RANGE_XZ; x <= SCAN_RANGE_XZ; x++) {
            for (int y = -SCAN_RANGE_Y; y <= SCAN_RANGE_Y; y++) {
                for (int z = -SCAN_RANGE_XZ; z <= SCAN_RANGE_XZ; z++) {
                    BlockPos pos = playerPos.add(x, y, z);

                    if (!mc.world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) continue;
                    if (!mc.world.getBlockState(pos).isOf(Blocks.SPAWNER)) continue;

                    BlockPos immutablePos = pos.toImmutable();
                    trackedSpawners.add(immutablePos);

                    if (seenSpawners.add(immutablePos)) {
                        notificationUntil = System.currentTimeMillis() + NOTIFICATION_DURATION_MS;

                        if (notificationSound.get()) {
                            mc.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), 1.0f, 1.15f);
                        }
                    }
                }
            }
        }
    }

    private void pruneTrackedSpawners() {
        Iterator<BlockPos> iterator = trackedSpawners.iterator();

        while (iterator.hasNext()) {
            BlockPos pos = iterator.next();

            if (!mc.world.getChunkManager().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) continue;
            if (mc.world.getBlockState(pos).isOf(Blocks.SPAWNER)) continue;

            iterator.remove();
            seenSpawners.remove(pos);
        }
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.world == null || mc.player == null || RenderUtils.center == null) return;
        if (trackedSpawners.isEmpty()) return;

        SettingColor line = espColor.get();
        Color emptySide = new Color(0, 0, 0, 0);
        double startX = RenderUtils.center.x;
        double startY = RenderUtils.center.y;
        double startZ = RenderUtils.center.z;

        for (BlockPos pos : trackedSpawners) {
            double x1 = pos.getX();
            double y1 = pos.getY();
            double z1 = pos.getZ();
            double x2 = x1 + 1.0;
            double y2 = y1 + 1.0;
            double z2 = z1 + 1.0;

            double centerX = x1 + 0.5;
            double centerY = y1 + 0.5;
            double centerZ = z1 + 0.5;

            event.renderer.line(startX, startY, startZ, centerX, centerY, centerZ, line);
            event.depthRenderer.line(startX, startY, startZ, centerX, centerY, centerZ, line);

            event.renderer.box(
                x1, y1, z1,
                x2, y2, z2,
                emptySide,
                line,
                ShapeMode.Lines,
                0
            );

            event.depthRenderer.box(
                x1, y1, z1,
                x2, y2, z2,
                emptySide,
                line,
                ShapeMode.Lines,
                0
            );
        }
    }

    @EventHandler
    private void onRender2D(Render2DEvent event) {
        if (mc.world == null || mc.player == null) return;

        animationAccumulator += Utils.frameTime;

        while (animationAccumulator >= 0.05) {
            animationAccumulator -= 0.05;

            if (menuAnimation < menuTarget) {
                menuAnimation = Math.min(menuAnimation + 0.22, menuTarget);
            } else if (menuAnimation > menuTarget) {
                menuAnimation = Math.max(menuAnimation - 0.22, menuTarget);
            }
        }

        if (menuAnimation <= 0.0) return;

        String title = "Spawners Detected";
        int boxWidth = mc.textRenderer.getWidth(title) + BOX_PADDING * 2;

        int hiddenX = mc.getWindow().getScaledWidth() + 2;
        int shownX = mc.getWindow().getScaledWidth() - boxWidth - BOX_MARGIN;
        int x = (int) Math.round(MathHelper.lerp(menuAnimation, hiddenX, shownX));
        int y = BOX_MARGIN;

        SettingColor c = espColor.get();
        int boxColor = 0x90000000;
        int borderColor = (c.a << 24) | (c.r << 16) | (c.g << 8) | c.b;
        int titleColor = 0xFF000000 | (c.r << 16) | (c.g << 8) | c.b;

        event.drawContext.fill(x, y, x + boxWidth, y + BOX_HEIGHT, boxColor);
        drawBorder(event, x, y, boxWidth, BOX_HEIGHT, borderColor);

        event.drawContext.drawText(
            mc.textRenderer,
            title,
            x + BOX_PADDING,
            y + 4,
            titleColor,
            true
        );
    }

    private void drawBorder(Render2DEvent event, int x, int y, int width, int height, int color) {
        event.drawContext.fill(x, y, x + width, y + 1, color);
        event.drawContext.fill(x, y + height - 1, x + width, y + height, color);
        event.drawContext.fill(x, y, x + 1, y + height, color);
        event.drawContext.fill(x + width - 1, y, x + width, y + height, color);
    }

    @Override
    public void onDeactivate() {
        trackedSpawners.clear();
        seenSpawners.clear();
        menuAnimation = 0.0;
        menuTarget = 0.0;
        animationAccumulator = 0.0;
        scanTimer = 0;
        notificationUntil = 0L;
    }
}
