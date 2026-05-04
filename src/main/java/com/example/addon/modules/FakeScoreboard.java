package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.scoreboard.*;
import net.minecraft.scoreboard.number.BlankNumberFormat;
import net.minecraft.scoreboard.number.NumberFormat;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class FakeScoreboard extends Module {
    private static final String SCOREBOARD_NAME = "argon_custom";
    private ScoreboardObjective customObjective;
    private ScoreboardObjective originalObjective;
    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final List<String> teamNames = new ArrayList<>();
    private static FakeScoreboard instance;

    private long keyallStartTime = 0;
    private long keyallInitialTime = 0;
    private long lastMsUpdate = 0;
    private int displayMs = 0;
    private int msChangeDirection = 1;
    private long lastScoreboardUpdate = 0;

    private final SettingGroup sgStats = settings.getDefaultGroup();

    private final Setting<String> title = sgStats.add(new StringSetting.Builder()
            .name("title")
            .defaultValue("Argon on top")
            .onChanged(s -> safeUpdate())
            .build());

    private final Setting<String> money = sgStats.add(new StringSetting.Builder()
            .name("money")
            .defaultValue("2B")
            .onChanged(s -> safeUpdate())
            .build());

    private final Setting<String> shards = sgStats.add(new StringSetting.Builder()
            .name("shards")
            .defaultValue("780")
            .onChanged(s -> safeUpdate())
            .build());

    private final Setting<String> kills = sgStats.add(new StringSetting.Builder()
            .name("kills")
            .defaultValue("230")
            .onChanged(s -> safeUpdate())
            .build());

    private final Setting<String> deaths = sgStats.add(new StringSetting.Builder()
            .name("deaths")
            .defaultValue("160")
            .onChanged(s -> safeUpdate())
            .build());

    private final Setting<String> keyall = sgStats.add(new StringSetting.Builder()
            .name("keyall")
            .defaultValue("0")
            .onChanged(s -> safeUpdate())
            .build());

    private final Setting<String> playtime = sgStats.add(new StringSetting.Builder()
            .name("playtime")
            .defaultValue("21d 5h")
            .onChanged(s -> safeUpdate())
            .build());

    private final Setting<String> team = sgStats.add(new StringSetting.Builder()
            .name("team")
            .defaultValue("Argon on top")
            .onChanged(s -> safeUpdate())
            .build());

    private final Setting<String> footer = sgStats.add(new StringSetting.Builder()
            .name("footer")
            .defaultValue("EU Central (25ms)")
            .onChanged(s -> safeUpdate())
            .build());

    public FakeScoreboard() {
        super(AddonTemplate.CATEGORY_RIG, "fake-scoreboard", "Custom scoreboard overlay.");
        instance = this;
    }

    public static FakeScoreboard get() {
        return instance;
    }

    public boolean sendToggleMsg() {
        return false;
    }

    public ScoreboardObjective getCustomObjective() {
        return customObjective;
    }

    public void deductMoney(long amount) {
        try {
            String currentMoney = money.get();
            long currentAmount = parseMoney(currentMoney);
            long newAmount = currentAmount - amount;
            if (newAmount < 0) newAmount = 0;
            String formatted = formatMoney(newAmount);
            money.set(formatted);
            safeUpdate();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void addMoney(long amount) {
        try {
            String currentMoney = money.get();
            long currentAmount = parseMoney(currentMoney);
            long newAmount = currentAmount + amount;
            String formatted = formatMoney(newAmount);
            money.set(formatted);
            safeUpdate();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private long parseMoney(String moneyStr) {
        moneyStr = moneyStr.toLowerCase().trim();
        try {
            if (moneyStr.endsWith("k")) {
                return (long) (Double.parseDouble(moneyStr.substring(0, moneyStr.length() - 1)) * 1000);
            } else if (moneyStr.endsWith("m")) {
                return (long) (Double.parseDouble(moneyStr.substring(0, moneyStr.length() - 1)) * 1000000);
            } else if (moneyStr.endsWith("b")) {
                return (long) (Double.parseDouble(moneyStr.substring(0, moneyStr.length() - 1)) * 1000000000);
            } else if (moneyStr.endsWith("t")) {
                return (long) (Double.parseDouble(moneyStr.substring(0, moneyStr.length() - 1)) * 1000000000000L);
            } else {
                return Long.parseLong(moneyStr);
            }
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String formatMoney(long amount) {
        if (amount >= 1000000000000L) {
            double value = amount / 1000000000000.0;
            return formatCompact(value, "T");
        } else if (amount >= 1000000000) {
            double value = amount / 1000000000.0;
            return formatCompact(value, "B");
        } else if (amount >= 1000000) {
            double value = amount / 1000000.0;
            return formatCompact(value, "M");
        } else if (amount >= 1000) {
            double value = amount / 1000.0;
            return formatCompact(value, "K");
        } else {
            return String.valueOf(amount);
        }
    }

    private String formatCompact(double value, String suffix) {
        String formatted = String.format(Locale.US, "%.2f", value)
                .replaceAll("0+$", "")
                .replaceAll("\\.$", "");
        if (formatted.endsWith(".0")) {
            formatted = formatted.substring(0, formatted.length() - 2);
        }
        return formatted + suffix;
    }

    private void safeUpdate() {
        try {
            if (isActive() && mc.world != null && mc.player != null) {
                updateScoreboard();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        try {
            if (!isActive() || mc.world == null || mc.player == null) return;

            long currentTime = System.currentTimeMillis();
            if (currentTime - lastScoreboardUpdate >= 1000) {
                updateScoreboard();
                lastScoreboardUpdate = currentTime;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onActivate() {
        if (mc.world == null || mc.player == null) return;
        Scoreboard scoreboard = mc.world.getScoreboard();

        originalObjective = scoreboard.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        keyallStartTime = System.currentTimeMillis();
        keyallInitialTime = 59 * 60 + 59; // 3599 seconds
        lastMsUpdate = System.currentTimeMillis();
        displayMs = 50 + (int) (Math.random() * 50);
        msChangeDirection = (Math.random() < 0.5) ? 1 : -1;
        updateScoreboard();
    }

    @Override
    public void onDeactivate() {
        if (mc.world == null) return;

        try {
            Scoreboard scoreboard = mc.world.getScoreboard();

            cleanupTeams(scoreboard);

            if (customObjective != null) {
                try {
                    scoreboard.removeObjective(customObjective);
                } catch (Exception e) {
                }
                customObjective = null;
            }

            if (originalObjective != null) {
                try {
                    scoreboard.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, originalObjective);
                } catch (Exception e) {
                    scoreboard.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, null);
                }
            } else {
                scoreboard.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, null);
            }

            originalObjective = null;
        } catch (Exception e) {
        }
    }

    private void cleanupTeams(Scoreboard scoreboard) {
        for (String teamName : teamNames) {
            try {
                Team team = scoreboard.getTeam(teamName);
                if (team != null) {
                    scoreboard.removeTeam(team);
                }
            } catch (Exception e) {
            }
        }
        teamNames.clear();
    }

    public void updateScoreboard() {
        try {
            if (mc.world == null || mc.player == null) return;

            Scoreboard scoreboard = mc.world.getScoreboard();
            if (customObjective == null) {
                customObjective = scoreboard.addObjective(
                        SCOREBOARD_NAME,
                        ScoreboardCriterion.DUMMY,
                        gradientTitle(title.get()),
                        ScoreboardCriterion.RenderType.INTEGER,
                        false,
                        (NumberFormat) BlankNumberFormat.INSTANCE
                );
            } else {
                customObjective.setDisplayName(gradientTitle(title.get()));
            }
            scoreboard.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, customObjective);

            List<MutableText> entries = generateEntriesText();

            for (int i = 0; i < entries.size(); i++) {
                String teamName = "argon_team_" + i;
                if (!teamNames.contains(teamName)) teamNames.add(teamName);

                Team t = scoreboard.getTeam(teamName);
                if (t == null) t = scoreboard.addTeam(teamName);
                t.setPrefix(entries.get(i));

                String holderName = "\u00A7" + Integer.toHexString(i);
                ScoreHolder holder = ScoreHolder.fromName(holderName);

                ScoreAccess score = scoreboard.getOrCreateScore(holder, customObjective);
                score.setScore(entries.size() - i);

                scoreboard.addScoreHolderToTeam(holderName, t);

            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private int getRealPing() {
        if (mc.player == null || mc.getNetworkHandler() == null) return 0;

        PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry != null ? entry.getLatency() : 0;
    }

    private String getKeyallTimer() {
        String realKeyall = getRealKeyallFromScoreboard();
        if (realKeyall != null) {
            return realKeyall;
        }

        long elapsed = System.currentTimeMillis() - keyallStartTime;
        long elapsedSeconds = elapsed / 1000;
        long remainingSeconds = Math.max(0, keyallInitialTime - elapsedSeconds);

        long minutes = remainingSeconds / 60;
        long seconds = remainingSeconds % 60;

        return String.format("%dm %ds", minutes, seconds);
    }

    private String getRealKeyallFromScoreboard() {
        if (mc.world == null || mc.player == null) return null;

        try {
            Scoreboard scoreboard = mc.world.getScoreboard();
            ScoreboardObjective objective = scoreboard.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
            if (objective == null) return null;

            for (ScoreHolder holder : scoreboard.getKnownScoreHolders()) {
                Team team = scoreboard.getScoreHolderTeam(holder.getNameForScoreboard());
                if (team != null) {
                    String prefix = team.getPrefix().getString();
                    String suffix = team.getSuffix().getString();
                    String fullText = prefix + suffix;

                    if (fullText.toLowerCase().contains("keyall") || fullText.toLowerCase().contains("key all")) {
                        String timer = extractTimerFromText(fullText);
                        if (timer != null) {
                            return timer;
                        }
                    }
                }
            }
        } catch (Exception e) {
        }
        return null;
    }

    private String extractTimerFromText(String text) {
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("(\\d+)m\\s*(\\d+)s");
        java.util.regex.Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            return matcher.group(1) + "m " + matcher.group(2) + "s";
        }

        pattern = java.util.regex.Pattern.compile("(\\d+):(\\d+)");
        matcher = pattern.matcher(text);
        if (matcher.find()) {
            return matcher.group(1) + "m " + matcher.group(2) + "s";
        }

        return null;
    }

    private String getFooterWithMs() {
        long currentTime = System.currentTimeMillis();

        if (currentTime - lastMsUpdate > 2000 + (long)(Math.random() * 2000)) {
            int change = 1 + (int)(Math.random() * 5);
            displayMs += msChangeDirection * change;

            if (displayMs < 20) {
                displayMs = 20;
                msChangeDirection = 1;
            } else if (displayMs > 150) {
                displayMs = 150;
                msChangeDirection = -1;
            }

            if (Math.random() < 0.1) {
                msChangeDirection *= -1;
            }

            lastMsUpdate = currentTime;
        }

        String raw = footer.get();
        int start = raw.indexOf('(');
        int end = raw.indexOf(')');

        if (start == -1 || end == -1 || end <= start) {
            return raw;
        }

        String region = raw.substring(0, start).trim();
        return region + "(" + displayMs + "ms)";
    }

    private List<MutableText> generateEntriesText() {
        return List.of(
                text(" "),
                colored("$ ", 0x00FF00).append(colored("Money: ", 0xFFFFFF)).append(colored(money.get(), 0x00FF00)),
                colored("★ ", 0xA503FC).append(colored("Shards: ", 0xFFFFFF)).append(colored(shards.get(), 0xA503FC)),
                colored("🗡 ", 0xFF0000).append(colored("Kills: ", 0xFFFFFF)).append(colored(kills.get(), 0xFF0000)),
                colored("☠ ", 0xFC7703).append(colored("Deaths: ", 0xFFFFFF)).append(colored(deaths.get(), 0xFC7703)),
                colored("⌛ ", 0x00A2FF).append(colored("Keyall: ", 0xFFFFFF)).append(colored(getKeyallTimer(), 0x00A2FF)),
                colored("⌚ ", 0xFFE600).append(colored("Playtime: ", 0xFFFFFF)).append(colored(playtime.get(), 0xFFE600)),
                colored("🪓 ", 0x00A2FF).append(colored("Team: ", 0xFFFFFF)).append(colored(team.get(), 0x00A2FF)),
                text(" "),
                footerText()
        );
    }

    private MutableText footerText() {
        String raw = getFooterWithMs();

        int start = raw.indexOf('(');
        int end = raw.indexOf(')');

        if (start == -1 || end == -1 || end <= start) {
            return colored(raw, 0xA0A0A0);
        }

        String region = raw.substring(0, start).trim();
        String pingValue = raw.substring(start + 1, end).trim();

        return colored(region + " ", 0xA0A0A0)
                .append(colored("(", 0xA0A0A0))
                .append(colored(pingValue, 0x00A2FF))
                .append(colored(")", 0xA0A0A0));
    }

    private MutableText colored(String text, int rgb) {
        return Text.literal(text).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(rgb)));
    }

    private MutableText text(String s) {
        return Text.literal(s);
    }

    private MutableText gradientTitle(String text) {
        if (text == null || text.isBlank()) text = "Argon on top";
        return gradient(text, 0x007CF9, 0x00C6F9);
    }

    private MutableText gradient(String text, int startColor, int endColor) {
        if (text == null || text.isEmpty()) return Text.literal(" ");
        int startR = (startColor >> 16) & 0xFF;
        int startG = (startColor >> 8) & 0xFF;
        int startB = startColor & 0xFF;

        int endR = (endColor >> 16) & 0xFF;
        int endG = (endColor >> 8) & 0xFF;
        int endB = endColor & 0xFF;

        MutableText result = Text.empty();
        int len = Math.max(1, text.length());
        for (int i = 0; i < len; i++) {
            float t = (float) i / Math.max(len - 1, 1);
            int r = Math.round(startR + (endR - startR) * t);
            int g = Math.round(startG + (endG - startG) * t);
            int b = Math.round(startB + (endB - startB) * t);
            result.append(Text.literal(String.valueOf(text.charAt(i)))
                    .setStyle(Style.EMPTY.withColor(TextColor.fromRgb((r << 16) | (g << 8) | b))));
        }
        return result;
    }
}
