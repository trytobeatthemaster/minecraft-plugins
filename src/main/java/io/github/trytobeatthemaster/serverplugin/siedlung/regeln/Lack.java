package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.List;

/**
 * Was jemanden am Tag gestört hat. Abends macht jeder höchstens einen Strich.
 *
 * <p>Die Gebäudearten stehen in der Reihenfolge, in der sie helfen.
 */
public enum Lack {
    SATT("nicht satt", Trait.FLEISSIG, 1, true, Craft.FELDHOF, Craft.STEG),
    KALT("gefroren", Trait.GESELLIG, -1, true, Craft.HOLZPLATZ),
    BETT("kein Bett", Trait.GROSSZUEGIG, 1, true, Craft.HAUS),
    WERKZEUG("kein Werkzeug", Trait.FLEISSIG, 1, false, Craft.STOLLEN, Craft.MARKT, Craft.SCHMIEDE),
    LAGER("Lager voll", Trait.GROSSZUEGIG, -1, false, Craft.LAGER),
    BAUSTOFF("Baustoff fehlt", Trait.FLEISSIG, 1, false, Craft.HOLZPLATZ, Craft.STEINBRUCH, Craft.SCHAEFEREI, Craft.STOLLEN,
        Craft.MARKT),
    ANGST("erschrocken", Trait.MUTIG, -1, false, Craft.WACHTURM, Craft.MAUER, Craft.LATERNEN),
    LANGEWEILE("langweilig", Trait.GESELLIG, 1, false, Craft.STUBE, Craft.SCHMUCK, Craft.BESONDERES),
    BROT("kein Brot", Trait.GROSSZUEGIG, 1, false, Craft.BACKHAUS),
    DUNKEL("zu dunkel", Trait.MUTIG, -1, false, Craft.LATERNEN),
    WEG("Weg zu weit", Trait.FLEISSIG, 1, false, Craft.WEG),
    WASSER("Wassergang", Trait.FLEISSIG, 1, false, Craft.BRUNNEN),
    ARBEIT("keine Aufgabe", Trait.FLEISSIG, 1, false, Craft.GEWERBE);

    private final String title;
    private final Trait trait;
    private final int sign;
    private final boolean urgent;
    private final List<Craft> remedies;

    Lack(String title, Trait trait, int sign, boolean urgent, Craft... remedies) {
        this.title = title;
        this.trait = trait;
        this.sign = sign;
        this.urgent = urgent;
        this.remedies = List.of(remedies);
    }

    public String title() {
        return title;
    }

    Trait trait() {
        return trait;
    }

    /** Wie sehr dieses Wesen dafür (positiv) oder dagegen (negativ) spricht. */
    int suits(int value) {
        return value * sign;
    }

    /** Hunger, Kälte und fehlende Betten dulden keine Wartezeit. */
    public boolean urgent() {
        return urgent;
    }

    List<Craft> remedies() {
        return remedies;
    }
}
