package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.List;
import java.util.Locale;

/**
 * Ein Vorhaben aus dem Stadtentwurf. Es legt dem Rat einen Grund und einen Ort auf den Tisch, mehr nicht: Lager, Kosten und
 * Abstimmung bleiben, wie sie sind.
 *
 * @param phase  die Stufe, zu der es gehört: 0 steht am Anfang schon da, 1 macht aus dem Weiler ein Dorf und so weiter
 * @param work   Bau aus dem Katalog. Unbekanntes ruht
 * @param count  so viele davon
 * @param raises Vorhaben, dessen Haus hergerichtet oder ausgebaut wird, leer bei einem Neubau
 * @param where  Straße, Platz oder Geländeteil: bester Ort, danach Ausweichort
 * @param after  Kennungen, die vorher fertig sein sollen
 * @param weight wie wichtig es für den Ort ist
 * @param why    ein Satz für den Aushang
 */
public record Intent(String id, int phase, String work, int count, String raises, List<String> where, List<String> after,
                     Weight weight, When when, String why) {

    public enum Weight { KERN, GUT, KUER }

    /** Bedarf heißt: nur, wenn ein Strich dafür spricht. Nachbar: erst, wenn es andere Orte gibt. */
    public enum When {
        IMMER, BEDARF, NACHBAR;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public Intent {
        where = List.copyOf(where);
        after = List.copyOf(after);
    }

    boolean raising() {
        return !raises.isEmpty();
    }

    boolean sameWork(Intent other) {
        return work.equals(other.work) && raises.equals(other.raises);
    }
}
