package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.Set;
import java.util.UUID;

/**
 * Ausgang eines Geschenkeraubs, den ein anderes Paket gestartet hat.
 *
 * @param probe   nur ausprobiert: zählt nie für die Geschichte und bringt keine Belohnung
 * @param gifts   gerettete Geschenke
 * @param total   Geschenke zu Beginn
 * @param players wer mindestens 30 Sekunden oder bis zum Schluss dabei war, auch wenn er gerade tot oder offline ist
 */
public record RaidReport(Outcome outcome, boolean probe, int gifts, int total, Set<UUID> players) {

    public enum Outcome {
        WON, LOST,
        /** Zählt nicht: 30 Sekunden niemand da, /abbrechen, Figuren per Befehl entfernt oder Plugin abgeschaltet */
        ABORTED
    }
}
