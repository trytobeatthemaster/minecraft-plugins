package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.List;
import java.util.UUID;

/**
 * Stimme im Rat.
 *
 * @param reasons die zwei stärksten Gründe, die zur Haltung passen, stärkster zuerst
 */
public record Vote(UUID who, int score, List<Because> reasons, String about) {

    public enum Stance { DAFUER, ENTHALTUNG, DAGEGEN }

    public Stance stance() {
        return score >= Numbers.FOR ? Stance.DAFUER : score <= Numbers.AGAINST ? Stance.DAGEGEN : Stance.ENTHALTUNG;
    }
}
