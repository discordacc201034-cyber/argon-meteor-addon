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
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.Utils;
import meteordevelopment.meteorclient.utils.render.RenderUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

public class PlayerDetector extends Module {
    private static final int BOX_MARGIN = 6;

    public boolean sendToggleMsg() {
        return false;
    }
    private static final int BOX_PADDING = 5;
    private static final int BOX_HEIGHT = 16;
    private static final long NOTIFICATION_DURATION_MS = 5000L;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgRendering = settings.createGroup("Rendering");

    private final Setting<SettingColor> espColor = sgRendering.add(
        new ColorSetting.Builder()
            .name("esp-color")
            .description("Color of the player ESP overlay.")
            .defaultValue(new SettingColor(225, 25, 25, 255))
            .build()
    );

    private final Setting<Boolean> notificationSound = sgGeneral.add(new BoolSetting.Builder()
        .name("notification-sound")
        .description("Play a sound when a new player is found.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> enableDiscordWebhook = sgGeneral.add(
        new BoolSetting.Builder()
            .name("discord-webhook")
            .description("Send notification via Discord webhook when a player is detected.")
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

    private final Set<String> visiblePlayers = new HashSet<>();
    private final Set<String> seenPlayers = new HashSet<>();

    private double menuAnimation = 0.0;
    private double menuTarget = 0.0;
    private double animationAccumulator = 0.0;
    private long notificationUntil = 0L;

    public PlayerDetector() {
        super(AddonTemplate.CATEGORY_MAIN, "player-detector", "Detects players with tracers, boxes and an animated HUD box.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.world == null || mc.player == null) return;

        Set<String> currentPlayers = new HashSet<>();

        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player) continue;

            String name = player.getName().getString();
            currentPlayers.add(name);

            if (seenPlayers.add(name)) {
                notificationUntil = System.currentTimeMillis() + NOTIFICATION_DURATION_MS;

                if (notificationSound.get()) {
                    mc.player.playSound(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(), 1.0f, 1.15f);
                }

                sendDiscordWebhook(name);
            }
        }

        visiblePlayers.clear();
        visiblePlayers.addAll(currentPlayers);

        if (System.currentTimeMillis() < notificationUntil) {
            menuTarget = 1.0;
        } else {
            menuTarget = 0.0;
        }
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (mc.world == null || mc.player == null || RenderUtils.center == null) return;

        SettingColor line = espColor.get();
        Color emptySide = new Color(0, 0, 0, 0);
        double startX = RenderUtils.center.x;
        double startY = RenderUtils.center.y;
        double startZ = RenderUtils.center.z;

        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player) continue;

            double x = MathHelper.lerp(event.tickDelta, player.lastX, player.getX());
            double y = MathHelper.lerp(event.tickDelta, player.lastY, player.getY());
            double z = MathHelper.lerp(event.tickDelta, player.lastZ, player.getZ());

            double halfWidth = player.getWidth() / 2.0;
            double targetY = y + player.getHeight() * 0.5;

            event.renderer.line(startX, startY, startZ, x, targetY, z, line);
            event.depthRenderer.line(startX, startY, startZ, x, targetY, z, line);

            event.renderer.box(
                x - halfWidth,
                y,
                z - halfWidth,
                x + halfWidth,
                y + player.getHeight(),
                z + halfWidth,
                emptySide,
                line,
                ShapeMode.Lines,
                0
            );

            event.depthRenderer.box(
                x - halfWidth,
                y,
                z - halfWidth,
                x + halfWidth,
                y + player.getHeight(),
                z + halfWidth,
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

        String title = "Players Detected";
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

    private void sendDiscordWebhook(String playerName) {
        System.out.println("[PlayerDetector] sendDiscordWebhook called for: " + playerName);
        System.out.println("[PlayerDetector] enableDiscordWebhook: " + enableDiscordWebhook.get());
        System.out.println("[PlayerDetector] webhookUrl: " + discordWebhookUrl.get());
        
        if (!enableDiscordWebhook.get()) {
            System.out.println("[PlayerDetector] Discord webhook disabled, skipping");
            return;
        }
        String url = discordWebhookUrl.get();
        if (url == null || url.isEmpty()) {
            System.out.println("[PlayerDetector] Webhook URL is null or empty, skipping");
            return;
        }

        System.out.println("[PlayerDetector] Sending webhook to: " + url);
        new Thread(() -> {
            try {
                HttpURLConnection connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json");
                connection.setDoOutput(true);

                String jsonPayload = "{"
                    + "\"content\": \"@everyone\","
                    + "\"embeds\": [{"
                    + "\"title\": \"Player Detected\","
                    + "\"description\": \"A new player has been detected near your base.\","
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

                int responseCode = connection.getResponseCode();
                System.out.println("[PlayerDetector] Webhook response code: " + responseCode);
                connection.disconnect();
            } catch (Exception e) {
                System.out.println("[PlayerDetector] Webhook error: " + e.getMessage());
                e.printStackTrace();
            }
        }).start();
    }

    @Override
    public void onDeactivate() {
        visiblePlayers.clear();
        seenPlayers.clear();
        menuAnimation = 0.0;
        menuTarget = 0.0;
        animationAccumulator = 0.0;
        notificationUntil = 0L;
    }
}
