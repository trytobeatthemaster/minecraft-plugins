package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/**
 * Wie ein Ort wächst. Alles, was den Startort von anderen Orten unterscheidet, hängt an diesem Wert. Ist aus ihm ein
 * Städtchen geworden und das Wichtige aus dem Entwurf fertig, gilt auch dort wieder das gewöhnliche Tempo.
 */
public enum Growth {
    RUHIG, STARTORT;

    /** Diese Kennung im Katalog heißt: gibt es nur im Startort */
    static final String ONLY_THERE = "startort";
    /** Ab so vielen Bauten mit eigener Grundfläche ist der Startort ein Städtchen */
    static final int TOWN = 38;
    /** Danach wird nur noch vereinzelt neu gebaut, bis hierhin */
    static final int MOST_HOUSES = 44;
    /** So viele Vorhaben dürfen beschlossen sein: eins im Bau, eins im Wartestand. Baustellen vom Anfang zählen mit */
    static final int BEGUN = 2;
    /** So viel trägt jeder am Tag zur Baustelle */
    static final int LOADS_PER_DAY = 7;
    /** Vom letzten Rat bis zum nächsten Aushang */
    static final int ROUND = 1;
    /** Entstand so lange nichts Neues, fängt der Ort damit an, ohne lange darüber abzustimmen */
    static final int OVERDUE = 6;
    /** Tage zwischen zwei Booten mit neuen Leuten */
    static final int BOAT_EVERY = 4;
    static final double BOAT_CHANCE = 0.7;
    /** So viele dürfen im Gasthaus wohnen, ohne dass das Boot wieder umkehrt */
    static final int LODGERS = 2;
    /** Wer so lange ohne Aufgabe ist, hätte gern eine Werkstatt */
    static final int IDLE_AFTER = 4;

    /** So viele Läden und Werkstätten hat der Ort höchstens, sonst gliche er jedem anderen */
    static final int TRADES = 6;

    /** Ein altes Haus herzurichten kostet halb so viel wie ein neues. */
    static Cost mended(Cost cost) {
        return new Cost((cost.wood() + 1) / 2, (cost.stone() + 1) / 2, (cost.wool() + 1) / 2, (cost.metal() + 1) / 2);
    }

    /** Im Startort wohnen kleinere Haushalte: zwei statt drei Betten, mit Obergeschoss drei statt fünf. */
    int beds(int planned) {
        return this == STARTORT ? planned * 2 / 3 : planned;
    }

    /** Kleine Stuben brauchen weniger Holz. */
    int fires(int houses) {
        return this == STARTORT ? (2 * houses + 2) / 3 : houses;
    }

    /** Häuser stehen hier genug, deshalb dürfen schon im Weiler so viele wohnen wie in einem Dorf. */
    int people(Rank rank, int most) {
        return this == STARTORT && rank == Rank.WEILER ? Rank.DORF.people(false) : most;
    }

    int houses(Rank rank) {
        return this == STARTORT ? MOST_HOUSES : rank.buildings();
    }

    /** So weit um die Glocke darf gebaut werden. */
    int reach() {
        return this == STARTORT ? 96 : Sites.REACH;
    }
}
