package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.util.*;

public class LightDebug extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgPerformance = settings.createGroup("Performance");

    public boolean sendToggleMsg() {
        return false;
    }

    private final Setting<Integer> scanInterval = sgGeneral.add(new IntSetting.Builder()
        .name("scan-interval")
        .description("How often to scan for deepslate (in ticks). 20 ticks = 1 second.")
        .defaultValue(60)
        .min(1)
        .max(600)
        .sliderMax(120)
        .build()
    );

    private final Setting<Double> scanRange = sgGeneral.add(new DoubleSetting.Builder()
        .name("scan-range")
        .description("Range to scan for deepslate blocks.")
        .defaultValue(64.0)
        .min(1.0)
        .max(256.0)
        .sliderMax(128.0)
        .build()
    );

    private final Setting<Boolean> showBlock = sgGeneral.add(new BoolSetting.Builder()
        .name("show-block")
        .description("Highlight the block below deepslate.")
        .defaultValue(true)
        .build()
    );

    private final Setting<SettingColor> lowLightColor = sgGeneral.add(new ColorSetting.Builder()
        .name("low-light-color")
        .description("Color for low light levels (0-7).")
        .defaultValue(new SettingColor(225, 25, 25, 255))
        .build()
    );

    private final Setting<SettingColor> mediumLightColor = sgGeneral.add(new ColorSetting.Builder()
        .name("medium-light-color")
        .description("Color for medium light levels (8-11).")
        .defaultValue(new SettingColor(225, 25, 25, 255))
        .build()
    );

    private final Setting<SettingColor> highLightColor = sgGeneral.add(new ColorSetting.Builder()
        .name("high-light-color")
        .description("Color for high light levels (12-15).")
        .defaultValue(new SettingColor(225, 25, 25, 255))
        .build()
    );

    private final Setting<Boolean> fill = sgGeneral.add(new BoolSetting.Builder()
        .name("fill")
        .description("Fill the blocks with color.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> chunksPerTick = sgPerformance.add(
        new IntSetting.Builder()
            .name("chunks-per-tick")
            .description("How many chunks to scan per tick. Lower = less lag.")
            .defaultValue(4)
            .min(1)
            .max(20)
            .sliderMax(20)
            .build()
    );

    private int timer = 0;
    private final List<BlockPos> positions = new ArrayList<>();
    private final List<Integer> lightLevels = new ArrayList<>();

    private final List<BlockPos> pendingPositions = new ArrayList<>();
    private final List<Integer> pendingLightLevels = new ArrayList<>();

    private final Queue<ChunkPos> scanQueue = new ArrayDeque<>();
    private boolean scanRunning = false;

    public LightDebug() {
        super(AddonTemplate.CATEGORY_ESP, "light-debug", "Shows light level under deepslate blocks.");
    }

    @Override
    public void onActivate() {
        timer = 0;
        positions.clear();
        lightLevels.clear();
        pendingPositions.clear();
        pendingLightLevels.clear();
        scanQueue.clear();
        scanRunning = false;
    }

    @EventHandler
    private void onTick(meteordevelopment.meteorclient.events.world.TickEvent.Pre event) {
        if (mc.player == null || mc.world == null) return;

        timer++;
        if (timer >= scanInterval.get()) {
            timer = 0;
            startNewScan();
        }

        int cpt = chunksPerTick.get();
        if (scanRunning) {
            int processed = 0;
            while (!scanQueue.isEmpty() && processed < cpt) {
                ChunkPos cp = scanQueue.poll();
                if (mc.world.isChunkLoaded(cp.x, cp.z)) {
                    scanChunk(cp);
                }
                processed++;
            }

            if (scanQueue.isEmpty()) {
                positions.clear();
                lightLevels.clear();
                positions.addAll(pendingPositions);
                lightLevels.addAll(pendingLightLevels);
                pendingPositions.clear();
                pendingLightLevels.clear();
                scanRunning = false;
            }
        }
    }

    private void startNewScan() {
        pendingPositions.clear();
        pendingLightLevels.clear();
        scanQueue.clear();
        scanRunning = true;

        BlockPos playerPos = mc.player.getBlockPos();
        int range = scanRange.get().intValue();

        int minChunkX = (playerPos.getX() - range) >> 4;
        int maxChunkX = (playerPos.getX() + range) >> 4;
        int minChunkZ = (playerPos.getZ() - range) >> 4;
        int maxChunkZ = (playerPos.getZ() + range) >> 4;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (!mc.world.isChunkLoaded(cx, cz)) continue;
                scanQueue.add(new ChunkPos(cx, cz));
            }
        }
    }

    private void scanChunk(ChunkPos cp) {
        WorldChunk chunk = mc.world.getChunk(cp.x, cp.z);
        int startX = cp.getStartX();
        int startZ = cp.getStartZ();
        int playerY = mc.player.getBlockPos().getY();
        int range = scanRange.get().intValue();

        boolean hasDeepslate = false;
        ChunkSection[] sections = chunk.getSectionArray();
        for (ChunkSection section : sections) {
            if (section == null || section.isEmpty()) continue;
            if (section.getBlockStateContainer().hasAny(s -> isDeepslate(s.getBlock()))) {
                hasDeepslate = true;
                break;
            }
        }
        if (!hasDeepslate) return;

        for (int x = startX; x < startX + 16; x++) {
            int dx = Math.abs(x - mc.player.getBlockPos().getX());
            if (dx > range) continue;
            for (int z = startZ; z < startZ + 16; z++) {
                int dz = Math.abs(z - mc.player.getBlockPos().getZ());
                if (dz > range) continue;
                for (int y = playerY - range; y <= playerY + range; y++) {
                    if (y < mc.world.getBottomY()) continue;
                    BlockPos pos = new BlockPos(x, y, z);
                    Block block = mc.world.getBlockState(pos).getBlock();

                    if (isDeepslate(block)) {
                        BlockPos belowPos = pos.down();
                        Block belowBlock = mc.world.getBlockState(belowPos).getBlock();

                        if (belowBlock == Blocks.AIR || belowBlock == Blocks.CAVE_AIR || belowBlock == Blocks.WATER) {
                            int lightLevel = mc.world.getLightLevel(belowPos);
                            if (lightLevel >= 8) {
                                pendingPositions.add(belowPos);
                                pendingLightLevels.add(lightLevel);
                            }
                        }
                    }
                }
            }
        }
    }

    private boolean isDeepslate(Block block) {
        return block == Blocks.DEEPSLATE
            || block == Blocks.COBBLED_DEEPSLATE
            || block == Blocks.POLISHED_DEEPSLATE
            || block == Blocks.DEEPSLATE_BRICKS
            || block == Blocks.DEEPSLATE_TILES
            || block == Blocks.INFESTED_DEEPSLATE
            || block == Blocks.TUFF
            || block == Blocks.DEEPSLATE_COAL_ORE
            || block == Blocks.DEEPSLATE_IRON_ORE
            || block == Blocks.DEEPSLATE_COPPER_ORE
            || block == Blocks.DEEPSLATE_GOLD_ORE
            || block == Blocks.DEEPSLATE_EMERALD_ORE
            || block == Blocks.DEEPSLATE_REDSTONE_ORE
            || block == Blocks.DEEPSLATE_LAPIS_ORE
            || block == Blocks.DEEPSLATE_DIAMOND_ORE;
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.player == null || mc.world == null) return;

        ShapeMode mode = fill.get() ? ShapeMode.Both : ShapeMode.Lines;

        for (int i = 0; i < positions.size(); i++) {
            BlockPos pos = positions.get(i);
            int lightLevel = lightLevels.get(i);

            SettingColor color;
            if (lightLevel <= 7) {
                color = lowLightColor.get();
            } else if (lightLevel <= 11) {
                color = mediumLightColor.get();
            } else {
                color = highLightColor.get();
            }

            SettingColor fillColor = new SettingColor(color.r, color.g, color.b, 30);

            if (showBlock.get()) {
                event.renderer.box(
                    pos.getX(), pos.getY(), pos.getZ(),
                    pos.getX() + 1, pos.getY() + 1, pos.getZ() + 1,
                    fillColor, color, mode, 0
                );
            }
        }
    }
}
