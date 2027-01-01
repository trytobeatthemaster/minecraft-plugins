package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/** Alle Stellschrauben an einer Stelle. Zeiten in Dorftagen, Mengen in Lasten. */
final class Numbers {

    static final int EVENING = 12;

    // Arbeit
    static final int TOOL_SHIFTS = 5;
    static final int CARED_TOOL_SHIFTS = 8;
    static final int MOST_TOOLS = 6;
    static final int JOB_CHANGE_EVERY = 3;
    /** Ab hier gilt ein Gut als reichlich, dann lässt man es gut sein */
    static final double PLENTY = 0.85;
    static final int HEATING_EVERY = 4;
    static final int UPKEEP_EVERY = 7;

    // Striche und Rat
    static final int REMEMBERED_DAYS = 5;
    static final int WORTH_A_MOTION = 4;
    static final int REST_DAYS = 2;
    /** Von einem Beschluss bis zur nächsten Tagesordnung vergehen im Schnitt so viele Tage, Absagen mitgerechnet */
    static final int USUAL_ROUND = 10;
    /** So lange ruht Abgelehntes nach dem ersten, zweiten und jedem weiteren Nein */
    static final int[] REFUSED_RESTS = {12, 36, 108};
    /** Wird so lange nichts fertig, sagen auch Zögerliche eher ja, nach der doppelten Zeit noch eher */
    static final int STANDSTILL = 14;
    static final int FREE_CHOICE_AFTER = 4;
    static final int WORLD_SITES = 3;
    static final int FOR = 2;
    static final int AGAINST = -1;
    static final int CITY_WALLS = 2;
    static final int LEAST_YES = 3;
    static final double NEIGHBOR = 14;
    /** So viel Holz wollen Sparsame über den Heizvorrat hinaus im Lager sehen */
    static final int SPARE_WOOD = 10;
    /** Ab so viel Metall liegt es nicht am Metall, wenn Werkzeug fehlt */
    static final int METAL_IN_STOCK = 6;
    /** Wer als Gegner am Aushang stand, überlässt es so lange lieber anderen */
    static final int OUTSPOKEN = 24;
    static final double CLOSE_CALL = 0.1;
    static final int OUTVOTED = -6;
    static final int SNUBBED = -14;
    /** Allein noch kein Grund für eine Fehde */
    static final int USED_TO_IT = -10;

    // Bau
    static final int LOADS_PER_DAY = 4;
    static final int GRUDGING_LOADS = 2;
    static final int HELPERS = 2;
    static final int GIVE_UP_AFTER = 18;
    static final int SCARCE_AFTER = 5;
    static final int FETCH_AFTER = 4;
    /** Kommt niemand vorbei, wird in dieser Zeit ein Vorhaben fertig, bis so viele auf Besuch warten */
    static final int UNSEEN_EVERY = 24;
    static final int MOST_UNSEEN = 4;

    // Menschen
    static final int FEUD_BELOW = -10;
    static final int MOST_FEUDS = 2;
    static final int GUEST_EVERY = 6;
    static final double GUEST_FOOD = 2.5;
    static final double GUEST_CHANCE = 0.3;
    static final int FEWEST_ADULTS = 5;
    static final int SMALL = 7;
    static final int PACKED = 5;
    /** Ein guter Tag allein räumt den Koffer nicht wieder aus */
    static final int UNPACKED = 4;
    static final int LEAVE_EVERY = 9;

    // Fäden
    static final int STRAND_EVERY = 6;
    static final int STRAND_AT_LATEST = 16;
    static final int SAME_STRAND_HERE = 48;
    static final int SAME_STRAND_WORLD = 12;
    static final int SETBACK_HERE = 12;
    static final int SETBACK_WORLD = 6;

    private Numbers() {
    }
}
