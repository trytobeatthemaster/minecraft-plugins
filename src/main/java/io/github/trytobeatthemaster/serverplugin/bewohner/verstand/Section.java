package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.Locale;

/** Abschnitt des Tages nach dem Tageslicht. */
public enum Section {
    MORGEN(0), VORMITTAG(2000), MITTAG(5500), NACHMITTAG(7000), ABEND(9000),
    /** Ab hier geht es nur noch Richtung Bett */
    NACHT(11000);

    public static final int WORK_START = 2000;
    public static final int WORK_END = 9000;
    /** Ab hier schickt Vanilla alle ins Bett */
    static final int BEDTIME = 12_000;

    private final int from;

    Section(int from) {
        this.from = from;
    }

    public static Section at(int time) {
        Section result = MORGEN;
        for (Section section : values()) {
            if (time >= section.from) {
                result = section;
            }
        }
        return result;
    }

    /** Mittags ist Pause, sonst käme die Mittagsrunde nie zusammen. */
    public static boolean workTime(int time) {
        return time >= WORK_START && time < WORK_END && at(time) != MITTAG;
    }

    /** Draußen kommen Monster heraus, und wer ein Bett hat, liegt darin. */
    public static boolean dark(int time) {
        return time >= 12_500 && time < 23_000;
    }

    public String title() {
        return name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT);
    }
}
