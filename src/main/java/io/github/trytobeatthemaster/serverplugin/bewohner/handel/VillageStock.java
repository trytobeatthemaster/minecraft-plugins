package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

/** Woher der Handel weiß, was ein Dorf hat. Geschätzt wird in {@link EstimatedStock}. */
public interface VillageStock {

    /** In Lasten und nur, was das Dorf entbehren kann. */
    double level(String village, Good good);

    /** Legt Lasten dazu, negativ nimmt welche weg. false: So viel ist nicht da oder passt nicht, dann ändert sich nichts. */
    boolean move(String village, Good good, int loads);
}
