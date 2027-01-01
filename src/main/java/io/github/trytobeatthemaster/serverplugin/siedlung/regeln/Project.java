package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Das laufende Vorhaben. */
public final class Project {

    public enum Phase { SAMMELN, BAU }

    private Motion motion;
    /** Nummer des Gebäudes, um das es geht. Ein Neubau bekommt sie schon mit dem Beschluss, damit die Baustelle eine hat */
    private int number;
    Phase phase = Phase.SAMMELN;
    int since;
    int left;
    /** Seit wann gebaut wird */
    int buildingSince;
    UUID master;
    /** Wer dagegen war, packt nur halb an */
    Set<UUID> against = new LinkedHashSet<>();
    Set<UUID> inFavor = new LinkedHashSet<>();
    /** Von Spielern gebracht, je Ware wie in Cost.GOODS */
    int[] donated = new int[Cost.GOODS.length];
    List<String> friends = new ArrayList<>();
    String wishedName = "";

    @SuppressWarnings("unused")
    private Project() {
    }

    Project(Motion motion, int number, int since, int left) {
        this.motion = motion;
        this.number = number;
        this.since = since;
        this.left = left;
    }

    Motion motion() {
        return motion;
    }

    void move(Motion motion) {
        this.motion = motion;
    }

    /** Nummer des Gebäudes, auch wenn es noch nicht steht. */
    public int number() {
        return number;
    }

    public String work() {
        return motion.work();
    }

    public Phase phase() {
        return phase;
    }

    public int left() {
        return left;
    }

    int donated(Good good) {
        for (int i = 0; i < Cost.GOODS.length; i++) {
            if (Cost.GOODS[i] == good) {
                return donated[i];
            }
        }
        return 0;
    }
}
