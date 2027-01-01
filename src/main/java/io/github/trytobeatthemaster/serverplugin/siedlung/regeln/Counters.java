package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.EnumMap;
import java.util.Map;

/** Zählt mit, was sonst nirgends steht. Nur für Messungen und die Auskunft an Admins. */
public final class Counters {

    public enum What {
        FEHDE_VORBEI, FEHDE_TAGE, SUPPENTAGE, FADEN_KETTE, ABGEWEHRT, GLIMPFLICH, TEUER, HANDEL, AUFGEGEBEN, STUMM
    }

    private Map<What, Integer> counts = new EnumMap<>(What.class);

    public int get(What what) {
        return counts.getOrDefault(what, 0);
    }

    void add(What what) {
        counts.merge(what, 1, Integer::sum);
    }

    void feudEnded(int days) {
        add(What.FEHDE_VORBEI);
        counts.merge(What.FEHDE_TAGE, days, Integer::sum);
    }
}
