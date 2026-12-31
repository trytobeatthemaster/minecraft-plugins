package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.List;

/**
 * Was man von einer Handlung sieht und hört. Namen wie in Minecraft, ohne "minecraft:".
 *
 * @param prop     Gegenstand in den Armen, wird nur gezeigt
 * @param then     Gegenstand in der zweiten Hälfte, null wenn es derselbe bleibt
 * @param carried  trägt ihn schon auf dem Weg
 * @param sound    leiser Klang alle paar Sekunden
 * @param particle Partikel dazu
 * @param lines    was er dabei sagen kann, höchstens 60 Zeichen
 */
public record Show(String prop, String then, boolean carried, Pose pose, String sound, String particle, List<String> lines) {

    /** Zeigt nichts, für Handlungen mit eigener Darstellung. */
    public static final Show NONE = of(null);

    public static Show of(String prop) {
        return new Show(prop, null, false, null, null, null, List.of());
    }

    public Show then(String then) {
        return new Show(prop, then, carried, pose, sound, particle, lines);
    }

    public Show carry() {
        return new Show(prop, then, true, pose, sound, particle, lines);
    }

    public Show pose(Pose pose) {
        return new Show(prop, then, carried, pose, sound, particle, lines);
    }

    public Show sound(String sound) {
        return new Show(prop, then, carried, pose, sound, particle, lines);
    }

    public Show particle(String particle) {
        return new Show(prop, then, carried, pose, sound, particle, lines);
    }

    public Show says(String... lines) {
        return new Show(prop, then, carried, pose, sound, particle, List.of(lines));
    }
}
