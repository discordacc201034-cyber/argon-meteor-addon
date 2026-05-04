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

public class AmethystCluster extends Module {

    public boolean sendToggleMsg() {
        return false;
    }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgPerformance = settings.createGroup("Performance");

    private final Setting<SettingColor> chunkColor = sgGeneral.add(
        new ColorSetting.Builder()
            .name("chunk-color")
            .description("Color of the chunk overlay.")
            .defaultValue(new SettingColor(148, 0, 255, 255))
            .build()
    );

    private final Setting<Integer> range = sgGeneral.add(
        new IntSetting.Builder()
            .name("range")
            .description("Search radius in chunks.")
            .defaultValue(10)
            .min(1)
            .sliderMax(16)
            .build()
    );

    private final Setting<Integer> minAmethystCount = sgGeneral.add(
        new IntSetting.Builder()
            .name("min-amethyst")
            .description("Minimum amount of amethyst blocks for the chunk overlay to show (max 13).")
            .defaultValue(10)
            .min(1)
            .max(13)
            .sliderMax(13)
            .build()
    );

    private final Setting<Integer> chunksPerTick = sgPerformance.add(
        new IntSetting.Builder()
            .name("chunks-per-tick")
            .description("How many chunks to scan per render frame. Lower = less lag.")
            .defaultValue(5)
            .min(1)
            .max(20)
            .sliderMax(20)
            .build()
    );

    private static final Set<Block> AMETHYST_BLOCKS = Set.of(
        Blocks.SMALL_AMETHYST_BUD,
        Blocks.MEDIUM_AMETHYST_BUD,
        Blocks.LARGE_AMETHYST_BUD,
        Blocks.AMETHYST_CLUSTER
    );

    private static final int MIN_Y = -64;
    private static final int MAX_Y = 70;
    private static final int SURFACE_Y = 64;

    private final Map<Long, Integer> chunkAmethystCount = new HashMap<>();
    private final Queue<ChunkPos> scanQueue = new ArrayDeque<>();
    private boolean scanRunning = false;
    private long lastScanTime = 0;
    private static final long SCAN_INTERVAL_MS = 3000;

    public AmethystCluster() {
        super(AddonTemplate.CATEGORY_ESP, "amethyst-cluster", "Shows chunks with many amethyst blocks.");
    }

    @Override
    public void onActivate() {
        chunkAmethystCount.clear();
        scanQueue.clear();
        scanRunning = false;
        lastScanTime = 0;
    }

    @Override
    public void onDeactivate() {
        chunkAmethystCount.clear();
        scanQueue.clear();
        scanRunning = false;
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.player == null || mc.world == null) return;

        long now = System.currentTimeMillis();
        if (!scanRunning && now - lastScanTime > SCAN_INTERVAL_MS) {
            lastScanTime = now;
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
                scanRunning = false;
            }
        }

        int minCount = minAmethystCount.get();
        SettingColor line = chunkColor.get();
        SettingColor fill = new SettingColor(line.r, line.g, line.b, 30);

        for (Map.Entry<Long, Integer> entry : chunkAmethystCount.entrySet()) {
            if (entry.getValue() < minCount) continue;

            long key = entry.getKey();
            int cx = (int)(key >> 32);
            int cz = (int)(key & 0xFFFFFFFFL);

            int startX = cx * 16;
            int startZ = cz * 16;

            event.renderer.box(
                startX,      SURFACE_Y,     startZ,
                startX + 16, SURFACE_Y + 1, startZ + 16,
                fill, line, ShapeMode.Both, 0
            );
        }
    }

    private void startNewScan() {
        chunkAmethystCount.clear();
        scanQueue.clear();
        scanRunning = true;

        int chunkX = mc.player.getBlockPos().getX() >> 4;
        int chunkZ = mc.player.getBlockPos().getZ() >> 4;
        int r = range.get();

        for (int cx = chunkX - r; cx <= chunkX + r; cx++) {
            for (int cz = chunkZ - r; cz <= chunkZ + r; cz++) {
                if (!mc.world.isChunkLoaded(cx, cz)) continue;
                scanQueue.add(new ChunkPos(cx, cz));
            }
        }
    }

    private void scanChunk(ChunkPos cp) {
        WorldChunk chunk = mc.world.getChunk(cp.x, cp.z);

        boolean hasAmethyst = false;
        ChunkSection[] sections = chunk.getSectionArray();
        for (ChunkSection section : sections) {
            if (section == null || section.isEmpty()) continue;
            if (section.getBlockStateContainer().hasAny(s -> AMETHYST_BLOCKS.contains(s.getBlock()))) {
                hasAmethyst = true;
                break;
            }
        }
        if (!hasAmethyst) return;

        int startX = cp.getStartX();
        int startZ = cp.getStartZ();
        int count = 0;

        for (int x = startX; x < startX + 16; x++) {
            for (int z = startZ; z < startZ + 16; z++) {
                for (int y = MIN_Y; y < MAX_Y; y++) {
                    if (AMETHYST_BLOCKS.contains(chunk.getBlockState(new BlockPos(x, y, z)).getBlock())) {
                        count++;
                    }
                }
            }
        }

        if (count > 0) {
            long key = ((long) cp.x << 32) | (cp.z & 0xFFFFFFFFL);
            chunkAmethystCount.put(key, count);
        }
    }
}
