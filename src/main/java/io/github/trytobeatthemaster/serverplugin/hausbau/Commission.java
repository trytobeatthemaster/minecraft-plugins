package io.github.trytobeatthemaster.serverplugin.hausbau;

/**
 * Auftrag für ein Haus. Gleicher Auftrag, gleiches Haus.
 *
 * @param wealth Wohlstand von 1 bis 5: Größe, Baustoffe und Schmuck
 * @param festive mit Weihnachtsschmuck
 * @param stage  Ausbaustufe von 1 bis {@link #STAGES}. Höhere Stufen bauen nur an und stocken auf
 * @param den    mit Pokerraum, wo einer hineinpasst. Häuser von früher haben keinen und bleiben, wie sie sind
 * @param garden dieser Streifen des Grundstücks wird Garten. Ohne ändert sich an keinem Haus ein Block
 */
public record Commission(Site site, Purpose purpose, Style style, int wealth, int stage, long seed, boolean festive, boolean den,
                         Garden garden) {

    public static final int STAGES = 5;

    public Commission {
        if (wealth < 1 || wealth > 5 || stage < 1 || stage > STAGES) {
            throw new IllegalArgumentException("Wohlstand und Stufe gehen von 1 bis 5");
        }
    }

    /** Ohne Garten. */
    public Commission(Site site, Purpose purpose, Style style, int wealth, int stage, long seed, boolean festive, boolean den) {
        this(site, purpose, style, wealth, stage, seed, festive, den, Garden.NONE);
    }

    /** Ohne Pokerraum. */
    public Commission(Site site, Purpose purpose, Style style, int wealth, int stage, long seed, boolean festive) {
        this(site, purpose, style, wealth, stage, seed, festive, false);
    }

    /** Ohne Pokerraum und ohne Weihnachtsschmuck. */
    public Commission(Site site, Purpose purpose, Style style, int wealth, int stage, long seed) {
        this(site, purpose, style, wealth, stage, seed, false);
    }

    public Commission at(int newStage) {
        return new Commission(site, purpose, style, wealth, newStage, seed, festive, den, garden);
    }

    public Commission seed(long newSeed) {
        return new Commission(site, purpose, style, wealth, stage, newSeed, festive, den, garden);
    }

    public Commission festive(boolean newFestive) {
        return new Commission(site, purpose, style, wealth, stage, seed, newFestive, den, garden);
    }

    public Commission den(boolean newDen) {
        return new Commission(site, purpose, style, wealth, stage, seed, festive, newDen, garden);
    }

    public Commission garden(Garden newGarden) {
        return new Commission(site, purpose, style, wealth, stage, seed, festive, den, newGarden);
    }
}
