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
    private static final int MAX_TICKS = 124;

    /** Name des Klangs im Ressourcenpaket. */
    public String sound() {
        return "serverplugin:rauchen." + id;
    }

    /** Beginnt mit einem Husten, das in der Aufnahme schon steckt. */
    public boolean coughs() {
        return text.startsWith("*hust*");
    }

    /** So lange hat die Figur das Wort. Reicht für jede Stimme im Paket, das prüft VoicePackTest. */
    public int ticks() {
        return Math.min(Math.round(40 + text.length() * 1.2f), MAX_TICKS);
    }
}
