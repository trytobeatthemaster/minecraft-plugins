package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/** Wer einen Bewohner gerade steuern darf. Weiter oben gewinnt sofort. */
public enum Priority {
    /** Handel, Schlaf, Panik, Überfall: Hier greifen wir nie ein */
    VORRANG("Vanilla hat Vorrang"),
    /** An ein Ereignis oder einen Auftrag */
    AUSGELIEHEN("ausgeliehen"),
    GEFAHR("Gefahr"),
    GESPRAECH("wendet sich jemandem zu"),
    BEGLEITUNG("begleitet jemanden"),
    TREFFEN("trifft sich"),
    ALLTAG("Alltag"),
    /** Wir tun nichts, das Gehirn aus Vanilla macht, was es will */
    FREI("Vanilla-Zeit");

    private final String title;

    Priority(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }

    public boolean above(Priority other) {
        return compareTo(other) < 0;
    }
}
