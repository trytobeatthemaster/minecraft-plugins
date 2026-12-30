package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.Random;

/**
 * Eine eingebaute Struktur.
 *
 * @param id     Name in Befehlen und config.yml
 * @param title  Name für Spieler
 * @param weight Häufigkeit im Vergleich zu den anderen
 */
public record Design(String id, String title, int weight, Builder builder) {

    @FunctionalInterface
    public interface Builder {
        void build(Plan plan, Random random);
    }

    public Plan plan(Random random) {
        Plan plan = new Plan();
        builder.build(plan, random);
        return plan;
    }
}
