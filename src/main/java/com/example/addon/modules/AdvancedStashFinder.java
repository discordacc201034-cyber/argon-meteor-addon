package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.chunk.WorldChunk;

import java.util.*;

public class AdvancedStashFinder extends Module {

    public boolean sendToggleMsg() {
        return false;
    }

    private final SettingGroup sgDetection = settings.createGroup("Detection");
    private final SettingGroup sgPerformance = settings.createGroup("Performance");

    private final Setting<Integer> chestThreshold = sgDetection.add(
        new IntSetting.Builder()
            .name("chest-threshold")
            .description("Minimum number of chests to consider a stash.")
            .defaultValue(10)
            .min(1)
            .max(100)
            .sliderMax(50)
            .build()
    );

    private final Setting<Integer> renderDistance = sgDetection.add(
        new IntSetting.Builder()
            .name("render-distance")
            .description("Gives a notification if it finds a certain amount of chests.")
            .defaultValue(64)
            .min(16)
            .max(128)
            .sliderMax(128)
            .build()
    );

    private final Setting<Boolean> playSound = sgDetection.add(
        new BoolSetting.Builder()
            .name("play-sound")
            .description("Play sound when stash is found.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> chatNotification = sgDetection.add(
        new BoolSetting.Builder()
            .name("chat-notification")
            .description("Send chat message when stash is found.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Integer> chunksPerTick = sgPerformance.add(
        new IntSetting.Builder()
            .name("chunks-per-tick")
            .description("How many chunks to scan per render frame. Lower = less lag.")
            .defaultValue(4)
            .min(1)
            .max(20)
            .sliderMax(20)
            .build()
    );

    private final Map<ChunkPos, Integer> suspiciousChunks = new LinkedHashMap<>();
    private final Set<ChunkPos> notifiedChunks = new HashSet<>();

    private final Queue<ChunkPos> scanQueue = new ArrayDeque<>();
    private boolean scanRunning = false;
    private long lastScanTime = 0;
    private static final long SCAN_INTERVAL_MS = 3000;

    public AdvancedStashFinder() {
        super(AddonTemplate.CATEGORY_MAIN, "advanced-stash-finder", "Finds large stashes of chests with sound notifications.");
    }

    @Override
    public void onActivate() {
        suspiciousChunks.clear();
        notifiedChunks.clear();
        scanQueue.clear();
        scanRunning = false;
        lastScanTime = 0;
    }

    @Override
    public void onDeactivate() {
        suspiciousChunks.clear();
        notifiedChunks.clear();
        scanQueue.clear();
        scanRunning = false;
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.world == null || mc.player == null) return;

        long now = System.currentTimeMillis();

        if (!scanRunning && now - lastScanTime >= SCAN_INTERVAL_MS) {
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
    }

    private void startNewScan() {
        scanQueue.clear();
        suspiciousChunks.clear();
        scanRunning = true;

        BlockPos playerPos = mc.player.getBlockPos();
        int range = renderDistance.get();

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

    private void scanChunk(ChunkPos chunkPos) {
        WorldChunk chunk = mc.world.getChunk(chunkPos.x, chunkPos.z);
        int chestCount = 0;

        for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
            if (blockEntity.getType() == BlockEntityType.CHEST ||
                blockEntity.getType() == BlockEntityType.TRAPPED_CHEST ||
                blockEntity.getType() == BlockEntityType.ENDER_CHEST) {
                chestCount++;
            }
        }

        if (chestCount >= chestThreshold.get()) {
            suspiciousChunks.put(chunkPos, chestCount);

            if (!notifiedChunks.contains(chunkPos)) {
                if (playSound.get()) {
                    mc.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), 1.0f, 1.5f);
                }

                if (chatNotification.get()) {
                    String message = String.format("§d[StashFinder] §fFound stash with §e%d §fchests at chunk [%d, %d]",
                        chestCount, chunkPos.x, chunkPos.z);
                    ChatUtils.info(message);
                }

                notifiedChunks.add(chunkPos);
            }
        }
    }
}
