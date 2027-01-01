package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/** Warum sich eine Freundschaft ändert, mit der Grenze je Spieltag. Reihenfolge nie ändern, sie wird gespeichert. */
public enum BondReason {
    ALLTAG(5),
    HILFE(10),
    RETTUNG(15),
    HOERENSAGEN(5),
    SCHADEN(30),
    VERBRECHEN(60),
    EREIGNIS(20),
    ENTSCHULDIGUNG(15),
    /** Rat, Streit und Versöhnung in einer Siedlung */
    RAT(20);

    private final int perDay;

    BondReason(int perDay) {
        this.perDay = perDay;
    }

    int perDay() {
        return perDay;
    }
}
