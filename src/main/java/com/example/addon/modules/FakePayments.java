package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;

import java.util.Random;

public class FakePayments extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> delay = sgGeneral.add(
        new IntSetting.Builder()
            .name("delay")
            .description("Fixed delay between fake payment messages in seconds.")
            .defaultValue(5)
            .min(1)
            .sliderMax(30)
            .build()
    );

    private final Setting<Boolean> randomDelay = sgGeneral.add(
        new BoolSetting.Builder()
            .name("random-delay")
            .description("Use random delay between min and max instead of fixed delay.")
            .defaultValue(false)
            .build()
    );

    private final Setting<Integer> minDelay = sgGeneral.add(
        new IntSetting.Builder()
            .name("min-delay")
            .description("Minimum delay between fake payment messages in seconds.")
            .defaultValue(3)
            .min(1)
            .sliderMax(30)
            .build()
    );

    private final Setting<Integer> maxDelay = sgGeneral.add(
        new IntSetting.Builder()
            .name("max-delay")
            .description("Maximum delay between fake payment messages in seconds.")
            .defaultValue(7)
            .min(1)
            .sliderMax(60)
            .build()
    );

    private final Setting<String> minAmount = sgGeneral.add(
        new StringSetting.Builder()
            .name("min-amount")
            .description("Minimum amount (e.g., 1k, 100k, 1m).")
            .defaultValue("1m")
            .build()
    );

    private final Setting<String> maxAmount = sgGeneral.add(
        new StringSetting.Builder()
            .name("max-amount")
            .description("Maximum amount (e.g., 1m, 100m, 5b).")
            .defaultValue("25m")
            .build()
    );

    private final Random random = new Random();
    private int timer = 0;
    private int currentDelayTicks = 0;

    private static final String[] RANDOM_NAMES = {
        "SchneeSchuhHase", "g0Onboy312", "ArgonEnjoyer", "DrDiddy934", "esternomastoicle",
        "HERHAKE", "DIAboy", "YoxyC", "freaddyFAS", "itzmedr",
        "laps_", "Salem6542", "ZEN_2213", "Hulpic54", "kostbar_troll",
        "YukonCharlie", "GSMusie", "ImdarealFox", "ItzTerax", "MadGhast2",
        "Kloputzer337", "lejonrasmus", "Munkerlich", "LazerminerCivan", "GioRobit",
        "dih23", "mrpatao", "Nottis1", "ItsZanthrax", "TheRealOnixy",
        "isqpzzz", "itzdursum", "SKskellyfarm01", "Ethereums656", "loosal",
        "yourmom_6", "l6jq_", "LrexTTV", "VeriKuula", "Justsyncc",
        "cpvpGard", "ArchivePebroo", "Im_joe1", "1oan", "Test_Of_Fate",
        "PhoenixX626", "Crimsonfarmmaker", "soonmedia", "nolimitd0sh", "Steelghg",
        "BearHug", "neeisnee", "HawkVision", "itziran", "walksyv1",
        "CatGirllover2", "Xinox_", "NateHigger8888", "Popelesser34", "GoldfinchGlow", "HummingbirdHover", "WoodpeckerPeck", "KingfisherDive",
        "IshowPatar", "RyxoHD", "Stor08Glide", "Itzme_CraneDance", "IbisProbe",
        "Googoga41", "Frforealylias43", "GamingbeastYT", "BedrockB0t", "Ididdyty",
        "Puffifuffy", "baltopsoon3", "drccke", "0huzzaii", "simpasimpa"
    };

    public FakePayments() {
        super(AddonTemplate.CATEGORY_RIG, "fake-payments", "Displays fake payment messages from random players.");
        chatFeedback = false;
    }

    public boolean sendToggleMsg() {
        return false;
    }

    @Override
    public void sendToggledMsg() {
    }

    @Override
    public void onActivate() {
        timer = 0;
        currentDelayTicks = generateRandomDelay();
    }

    @Override
    public void onDeactivate() {
        timer = 0;
        currentDelayTicks = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.world == null) return;

        timer++;

        if (timer >= currentDelayTicks) {
            timer = 0;
            currentDelayTicks = generateRandomDelay();
            sendFakePayment();
        }
    }

    private int generateRandomDelay() {
        if (randomDelay.get()) {
            int min = minDelay.get();
            int max = maxDelay.get();

            if (min > max) {
                min = max;
            }

            int randomDelaySeconds = min + random.nextInt(max - min + 1);
            return randomDelaySeconds * 20;
        } else {
            return delay.get() * 20;
        }
    }

    private void sendFakePayment() {
        String randomName = RANDOM_NAMES[random.nextInt(RANDOM_NAMES.length)];

        if (random.nextInt(100) < 15) {
            randomName = "." + randomName;
        }

        long randomAmount = generateRandomAmount();
        String formattedAmount = formatAmount(randomAmount);
        String suffix = getSuffix(randomAmount);

        MinecraftClient client = MinecraftClient.getInstance();
        MutableText messageText = Text.literal(randomName).setStyle(Style.EMPTY.withColor(0x0FA3E7));
        messageText.append(Text.literal(" paid you ").setStyle(Style.EMPTY.withColor(0xAAAAAA)));
        messageText.append(Text.literal("$" + formattedAmount + suffix).setStyle(Style.EMPTY.withColor(0x55FF55)));
        messageText.append(Text.literal(".").setStyle(Style.EMPTY.withColor(0xAAAAAA)));

        if (client.inGameHud != null) {
            client.inGameHud.getChatHud().addMessage(messageText);
        }

        if (client.player != null) {
            client.player.playSound(net.minecraft.sound.SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
        }

        FakeScoreboard scoreboard = FakeScoreboard.get();
        if (scoreboard == null) scoreboard = Modules.get().get(FakeScoreboard.class);
        if (scoreboard != null) scoreboard.addMoney(randomAmount);
    }

    private long generateRandomAmount() {
        long min = parseAmount(minAmount.get());
        long max = parseAmount(maxAmount.get());

        if (min > max) {
            min = max;
        }

        long rawAmount = min + (long)(random.nextDouble() * (max - min));

        if (rawAmount >= 10000000) {
            return (rawAmount / 5000000) * 5000000;
        } else if (rawAmount >= 1000000) {
            return (rawAmount / 1000000) * 1000000;
        } else if (rawAmount >= 100000) {
            return (rawAmount / 100000) * 100000;
        } else if (rawAmount >= 10000) {
            return (rawAmount / 10000) * 10000;
        } else {
            return (rawAmount / 1000) * 1000;
        }
    }

    private long parseAmount(String amount) {
        amount = amount.toLowerCase().trim();

        try {
            if (amount.endsWith("k")) {
                return (long) (Double.parseDouble(amount.substring(0, amount.length() - 1)) * 1000);
            } else if (amount.endsWith("m")) {
                return (long) (Double.parseDouble(amount.substring(0, amount.length() - 1)) * 1000000);
            } else if (amount.endsWith("b")) {
                return (long) (Double.parseDouble(amount.substring(0, amount.length() - 1)) * 1000000000);
            } else if (amount.endsWith("t")) {
                return (long) (Double.parseDouble(amount.substring(0, amount.length() - 1)) * 1000000000000L);
            } else {
                return Long.parseLong(amount);
            }
        } catch (NumberFormatException e) {
            return 1000; // Default to 1k on error
        }
    }

    private String formatAmount(long amount) {
        if (amount >= 1000000000000L) {
            return String.format("%.0f", amount / 1000000000000.0);
        } else if (amount >= 1000000000) {
            return String.format("%.0f", amount / 1000000000.0);
        } else if (amount >= 1000000) {
            return String.format("%.0f", amount / 1000000.0);
        } else if (amount >= 1000) {
            return String.format("%.0f", amount / 1000.0);
        } else {
            return String.valueOf(amount);
        }
    }

    private String getSuffix(long amount) {
        if (amount >= 1000000000000L) {
            return "T";
        } else if (amount >= 1000000000) {
            return "B";
        } else if (amount >= 1000000) {
            return "M";
        } else if (amount >= 1000) {
            return "K";
        } else {
            return "";
        }
    }
}
