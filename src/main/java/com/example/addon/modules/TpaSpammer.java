package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;

public class TpaSpammer extends Module {

    public boolean sendToggleMsg() {
        return false;
    }

    private final SettingGroup sgGeneral = settings.createGroup("General");

    private final Setting<String> targetPlayer = sgGeneral.add(
        new StringSetting.Builder()
            .name("target-player")
            .description("Name of the player to send TPA requests to.")
            .defaultValue("")
            .build()
    );

    private final Setting<TpaType> tpaType = sgGeneral.add(
        new EnumSetting.Builder<TpaType>()
            .name("tpa-type")
            .description("Type of TPA command to send.")
            .defaultValue(TpaType.Tpa)
            .build()
    );

    private final Setting<Integer> delay = sgGeneral.add(
        new IntSetting.Builder()
            .name("delay")
            .description("Delay between TPA requests in ticks.")
            .defaultValue(20)
            .min(1)
            .max(200)
            .sliderMax(100)
            .build()
    );


    private int tickCounter = 0;
    private int nextDelay = 0;

    public TpaSpammer() {
        super(AddonTemplate.CATEGORY_MAIN, "tpa-spammer", "Spams TPA requests to a specified player.");
    }

    @Override
    public void onActivate() {
        tickCounter = 0;
        nextDelay = calculateDelay();

        if (targetPlayer.get().trim().isEmpty()) {
            ChatUtils.error("Please set a target player name in the settings.");
            toggle();
            return;
        }

        ChatUtils.info("Started spamming TPA requests to: " + targetPlayer.get());
    }

    @Override
    public void onDeactivate() {
        ChatUtils.info("Stopped TPA spamming.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.getNetworkHandler() == null) return;

        tickCounter++;

        if (tickCounter >= nextDelay) {
            sendTpaRequest();
            tickCounter = 0;
            nextDelay = calculateDelay();
        }
    }

    private void sendTpaRequest() {
        String playerName = targetPlayer.get().trim();

        if (playerName.isEmpty()) {
            ChatUtils.error("Target player name is empty.");
            toggle();
            return;
        }

        String command = "/" + tpaType.get().getCommand() + " " + playerName;
        if (mc.player != null && mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendChatCommand(tpaType.get().getCommand() + " " + playerName);
            ChatUtils.info("Sent " + tpaType.get().getCommand().toUpperCase() + " request to: " + playerName);
        }
    }

    private int calculateDelay() {
        return delay.get();
    }

    public enum TpaType {
        Tpa("tpa"),
        TpaHere("tpahere");

        private final String command;

        TpaType(String command) {
            this.command = command;
        }

        public String getCommand() {
            return command;
        }
    }
}
