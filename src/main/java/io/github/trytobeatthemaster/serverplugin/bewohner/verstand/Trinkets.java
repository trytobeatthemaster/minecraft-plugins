package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.List;

/** Was jemand bei sich trägt, wenn er gerade nichts Eigenes vorhat. Nur zu sehen, er läuft dabei wie immer. */
public final class Trinkets {

    private static final List<String> CHILD = List.of("stick", "snowball", "feather", "sweet_berries", "paper");
    private static final List<String> ADULT = List.of("bread", "bucket", "brush", "apple", "lantern", "firework_star", "string");

    private Trinkets() {
    }

    /** @param round wechselt der, trägt er vielleicht etwas anderes. Namen wie in Minecraft */
    public static String of(Mind mind, long round) {
        String tool = mind.adult() ? WorkDeeds.craft(mind).prop() : null;
        List<String> things = mind.adult() ? ADULT : CHILD;
        return tool != null ? tool : things.get((int) (Dice.roll(mind.id(), "dabei", round) * things.size()));
    }
}
