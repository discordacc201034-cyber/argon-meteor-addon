package com.example.addon.commands;

import com.example.addon.modules.FakeScoreboard;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import meteordevelopment.meteorclient.commands.Command;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.minecraft.command.CommandSource;

public class FakePayCommand extends Command {
    public FakePayCommand() {
        super("pay", "Sends a fake payment message.");
    }

    @Override
    public void build(LiteralArgumentBuilder<CommandSource> builder) {
        builder.then(argument("player", StringArgumentType.word())
            .then(argument("amount", StringArgumentType.word())
                .executes(context -> {
                    String player = StringArgumentType.getString(context, "player");
                    String amount = StringArgumentType.getString(context, "amount");

                    long parsedAmount = parseAmount(amount);

                    if (parsedAmount < 1000 || parsedAmount > 10000000000L) {
                        error("Amount must be between 1k and 10b");
                        return SINGLE_SUCCESS;
                    }

                    String formattedAmount = formatAmount(parsedAmount);
                    info("You paid " + player + " $" + formattedAmount);

                    FakeScoreboard scoreboard = FakeScoreboard.get();
                    if (scoreboard != null && scoreboard.isActive()) {
                        scoreboard.deductMoney(parsedAmount);
                    }

                    return SINGLE_SUCCESS;
                })
            )
        );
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
            } else {
                return Long.parseLong(amount);
            }
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private String formatAmount(long amount) {
        if (amount >= 1000000000) {
            return String.format("%.1fb", amount / 1000000000.0);
        } else if (amount >= 1000000) {
            return String.format("%.1fm", amount / 1000000.0);
        } else if (amount >= 1000) {
            return String.format("%.1fk", amount / 1000.0);
        } else {
            return String.valueOf(amount);
        }
    }
}
