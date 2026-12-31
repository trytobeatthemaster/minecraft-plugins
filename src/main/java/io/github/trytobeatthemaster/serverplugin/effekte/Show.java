package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.function.BiFunction;
import org.bukkit.Material;

/** Alle Shows für Menü, Befehl und Zünder. Eine neue braucht nur eine Zeile hier. */
enum Show {
    KANONE("Schneekanone", "Schwenkt wie auf der Skipiste und beschneit alles", Material.SNOW_BLOCK,
        (stage, text) -> new SnowCannon(stage)),
    DROHNEN("Drohnenshow", "Leuchtende Bilder am Himmel, auch mit eigenem Text", Material.SEA_LANTERN,
        DroneShow::classic),
    FEUERWERK("Feuerwerksshow", "Raketen, Schneeflocken, Herz und großes Finale", Material.FIREWORK_ROCKET,
        (stage, text) -> new FireworkShow(stage)),
    DRACHE("Eisdrache", "Fliegt eine Acht über dir und speit Schnee", Material.DRAGON_HEAD,
        (stage, text) -> new IceDragon(stage)),
    WIRBEL("Schneewirbel", "Ein Wirbelsturm, der Eis und Geschenke mitreißt", Material.WIND_CHARGE,
        (stage, text) -> new Whirlwind(stage)),
    POLARLICHT("Polarlicht", "Wogende Vorhänge aus Licht am Nachthimmel", Material.AMETHYST_CLUSTER,
        (stage, text) -> new Aurora(stage)),
    FONTAENEN("Schneefontänen", "Neun Fontänen tanzen im Takt", Material.POWDER_SNOW_BUCKET,
        (stage, text) -> new Fountains(stage)),
    SILVESTER("Silvester-Countdown", "Drohnen zählen von 10 herunter, dann Jahreszahl und Feuerwerk", Material.CLOCK,
        (stage, text) -> new NewYearShow(stage));

    final String title;
    final String description;
    final Material icon;
    private final BiFunction<Stage, String, Effect> factory;

    Show(String title, String description, Material icon, BiFunction<Stage, String, Effect> factory) {
        this.title = title;
        this.description = description;
        this.icon = icon;
        this.factory = factory;
    }

    /** text darf leer sein. */
    Effect create(Stage stage, String text) {
        return factory.apply(stage, text);
    }

    String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    static Show byId(String id) {
        for (Show show : values()) {
            if (show.id().equalsIgnoreCase(id)) {
                return show;
            }
        }
        return null;
    }
}
