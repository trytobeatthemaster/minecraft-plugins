package io.github.trytobeatthemaster.serverplugin.rauchen;

/**
 * Ein Spruch.
 *
 * @param id       feste Kennung, davon hängt der Klang ab
 * @param figure   wer ihn sagt, 1 bis 4
 * @param answerTo Kennung des Spruchs davor, leer bei einer Eröffnung
 * @param speech   wann in der Aufnahme geredet wird
 */
public record Saying(String id, int figure, Occasion occasion, String answerTo, String text, Speech speech) {

    public static final int FIGURES = 4;
    public static final int MAX_LENGTH = 128;
    static final int MAX_SECONDS = 12;
    /** Danach wirkt der Satz noch kurz nach. Der nächste kommt etwa anderthalb Sekunden nach dem letzten Wort */
    private static final int ECHO = 18;
    private static final int MIN_TICKS = 36;
    private static final int MAX_TICKS = MAX_SECONDS * 20 + ECHO;

    Saying(String id, int figure, Occasion occasion, String answerTo, String text) {
        this(id, figure, occasion, answerTo, text, Speech.guess(text));
    }

    /** Name des Klangs im Ressourcenpaket. */
    public String sound() {
        return "serverplugin:rauchen." + id;
    }

    /** Enthält ein Husten, das in der Aufnahme schon steckt. */
    public boolean coughs() {
        return speech.cough() != null;
    }

    /** So lange hat die Figur das Wort. */
    public int ticks() {
        return Math.clamp(speech.end() + ECHO, MIN_TICKS, MAX_TICKS);
    }
}
