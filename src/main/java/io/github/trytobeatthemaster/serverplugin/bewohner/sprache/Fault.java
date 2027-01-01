package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

/** Warum eine Antwort des Sprachmodells nicht zu gebrauchen ist. */
enum Fault {
    FORM("Form"), ROLLE("aus der Rolle"), BEFEHL("Befehl oder Link"), UNFLAETIG("unflätig"), PREIS("falsche Zahl"),
    WARE("falsche Ware"), GESCHENK("Geschenk"), NAME("fremder Name"), LAENGE("zu lang"), WIEDERHOLUNG("wiederholt sich");

    private final String title;

    Fault(String title) {
        this.title = title;
    }

    /** So steht es in {@code /ki}. */
    String title() {
        return title;
    }
}
