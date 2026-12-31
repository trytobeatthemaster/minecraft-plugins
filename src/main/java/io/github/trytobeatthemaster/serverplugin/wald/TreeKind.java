package io.github.trytobeatthemaster.serverplugin.wald;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Baumformen je Holzart. Innerhalb einer Holzart von klein nach groß sortiert, damit {@link Choice} eine
 * kleinere findet, wenn es eng ist. Aus Kennung und Zufallszahl entsteht immer derselbe Baum, deshalb Formen nur vorsichtig ändern:
 * Ein beim Absturz halb gewachsener Baum wird daraus zu Ende gebaut.
 */
public enum TreeKind {
    KRUMMEICHE(Wood.OAK, "Krummeiche", Rarity.COMMON, LeafTrees::crookedOak),
    FELDEICHE(Wood.OAK, "Feldeiche", Rarity.COMMON, LeafTrees::fieldOak),
    GABELEICHE(Wood.OAK, "Gabeleiche", Rarity.RARE, LeafTrees::forkedOak),
    ALTE_EICHE(Wood.OAK, "Alte Eiche", Rarity.GIANT, LeafTrees::oldOak),

    SCHLANKE_FICHTE(Wood.SPRUCE, "Schlanke Fichte", Rarity.COMMON, NeedleTrees::slimSpruce),
    SCHNEEFICHTE(Wood.SPRUCE, "Schneefichte", Rarity.RARE, NeedleTrees::snowySpruce),
    LICHTERFICHTE(Wood.SPRUCE, "Lichterfichte", Rarity.SPECIAL, NeedleTrees::glowingSpruce),
    HOCHFICHTE(Wood.SPRUCE, "Hochfichte", Rarity.GIANT, NeedleTrees::tallSpruce),
    URFICHTE(Wood.SPRUCE, "Urfichte", Rarity.RARE_GIANT, NeedleTrees::ancientSpruce),

    HAENGEBIRKE(Wood.BIRCH, "Hängebirke", Rarity.COMMON, LeafTrees::weepingBirch),
    REIFBIRKE(Wood.BIRCH, "Reifbirke", Rarity.RARE, LeafTrees::frostedBirch),
    HOCHBIRKE(Wood.BIRCH, "Hochbirke", Rarity.GIANT, LeafTrees::tallBirch),

    LIANENBAUM(Wood.JUNGLE, "Lianenbaum", Rarity.COMMON, WarmTrees::vineTree),
    ETAGENBAUM(Wood.JUNGLE, "Etagenbaum", Rarity.RARE, WarmTrees::tieredTree),
    KAPOKBAUM(Wood.JUNGLE, "Kapokbaum", Rarity.GIANT, WarmTrees::kapok),

    SCHIRMAKAZIE(Wood.ACACIA, "Schirmakazie", Rarity.COMMON, WarmTrees::umbrellaAcacia),
    WINDAKAZIE(Wood.ACACIA, "Windakazie", Rarity.RARE, WarmTrees::windAcacia),
    ALTE_AKAZIE(Wood.ACACIA, "Alte Akazie", Rarity.GIANT, WarmTrees::oldAcacia),

    SCHWARZEICHE(Wood.DARK_OAK, "Knorrige Schwarzeiche", Rarity.GIANT, LeafTrees::gnarledDarkOak),
    ZWILLINGSEICHE(Wood.DARK_OAK, "Zwillingseiche", Rarity.GIANT, LeafTrees::twinDarkOak),
    DUESTERRIESE(Wood.DARK_OAK, "Düsterriese", Rarity.RARE_GIANT, LeafTrees::giantDarkOak),

    STELZMANGROVE(Wood.MANGROVE, "Stelzmangrove", Rarity.COMMON, WarmTrees::stiltMangrove),
    BREITE_MANGROVE(Wood.MANGROVE, "Breite Mangrove", Rarity.RARE, WarmTrees::wideMangrove),
    HOHE_MANGROVE(Wood.MANGROVE, "Hohe Mangrove", Rarity.GIANT, WarmTrees::tallMangrove),

    SCHIRMKIRSCHE(Wood.CHERRY, "Schirmkirsche", Rarity.COMMON, LeafTrees::umbrellaCherry),
    HAENGEKIRSCHE(Wood.CHERRY, "Hängekirsche", Rarity.RARE, LeafTrees::weepingCherry),
    ALTE_KIRSCHE(Wood.CHERRY, "Alte Kirsche", Rarity.GIANT, LeafTrees::oldCherry),

    BLASSEICHE(Wood.PALE_OAK, "Schiefe Blasseiche", Rarity.GIANT, LeafTrees::leaningPaleOak),
    MOOSBART(Wood.PALE_OAK, "Moosbart", Rarity.GIANT, LeafTrees::mossyPaleOak),
    NEBELRIESE(Wood.PALE_OAK, "Nebelriese", Rarity.RARE_GIANT, LeafTrees::giantPaleOak),

    SAEULENPAPPEL(Wood.POPLAR, "Säulenpappel", Rarity.COMMON, LeafTrees::columnPoplar),
    ZITTERPAPPEL(Wood.POPLAR, "Zitterpappel", Rarity.RARE, LeafTrees::aspen),
    SILBERPAPPEL(Wood.POPLAR, "Silberpappel", Rarity.GIANT, LeafTrees::giantPoplar);

    /** Wie oft eine Form aus einem Setzling kommt, siehe {@link Choice}. */
    enum Rarity {
        COMMON(38, 0),
        RARE(12, 0),
        SPECIAL(2, 0),
        /** Aus vier Setzlingen die Regel, aus einem einzelnen eine große Ausnahme. */
        GIANT(2, 80),
        RARE_GIANT(0, 20);

        /** Gewicht für einen einzelnen Setzling. */
        final int single;
        /** Gewicht für vier Setzlinge im Quadrat. */
        final int square;

        Rarity(int single, int square) {
            this.single = single;
            this.square = square;
        }
    }

    private final Wood wood;
    private final String title;
    private final Rarity rarity;
    private final Consumer<Sketch> shape;

    TreeKind(Wood wood, String title, Rarity rarity, Consumer<Sketch> shape) {
        this.wood = wood;
        this.title = title;
        this.rarity = rarity;
        this.shape = shape;
    }

    public Wood wood() {
        return wood;
    }

    public String title() {
        return title;
    }

    Rarity rarity() {
        return rarity;
    }

    /** Große Form mit dickem Stamm. Ihre Mitte liegt zwischen vier Setzlingen. */
    public boolean isGiant() {
        return rarity == Rarity.GIANT || rarity == Rarity.RARE_GIANT;
    }

    public TreePlan plan(long seed) {
        Sketch sketch = new Sketch(wood, seed);
        shape.accept(sketch);
        return sketch.plan();
    }

    /** Alle Formen einer Holzart, von klein nach groß. */
    public static List<TreeKind> of(Wood wood) {
        return Arrays.stream(values()).filter(kind -> kind.wood == wood).toList();
    }

    /** Form zu ihrer Kennung, null wenn es sie nicht gibt. */
    public static TreeKind byId(String id) {
        return Arrays.stream(values()).filter(kind -> kind.name().equals(id.toUpperCase(Locale.ROOT))).findFirst().orElse(null);
    }
}
