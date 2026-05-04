package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.SendMessageEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;

public class FakePay extends Module {
    public FakePay() {
        super(AddonTemplate.CATEGORY_RIG, "fake-pay", "Send fake payment messages. Type '/pay player amount' in chat. Does NOT send to server.");
        chatFeedback = false;
    }

    public boolean sendToggleMsg() {
        return false;
    }

    @Override
    public void onActivate() {
    }

    @EventHandler
    private void onSendMessage(SendMessageEvent event) {
        String message = event.message.trim();

        if (!message.startsWith("/pay ")) return;

        String[] parts = message.substring(5).split(" ");
        if (parts.length < 2) return;

        String player = parts[0];
        String amount = parts[1];

        long parsedAmount = parseAmount(amount);

        if (parsedAmount < 1000 || parsedAmount > 1000000000000000L) {
            info("Amount must be between 1k and 1t");
            event.cancel();
            return;
        }

        String formattedAmount = formatAmount(parsedAmount);
        String suffix = getSuffix(parsedAmount);
        event.cancel();

        MinecraftClient client = MinecraftClient.getInstance();
        MutableText messageText = Text.literal("You paid ").setStyle(Style.EMPTY.withColor(0xAAAAAA));
        messageText.append(Text.literal(player).setStyle(Style.EMPTY.withColor(0x0FA3E7)));
        messageText.append(Text.literal(" ").setStyle(Style.EMPTY.withColor(0xFFFFFF)));
        messageText.append(Text.literal("$" + formattedAmount + suffix).setStyle(Style.EMPTY.withColor(0x55FF55)));
        messageText.append(Text.literal(".").setStyle(Style.EMPTY.withColor(0xAAAAAA)));

        if (client.inGameHud != null) {
            client.inGameHud.getChatHud().addMessage(messageText);
        }

        if (client.player != null) {
            client.player.playSound(net.minecraft.sound.SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
        }

        FakeScoreboard scoreboard = Modules.get().get(FakeScoreboard.class);
        if (scoreboard != null && scoreboard.isActive()) {
            scoreboard.deductMoney(parsedAmount);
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
            return -1;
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
