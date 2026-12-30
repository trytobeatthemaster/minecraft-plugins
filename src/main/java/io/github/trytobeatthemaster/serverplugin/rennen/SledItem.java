package io.github.trytobeatthemaster.serverplugin.rennen;

import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;

/** Was in den Geschenken auf der Strecke steckt. Die Gewichte gelten für Führende und für Letzte. */
enum SledItem {
    TURBO("Glühwein-Turbo", "Kurzer Schub", Material.HONEY_BOTTLE, NamedTextColor.GOLD, 3, 4),
    KANNE("Glühwein-Kanne", "Drei Schübe", Material.DRAGON_BREATH, NamedTextColor.RED, 0, 4),
    SCHNEEBALL("Riesenschneeball", "Rollt geradeaus und bringt andere ins Schleudern", Material.SNOW_BLOCK,
        NamedTextColor.WHITE, 4, 2),
    WICHTEL("Wilder Wichtel", "Jagt den Schlitten direkt vor dir", Material.FIREWORK_ROCKET, NamedTextColor.GREEN, 0, 4),
    GLATTEIS("Glatteis", "Eisfleck hinter dir", Material.BLUE_ICE, NamedTextColor.BLUE, 6, 1),
    STERN("Weihnachtsstern", "Unverwundbar und schneller", Material.NETHER_STAR, NamedTextColor.YELLOW, 0, 2),
    STURM("Schneesturm", "Bremst alle vor dir", Material.POWDER_SNOW_BUCKET, NamedTextColor.AQUA, 0, 1),
    SCHUTZENGEL("Schutzengel", "Fängt den nächsten Treffer ab", Material.TOTEM_OF_UNDYING, NamedTextColor.LIGHT_PURPLE, 4, 1);

    final String title;
    final String description;
    final Material icon;
    final NamedTextColor color;
    private final int leaderWeight;
    private final int lastWeight;

    SledItem(String title, String description, Material icon, NamedTextColor color, int leaderWeight, int lastWeight) {
        this.title = title;
        this.description = description;
        this.icon = icon;
        this.color = color;
        this.leaderWeight = leaderWeight;
        this.lastWeight = lastWeight;
    }

    /** back: 0 für den Führenden bis 1 für den Letzten. Wer hinten liegt, bekommt Stärkeres. */
    static SledItem draw(double back) {
        double sum = 0;
        for (SledItem item : values()) {
            sum += item.weight(back);
        }
        double pick = ThreadLocalRandom.current().nextDouble(sum);
        for (SledItem item : values()) {
            pick -= item.weight(back);
            if (pick < 0) {
                return item;
            }
        }
        return TURBO;
    }

    private double weight(double back) {
        return leaderWeight * (1 - back) + lastWeight * back;
    }
}
