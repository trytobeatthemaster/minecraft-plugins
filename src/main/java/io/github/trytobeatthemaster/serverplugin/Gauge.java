package io.github.trytobeatthemaster.serverplugin;

import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Balken und Farben für die Leistungsanzeige, ohne Bukkit. */
final class Gauge {

    private static final int WIDTH = 20;
    private static final double BUSY = 0.75;
    private static final double FULL = 0.9;
    private static final double GIGABYTE = 1 << 30;

    private Gauge() {
    }

    /** share: Auslastung von 0 bis 1. Werte außerhalb werden gekappt, Messungen liegen manchmal knapp daneben. */
    static Component bar(double share) {
        double shown = Math.clamp(share, 0, 1);
        int filled = (int) Math.round(shown * WIDTH);
        NamedTextColor color = load(shown);
        return Component.text("|".repeat(filled), color)
            .append(Component.text("|".repeat(WIDTH - filled), NamedTextColor.DARK_GRAY))
            .append(Component.text(" " + Math.round(shown * 100) + " %", color));
    }

    static NamedTextColor load(double share) {
        return share >= FULL ? NamedTextColor.RED : share >= BUSY ? NamedTextColor.YELLOW : NamedTextColor.GREEN;
    }

    /** 20 ist voll, ab 18 merkt man kaum etwas. */
    static NamedTextColor tps(double tps) {
        return tps >= 18 ? NamedTextColor.GREEN : tps >= 15 ? NamedTextColor.YELLOW : NamedTextColor.RED;
    }

    static String gigabytes(long bytes) {
        return number(bytes / GIGABYTE) + " GB";
    }

    static String number(double value) {
        return String.format(Locale.GERMANY, "%.1f", value);
    }
}
