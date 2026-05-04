package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.PillarBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.ZombieVillagerEntity;
import net.minecraft.entity.passive.*;
import net.minecraft.fluid.Fluids;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.util.*;

public class ChunkFinder extends Module {

    public boolean sendToggleMsg() {
        return false;
    }

    private final SettingGroup sgToggles   = settings.createGroup("Checks");
    private final SettingGroup sgRendering = settings.createGroup("Rendering");
    private final SettingGroup sgPerformance = settings.createGroup("Performance");

    private final Setting<Boolean> checkRotatedDeepslate = sgToggles.add(
        new BoolSetting.Builder()
            .name("rotated-deepslate")
            .description("Detects deepslate placed sideways (non-natural axis).")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> checkEntities = sgToggles.add(
        new BoolSetting.Builder()
            .name("sus-entities")
            .description("Llama, Villager, Zombie Villager, Wandering Trader, Bee, Pillager.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> checkKelp = sgToggles.add(
        new BoolSetting.Builder()
            .name("full-kelp")
            .description("Detects 5+ kelp columns grown completely to the water surface.")
            .defaultValue(true)
            .build()
    );

    private final Setting<Boolean> checkBeeNest = sgToggles.add(
        new BoolSetting.Builder()
            .name("bee-nest")
            .description("Detects bee nests.")
            .defaultValue(true)
            .build()
    );

    private final Setting<SettingColor> chunkColor = sgRendering.add(
        new ColorSetting.Builder()
            .name("chunk-color")
            .description("Color of the suspicious chunk overlay.")
            .defaultValue(new SettingColor(225, 25, 25, 255))
            .build()
    );

    private final Setting<Integer> chunksPerTick = sgPerformance.add(
        new IntSetting.Builder()
            .name("chunks-per-tick")
            .description("How many chunks to scan per render frame. Lower = less lag.")
            .defaultValue(2)
            .min(1)
            .max(10)
            .sliderMax(10)
            .build()
    );

    private final Map<ChunkPos, Integer> suspiciousChunks = new LinkedHashMap<>();
    private final Map<ChunkPos, String>  chunkReasons     = new LinkedHashMap<>();
    private final Map<ChunkPos, Integer> pendingChunks    = new LinkedHashMap<>();
    private final Map<ChunkPos, String>  pendingReasons   = new LinkedHashMap<>();

    private long lastScanTime = 0;
    private static final long SCAN_INTERVAL_MS = 5000;

    private final Queue<ChunkPos> scanQueue = new ArrayDeque<>();
    private boolean scanRunning = false;

    private static final int WORLD_BOTTOM = -64;
    private static final int WORLD_TOP    = 320;
    private static final int SURFACE_Y    = 44;

    public ChunkFinder() {
        super(AddonTemplate.CATEGORY_ESP, "chunk-finder", "Detects suspicious chunks that may hide a player base.");
    }

    @Override
    public void onActivate() {
        suspiciousChunks.clear();
        chunkReasons.clear();
        pendingChunks.clear();
        pendingReasons.clear();
        scanQueue.clear();
        scanRunning = false;
        lastScanTime = 0;
    }

    @Override
    public void onDeactivate() {
        suspiciousChunks.clear();
        chunkReasons.clear();
        pendingChunks.clear();
        pendingReasons.clear();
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
                suspiciousChunks.clear();
                chunkReasons.clear();
                suspiciousChunks.putAll(pendingChunks);
                chunkReasons.putAll(pendingReasons);
                pendingChunks.clear();
                pendingReasons.clear();
                scanRunning = false;
            }
        }

        SettingColor line = chunkColor.get();
        SettingColor fill = new SettingColor(line.r, line.g, line.b, 30);

        for (ChunkPos cp : suspiciousChunks.keySet()) {
            int startX = cp.getStartX();
            int startZ = cp.getStartZ();

            event.renderer.box(
                startX,      SURFACE_Y,     startZ,
                startX + 16, SURFACE_Y + 1, startZ + 16,
                fill,
                line,
                ShapeMode.Both, 0
            );
        }
    }

    private void startNewScan() {
        scanQueue.clear();
        pendingChunks.clear();
        pendingReasons.clear();
        scanRunning = true;

        int playerCX = mc.player.getBlockPos().getX() >> 4;
        int playerCZ = mc.player.getBlockPos().getZ() >> 4;
        int viewDist = mc.options.getViewDistance().getValue();

        for (int cx = playerCX - viewDist; cx <= playerCX + viewDist; cx++) {
            for (int cz = playerCZ - viewDist; cz <= playerCZ + viewDist; cz++) {
                if (!mc.world.isChunkLoaded(cx, cz)) continue;
                scanQueue.add(new ChunkPos(cx, cz));
            }
        }
    }

    private void scanChunk(ChunkPos cp) {
        WorldChunk chunk = mc.world.getChunk(cp.x, cp.z);
        int startX = cp.getStartX();
        int startZ = cp.getStartZ();
        int score = 0;
        List<String> reasons = new ArrayList<>();

        int rotatedDeepslateCount = 0;
        int fullKelpCount = 0;
        int beeNestCount = 0;

        Set<BlockPos> countedKelp = new HashSet<>();

        for (int x = startX; x < startX + 16; x++) {
            for (int z = startZ; z < startZ + 16; z++) {
                ChunkSection[] sections = chunk.getSectionArray();
                for (int si = 0; si < sections.length; si++) {
                    ChunkSection section = sections[si];
                    if (section == null || section.isEmpty()) continue;

                    int secBottomY = WORLD_BOTTOM + si * 16;

                    if (checkKelp.get()) {
                        boolean hasKelp = section.getBlockStateContainer().hasAny(s -> s.getBlock() == Blocks.KELP);
                        if (!hasKelp && checkRotatedDeepslate.get() && checkBeeNest.get()) {
                            boolean hasDeepslate = section.getBlockStateContainer().hasAny(s -> s.getBlock() == Blocks.DEEPSLATE);
                            boolean hasBeeNest = section.getBlockStateContainer().hasAny(s -> s.getBlock() == Blocks.BEE_NEST);
                            if (!hasDeepslate && !hasBeeNest) continue;
                        }
                    }

                    for (int y = secBottomY; y < secBottomY + 16 && y < WORLD_TOP; y++) {
                        BlockPos pos = new BlockPos(x, y, z);
                        BlockState state = chunk.getBlockState(pos);
                        Block block = state.getBlock();

                        if (checkRotatedDeepslate.get() && block == Blocks.DEEPSLATE) {
                            try {
                                Direction.Axis axis = state.get(PillarBlock.AXIS);
                                if (axis == Direction.Axis.X || axis == Direction.Axis.Z) {
                                    rotatedDeepslateCount++;
                                }
                            } catch (Exception ignored) {}
                        }

                        if (checkBeeNest.get() && block == Blocks.BEE_NEST) {
                            beeNestCount++;
                        }

                        if (checkKelp.get() && block == Blocks.KELP && !countedKelp.contains(pos)) {
                            BlockState above = chunk.getBlockState(pos.up());

                            boolean isTop = above.getBlock() != Blocks.KELP
                                && above.getBlock() != Blocks.KELP_PLANT;

                            boolean reachedSurface = isTop
                                && above.getFluidState().getFluid() != Fluids.WATER
                                && above.getFluidState().getFluid() != Fluids.FLOWING_WATER;

                            if (reachedSurface) {
                                int kelpLength = 1;
                                BlockPos check = pos.down();
                                while ((chunk.getBlockState(check).getBlock() == Blocks.KELP_PLANT
                                    || chunk.getBlockState(check).getBlock() == Blocks.KELP)
                                    && kelpLength < 30) {
                                    kelpLength++;
                                    check = check.down();
                                }

                                if (kelpLength >= 2) {
                                    countedKelp.add(pos.toImmutable());
                                    fullKelpCount++;
                                }
                            }
                        }
                    }
                }
            }
        }

        if (rotatedDeepslateCount >= 1) {
            score += 5;
            reasons.add("Rotated Deepslate (" + rotatedDeepslateCount + ")");
        }

        if (beeNestCount >= 1) {
            score += 5;
            reasons.add("Bee Nest (" + beeNestCount + ")");
        }

        if (fullKelpCount >= 5) {
            score += 5;
            reasons.add("Full Kelp Farm (" + fullKelpCount + ")");
        }

        if (checkEntities.get()) {
            Box searchBox = new Box(
                startX, WORLD_BOTTOM, startZ,
                startX + 16, WORLD_TOP, startZ + 16
            );

            for (Entity e : mc.world.getEntitiesByClass(
                Entity.class, searchBox, entity -> true)) {

                if (e instanceof LlamaEntity && !reasons.contains("Llama")) {
                    score += 2; reasons.add("Llama");
                } else if (e instanceof VillagerEntity && !reasons.contains("Villager")) {
                    score += 5; reasons.add("Villager");
                } else if (e instanceof ZombieVillagerEntity && !reasons.contains("Zombie Villager")) {
                    score += 2; reasons.add("Zombie Villager");
                } else if (e instanceof WanderingTraderEntity && !reasons.contains("Wandering Trader")) {
                    score += 2; reasons.add("Wandering Trader");
                } else if (e instanceof BeeEntity && !reasons.contains("Bee")) {
                    score += 2; reasons.add("Bee");
                } else if (e instanceof PillagerEntity && !reasons.contains("Pillager")) {
                    score += 2; reasons.add("Pillager");
                }
            }
        }

        if (score >= 5) {
            pendingChunks.put(cp, score);
            pendingReasons.put(cp, String.join(", ", reasons));
        }
    }
}
