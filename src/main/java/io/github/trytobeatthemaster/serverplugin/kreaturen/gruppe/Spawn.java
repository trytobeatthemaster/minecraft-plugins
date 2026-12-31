package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

/**
 * Mitglieder, die zu Beginn einer Phase dazukommen.
 *
 * @param kind      Kennung der Figur
 * @param base      Anzahl für einen Spieler
 * @param perPlayer zusätzlich für jeden weiteren Spieler
 * @param max       Obergrenze
 */
public record Spawn(String kind, Role role, int base, int perPlayer, int max) {

    /** Anzahl bei so vielen Spielern, begrenzt durch die noch freien Plätze der Gruppe. */
    public int count(int players, int free) {
        int wanted = base + perPlayer * Math.max(0, players - 1);
        return Math.clamp(Math.min(wanted, max), 0, Math.max(0, free));
    }
}
