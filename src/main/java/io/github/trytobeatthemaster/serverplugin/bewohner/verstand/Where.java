package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/** Wo eine Handlung stattfindet. Wer den Ort nicht hat, kann sie nicht wählen. */
public enum Where {
    /** Wo er gerade steht */
    HIER,
    EIGENE_TUER,
    ARBEIT,
    GLOCKE,
    LIEBLINGSPLATZ,
    /** Am eigenen Bett */
    ZUHAUSE,
    /** Brennendes Lagerfeuer oder heißer Ofen */
    FEUER,
    FELD,
    UFER,
    /** Hoch oder weit draußen */
    AUSSICHT,
    /** Vor Baum, Krippe oder Markt */
    WEIHNACHTEN,
    /** Freie Stelle mit Schnee, nicht weit von der Dorfmitte */
    SCHNEE,
    /** Wie SCHNEE, solange im Dorf kein Schneemann steht */
    SCHNEEMANN,
    /** Eigene Tür, an der noch nichts hängt */
    SCHMUCKPLATZ,
    /** Beim nächsten Weidetier */
    WEIDE,
    /** Bei einem Golem, der Risse hat */
    GOLEM,
    /** Bei jemandem, dem Kinder hinterherlaufen */
    BESUCH,
    /** Bei einem Spieler mit Keks in der Hand */
    KEKS,
    /** Wo er steht, solange er einen Gegner sieht, vor dem er noch nicht gewarnt hat */
    GEFAHR,
    /** Bei einem Kind, das allein in Gefahr ist */
    KIND_IN_GEFAHR,
    /** Wo er steht, wenn der Gegner seit Kurzem weg ist */
    ENTWARNUNG,
    /** Beim gewählten Partner, setzt die Entscheidung selbst ein */
    PARTNER
}
