package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/**
 * Urteil über einen Anstoß.
 *
 * @param reason  Klartext fürs Protokoll und für die Spielleitung
 * @param instead was stattdessen ginge, leer wenn nichts
 */
public record Verdict(boolean accepted, String reason, String instead) {

    static Verdict yes(String reason) {
        return new Verdict(true, reason, "");
    }

    static Verdict no(String reason) {
        return new Verdict(false, reason, "");
    }

    static Verdict no(String reason, String instead) {
        return new Verdict(false, reason, instead);
    }
}
