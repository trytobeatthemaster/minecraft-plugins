package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.Set;
import java.util.UUID;

/**
 * Ausgang eines Geschenkeraubs, den ein anderes Paket gestartet hat.
 *
 * @param gifts   gerettete Geschenke
 * @param total   Geschenke zu Beginn
 * @param players wer mindestens 30 Sekunden oder bis zum Schluss dabei war, auch wenn er gerade tot oder offline ist
 */
public record RaidReport(Outcome outcome, int gifts, int total, Set<UUID> players) {

    public enum Outcome {
        WON, LOST,
        /** 30 Sekunden kein Spieler da, /abbrechen oder Abschalten des Plugins: zählt nicht */
        ABORTED
    }
}
