package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;

import java.util.Random;

public class Autototem extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgUndetect = settings.createGroup("Anti-Detect");

    public boolean sendToggleMsg() {
        return false;
    }

    private final Setting<Boolean> preferHotbar = sgGeneral.add(new BoolSetting.Builder()
        .name("prefer-hotbar")
        .description("Prioritize totems in hotbar.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> healthThreshold = sgGeneral.add(new IntSetting.Builder()
        .name("health-threshold")
        .description("Equip totem when health drops below this (0 = always).")
        .defaultValue(0)
        .min(0)
        .max(20)
        .sliderMax(10)
        .build()
    );

    private final Setting<Boolean> onlyInCombat = sgUndetect.add(new BoolSetting.Builder()
        .name("only-in-combat")
        .description("Only swap totem when taking damage recently.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Integer> combatTimeout = sgUndetect.add(new IntSetting.Builder()
        .name("combat-timeout")
        .description("Ticks after last damage to consider 'in combat'.")
        .defaultValue(60)
        .min(10)
        .max(200)
        .sliderMax(100)
        .visible(onlyInCombat::get)
        .build()
    );

    private final Setting<Boolean> blockWhileEating = sgUndetect.add(new BoolSetting.Builder()
        .name("block-while-eating")
        .description("Don't swap while eating/shooting bow/crossbow.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> blockWhileMining = sgUndetect.add(new BoolSetting.Builder()
        .name("block-while-mining")
        .description("Don't swap while actively mining a block.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> antiDetectDelay = sgUndetect.add(new BoolSetting.Builder()
        .name("anti-detect-delay")
        .description("Add small delay after swap so it doesn't look instant/bot-like.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> maxSwapDelay = sgUndetect.add(new IntSetting.Builder()
        .name("max-swap-delay")
        .description("Max delay in ticks after a successful swap.")
        .defaultValue(3)
        .min(0)
        .max(10)
        .sliderMax(6)
        .visible(antiDetectDelay::get)
        .build()
    );

    private final Random random = new Random();
    private int lastDamageTick = 0;
    private int tickCount = 0;
    private int swapCooldown = 0;
    private boolean wasOffhandTotem = true;

    public Autototem() {
        super(AddonTemplate.CATEGORY_PVP, "auto-totem", "Fast autototem with anti-detect features.");
    }

    @Override
    public void onActivate() {
        tickCount = 0;
        lastDamageTick = 0;
        swapCooldown = 0;
        wasOffhandTotem = false;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.interactionManager == null || mc.world == null) return;

        tickCount++;

        if (swapCooldown > 0) {
            swapCooldown--;
        }

        if (mc.player.hurtTime > 0) {
            lastDamageTick = tickCount;
        }

        boolean hasOffhandTotem = mc.player.getOffHandStack().getItem() == Items.TOTEM_OF_UNDYING;

        if (hasOffhandTotem) {
            swapCooldown = 0;
            wasOffhandTotem = true;
            return;
        }

        if (healthThreshold.get() > 0 && mc.player.getHealth() > healthThreshold.get()) {
            return;
        }

        if (mc.currentScreen != null) return;

        if (onlyInCombat.get() && (tickCount - lastDamageTick) > combatTimeout.get()) {
            return;
        }

        if (blockWhileEating.get() && isUsingItem()) {
            return;
        }

        if (blockWhileMining.get() && mc.player.isUsingItem()) {
            Item item = mc.player.getMainHandStack().getItem();
            if (item == Items.DIAMOND_PICKAXE || item == Items.NETHERITE_PICKAXE
                || item == Items.IRON_PICKAXE || item == Items.GOLDEN_PICKAXE
                || item == Items.STONE_PICKAXE || item == Items.WOODEN_PICKAXE) {
                return;
            }
        }

        if (!(mc.player.currentScreenHandler instanceof PlayerScreenHandler handler)) return;

        if (swapCooldown > 0) return;

        int totemSlot = findTotemSlot(handler);
        if (totemSlot == -1) return;

        mc.interactionManager.clickSlot(handler.syncId, totemSlot, 40, SlotActionType.SWAP, mc.player);

        if (antiDetectDelay.get() && wasOffhandTotem) {
            swapCooldown = 1 + random.nextInt(maxSwapDelay.get());
        }

        wasOffhandTotem = false;
    }

    private boolean isUsingItem() {
        if (mc.player.isUsingItem()) return true;

        Hand activeHand = mc.player.getActiveHand();
        if (activeHand == null) return false;

        Item item = mc.player.getStackInHand(activeHand).getItem();
        return item == Items.BOW || item == Items.CROSSBOW
            || item == Items.MILK_BUCKET
            || item == Items.POTION || item == Items.SPLASH_POTION
            || item == Items.LINGERING_POTION
            || item == Items.ENDER_PEARL
            || item == Items.EXPERIENCE_BOTTLE;
    }

    private int findTotemSlot(PlayerScreenHandler handler) {
        boolean searchHotbarFirst = preferHotbar.get();

        if (searchHotbarFirst) {
            for (int i = 36; i < 45; i++) {
                if (handler.getSlot(i).getStack().getItem() == Items.TOTEM_OF_UNDYING) {
                    return i;
                }
            }
            for (int i = 9; i < 36; i++) {
                if (handler.getSlot(i).getStack().getItem() == Items.TOTEM_OF_UNDYING) {
                    return i;
                }
            }
        } else {
            for (int i = 9; i < 36; i++) {
                if (handler.getSlot(i).getStack().getItem() == Items.TOTEM_OF_UNDYING) {
                    return i;
                }
            }
            for (int i = 36; i < 45; i++) {
                if (handler.getSlot(i).getStack().getItem() == Items.TOTEM_OF_UNDYING) {
                    return i;
                }
            }
        }

        return -1;
    }
}
