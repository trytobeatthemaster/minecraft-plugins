package io.github.trytobeatthemaster.serverplugin.wald;

import java.util.function.Consumer;

/**
 * Einzelne Bäume für feste Orte der Karte. Sie wachsen aus keinem Setzling. y = 0 ist die erste Schicht über dem Boden,
 * bei den ertrunkenen Bäumen die erste über dem Grund des Tümpels. Größer als ein Chunk, deshalb beim Weltbau
 * stückweise setzen, siehe {@link Planting}.
 */
public enum Landmark {
    /** Liegt von Südwesten nach Nordosten, (0, 0, 0) ist die Mitte des Stamms auf Höhe der Ufer. */
    GEFALLENE_FICHTE(Wood.SPRUCE, "Die gefallene Fichte", LandmarkTrees::fallenSpruce),
    /** Der höchste der ertrunkenen Bäume, als einziger mit Gabel. */
    ERTRUNKENE_GABEL(Wood.SPRUCE, "Die ertrunkene Gabel", LandmarkTrees::drownedFork),
    /** Kahler Stamm, je nach Zufallszahl kniehoch bis 20 Blöcke. */
    ERTRUNKENER_STAMM(Wood.SPRUCE, "Ertrunkener Stamm", LandmarkTrees::drownedTrunk),
    /** Fuß im Westen, die Krone liegt nach Osten. */
    WINDFAHNE(Wood.SPRUCE, "Die Windfahne", LandmarkTrees::windVane),
    /** Hohe Kiefer der Hochwälder: langer kahler Stamm, oben flache Büschel. Fuß 2 x 2. */
    HOCHKIEFER(Wood.SPRUCE, "Hochkiefer", LandmarkTrees::tallPine),
    KIEFER(Wood.SPRUCE, "Kiefer", LandmarkTrees::pine),
    /** Klein und schief, die flache Krone weht nach Osten. */
    WINDKIEFER(Wood.SPRUCE, "Windkiefer", LandmarkTrees::windPine),
    /**
     * Eingang im Süden, zweite Öffnung im Norden, für einen anderen Lauf des Bachs mit {@link TreePlan#turned} drehen.
     * Die Zufallszahl 7 gibt die flachste Krone, genau 88 Blöcke breit.
     */
    HOHLE_EICHE(Wood.OAK, "Die hohle Eiche", LandmarkTrees::hollowOak);

    private final Wood wood;
    private final String title;
    private final Consumer<Sketch> shape;

    Landmark(Wood wood, String title, Consumer<Sketch> shape) {
        this.wood = wood;
        this.title = title;
        this.shape = shape;
    }

    public String title() {
        return title;
    }

    public TreePlan plan(long seed) {
        Sketch sketch = new Sketch(wood, seed);
        shape.accept(sketch);
        return sketch.plan();
    }
}
