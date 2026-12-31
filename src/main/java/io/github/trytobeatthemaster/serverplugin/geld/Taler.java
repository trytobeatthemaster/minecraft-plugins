package io.github.trytobeatthemaster.serverplugin.geld;

import java.util.Locale;
import java.util.OptionalLong;

/** Beträge und Zeiten als Text. */
public final class Taler {

    /** Größter Betrag, den man eingeben darf. */
    static final long MAX = 1_000_000_000;

    private Taler() {
    }

    /** Etwa "1 Taler" oder "1.250 Taler". */
    public static String format(long amount) {
        return number(amount) + " Taler";
    }

    /** Mit Vorzeichen, für Buchungen. */
    public static String signed(long amount) {
        return (amount > 0 ? "+" : "") + format(amount);
    }

    // Nicht Locale.GERMAN, sonst hängt der Punkt davon ab, welche Sprachdaten das Java des Servers hat
    static String number(long amount) {
        return String.format(Locale.ROOT, "%,d", amount).replace(',', '.');
    }

    /** Liest "1250" und "1.250". Leer bei allem, was kein Betrag von 0 bis MAX ist. */
    static OptionalLong parse(String text) {
        if (!text.matches("\\d{1,10}|\\d{1,3}(\\.\\d{3}){1,3}")) {
            return OptionalLong.empty();
        }
        long amount = Long.parseLong(text.replace(".", ""));
        return amount <= MAX ? OptionalLong.of(amount) : OptionalLong.empty();
    }

    static String ago(long millis) {
        long minutes = millis / 60_000;
        if (minutes < 1) {
            return "gerade eben";
        }
        if (minutes < 60) {
            return "vor " + minutes + " min";
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return "vor " + hours + " h";
        }
        return hours < 48 ? "vor 1 Tag" : "vor " + hours / 24 + " Tagen";
    }
}
