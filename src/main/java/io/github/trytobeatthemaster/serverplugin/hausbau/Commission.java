package io.github.trytobeatthemaster.serverplugin.hausbau;

/**
 * Auftrag für ein Haus. Gleicher Auftrag, gleiches Haus.
 *
 * @param wealth Wohlstand von 1 bis 5: Größe, Baustoffe und Schmuck
 * @param festive mit Weihnachtsschmuck
 * @param stage  Ausbaustufe von 1 bis {@link #STAGES}. Höhere Stufen bauen nur an und stocken auf
 */
public record Commission(Site site, Purpose purpose, Style style, int wealth, int stage, long seed, boolean festive) {

    public static final int STAGES = 5;

    public Commission {
        if (wealth < 1 || wealth > 5 || stage < 1 || stage > STAGES) {
            throw new IllegalArgumentException("Wohlstand und Stufe gehen von 1 bis 5");
        }
    }

    /** Ohne Weihnachtsschmuck. */
    public Commission(Site site, Purpose purpose, Style style, int wealth, int stage, long seed) {
        this(site, purpose, style, wealth, stage, seed, false);
    }

    public Commission at(int newStage) {
        return new Commission(site, purpose, style, wealth, newStage, seed, festive);
    }

    public Commission seed(long newSeed) {
        return new Commission(site, purpose, style, wealth, stage, newSeed, festive);
    }

    public Commission festive(boolean newFestive) {
        return new Commission(site, purpose, style, wealth, stage, seed, newFestive);
    }
}
