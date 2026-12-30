package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

/** Aufgabe eines Mitglieds innerhalb seiner Gruppe. */
public enum Role {
    /** Dorfbewohner, der die Phasen ausruft */
    HOST(false),
    GUEST(false), CHILD(false),
    /** Eisengolems des Dorfes */
    GUARD(false),
    MESSENGER(true), CAPTAIN(true), ARCHER(true),
    /** Trägt Beute weg */
    CARRIER(true),
    /** Stört Spieler und schneit Dorfbewohner ein */
    HARASSER(true);

    private final boolean foe;

    Role(boolean foe) {
        this.foe = foe;
    }

    /** Gegner müssen besiegt werden und verschwinden am Ende. */
    public boolean foe() {
        return foe;
    }
}
