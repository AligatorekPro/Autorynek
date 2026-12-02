package pl.autorynek;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.MinecraftClient;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardEntry;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.Team;

/** Stan konta czytany z paska bocznego (scoreboard). */
public final class Balance {
    private Balance() {}

    private static final Pattern LINE = Pattern.compile(
        "(?i)(?:pieni\u0105dze|pieniadze|balance|stan konta|portfel|wallet|saldo|finanse|konto|^\\s*[\u00bb>]?\\s*\\$)"
            + "\\s*[:=\\-\u00bb]*[^0-9.,]*([0-9][0-9., \u00a0\u202f]*)(mld|[kmbt])?");

    /** -1 gdy nie udalo sie odczytac */
    public static double get() {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.world == null) return -1;
            Scoreboard sb = mc.world.getScoreboard();
            ScoreboardObjective obj = sb.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
            if (obj == null) return -1;
            for (ScoreboardEntry e : sb.getScoreboardEntries(obj)) {
                String owner = e.owner();
                StringBuilder sbd = new StringBuilder();
                Team t = sb.getScoreHolderTeam(owner);
                if (t != null) sbd.append(t.getPrefix().getString());
                sbd.append(owner);
                if (t != null) sbd.append(t.getSuffix().getString());
                if (e.display() != null) sbd.append(' ').append(e.display().getString());
                String line = Parse.clean(sbd.toString());
                Matcher m = LINE.matcher(line);
                if (m.find()) {
                    double v = Parse.price(m.group(1).trim() + (m.group(2) == null ? "" : m.group(2)));
                    if (v >= 0) return v;
                }
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }
}
