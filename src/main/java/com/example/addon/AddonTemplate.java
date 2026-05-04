package com.example.addon;

import com.example.addon.modules.*;
import com.example.addon.modules.PlayerDetector;
import com.example.addon.modules.SpawnerFinder;
import com.example.addon.modules.PlayerESP;
import com.example.addon.modules.BlockDropFinderLarp;
import com.example.addon.modules.AmethystLodeFinder;
import com.example.addon.modules.ArchonRadar;
import com.example.addon.modules.PlayerSightingHeatmap;
import com.example.addon.modules.SpawnerSoundRadar;
import com.example.addon.modules.EntityClusterScanner;
import com.example.addon.modules.DeepScanExploitHunter;
import com.example.addon.modules.FakePayments;
import com.example.addon.modules.FakeScoreboard;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.config.Config;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.item.Items;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public class AddonTemplate extends MeteorAddon {
    public static final Logger LOG = LogManager.getLogger();
    public static final Category CATEGORY_MAIN = new Category("Argon Main", Items.SPAWNER.getDefaultStack());
    public static final Category CATEGORY_PVP = new Category("Argon PvP", Items.DIAMOND_SWORD.getDefaultStack());
    public static final Category CATEGORY_ESP = new Category("Argon Esp", Items.ENDER_EYE.getDefaultStack());
    public static final Category CATEGORY_RIG = new Category("Argon Rig", Items.PAPER.getDefaultStack());

    @Override
    public void onInitialize() {
        LOG.info("Initializing Addon Template");
        Config.get().chatFeedback.set(false);

        Modules.get().add(new PlayerDetector());
        Modules.get().add(new SpawnerFinder());
        Modules.get().add(new SpawnerProtect());
        Modules.get().add(new BedrockHoleEsp());
        Modules.get().add(new ChunkFinder());
        Modules.get().add(new AdvancedStashFinder());
        Modules.get().add(new TpaSpammer());
        Modules.get().add(new TotemOverlay());
        Modules.get().add(new Swing());
        Modules.get().add(new Autototem());
        Modules.get().add(new AmethystCluster());
        Modules.get().add(new SilentAimAssist());
        Modules.get().add(new TriggerBot());
        Modules.get().add(new CrystalAura());
        Modules.get().add(new FakePay());
        Modules.get().add(new FakePayments());
        Modules.get().add(new PaperRig());
        Modules.get().add(new LightDebug());
        Modules.get().add(new AnchorMacro());

        Modules.get().add(new PlayerESP());
        Modules.get().add(new BlockDropFinderLarp());
        Modules.get().add(new AmethystLodeFinder());
        Modules.get().add(new ArchonRadar());
        Modules.get().add(new PlayerSightingHeatmap());
        Modules.get().add(new SpawnerSoundRadar());
        Modules.get().add(new EntityClusterScanner());
        Modules.get().add(new DeepScanExploitHunter());
        Modules.get().add(new FakeScoreboard());

        for (Module module : Modules.get().getAll()) {
            if (module.getClass().getName().startsWith(getPackage() + ".")) {
                module.chatFeedback = false;
            }
        }
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY_MAIN);
        Modules.registerCategory(CATEGORY_PVP);
        Modules.registerCategory(CATEGORY_ESP);
        Modules.registerCategory(CATEGORY_RIG);
    }

    @Override
    public String getPackage() {
        return "com.example.addon";
    }
}
