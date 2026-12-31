package io.github.trytobeatthemaster.serverplugin.rauchen;

/**
 * Ein Spruch.
 *
 * @param id       feste Kennung, davon hängt der Klang ab
 * @param figure   wer ihn sagt, 1 bis 4
 * @param answerTo Kennung des Spruchs davor, leer bei einer Eröffnung
 */
public record Saying(String id, int figure, Occasion occasion, String answerTo, String text) {

    public static final int FIGURES = 4;
    public static final int MAX_LENGTH = 90;
    private static final int MIN_TICKS = 50;
    private static final int MAX_TICKS = 124;

    /** Name des Klangs im Ressourcenpaket. */
    public String sound() {
        return "serverplugin:rauchen." + id;
    }

    /** So lange hat die Figur das Wort. */
    public int ticks() {
        return Math.clamp(Math.round(16 + text.length() * 1.2f), MIN_TICKS, MAX_TICKS);
    }
}
