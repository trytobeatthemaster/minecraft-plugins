package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/**
 * Worum es in einer Erinnerung geht.
 *
 * <p>Kennungen nie umbenennen, sie stehen in den gespeicherten Dateien. Ein neues Thema ist eine Zeile.
 */
public enum Topic {
    GESPRAECH(20, 2, 0, 0, null),
    HANDEL(15, 3, 1, 0, BondReason.ALLTAG),
    STREIT(35, 4, 0, 0, null),
    GESCHENK(40, 8, 3, 1, BondReason.ALLTAG),
    BITTE_ERFUELLT(40, 8, 8, 1, BondReason.HILFE),
    VERSPRECHEN_GEBROCHEN(45, 8, -5, 0, BondReason.SCHADEN),
    HILFE(55, 12, 6, 3, BondReason.HILFE),
    SCHLAG(60, 10, -15, -6, BondReason.SCHADEN),
    RETTUNG(80, 30, 15, 6, BondReason.RETTUNG),
    /** Die Folgen für Freundschaften gibt das Ereignis selbst an */
    EREIGNIS(80, 30, 0, 0, null),
    TOD(90, 40, 0, 0, null),
    /** Ein Spieler hat einen Bewohner getötet. Betroffen ist die Familie, alle anderen sind Augenzeugen */
    TOETUNG(90, 40, -60, -30, BondReason.VERBRECHEN),
    VERSOEHNUNG(35, 4, 0, 0, null),
    /** Ab hier Vorfälle einer Siedlung, Gewichte wie in {@code Folk.Moment} */
    RAT(30, 6, 0, 0, null),
    BAU(55, 10, 0, 0, null),
    RUECKSCHLAG(60, 12, 0, 0, null),
    FEST(50, 10, 0, 0, null),
    NEUIGKEIT(35, 6, 0, 0, null);

    /** Ab dieser Stärke erzählt man es weiter. */
    public static final double NEWS = 25;

    private final double weight;
    private final double halfLife;
    private final int bond;
    private final int witnessBond;
    private final BondReason reason;

    Topic(double weight, double halfLife, int bond, int witnessBond, BondReason reason) {
        this.weight = weight;
        this.halfLife = halfLife;
        this.bond = bond;
        this.witnessBond = witnessBond;
        this.reason = reason;
    }

    public double weight() {
        return weight;
    }

    /** In Spieltagen. */
    public double halfLife() {
        return halfLife;
    }

    /** Wirkung auf die Freundschaft zum Spieler bei dem, den es betrifft. */
    public int bond() {
        return bond;
    }

    public int witnessBond() {
        return witnessBond;
    }

    /** null, wenn das Thema keine Freundschaft verändert. */
    public BondReason reason() {
        return reason;
    }

    public boolean bad() {
        return bond < 0 || this == TOD || this == STREIT || this == RUECKSCHLAG;
    }
}
