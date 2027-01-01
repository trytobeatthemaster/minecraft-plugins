package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Was der Ort über eine Person weiß. Wesen, Laune und Freundschaften stehen in ihrem {@code Mind}. */
public final class Citizen {

    /** Ein Strich vom Abend. */
    record Stroke(Lack lack, int weight, int day) {
    }

    private UUID id;
    /** Seit wann im Ort */
    int since;
    Job job;
    /** Nummer des Gebäudes, 0 wenn keines */
    int workplace;
    int home;
    double skill;
    /** Schichten, die das Werkzeug noch hält */
    int tool;
    int packed;
    int packedSince = -1;
    int sickUntil = -1;
    int refusedOn = -99;
    /** Hat zuletzt einen Antrag gestellt */
    int spokeOn = -99;
    /** Stand zuletzt als Gegner am Aushang */
    int objectedOn = -99;
    /** So oft kam heraus, wofür er stimmte */
    int won;
    int blamedOn = -99;
    int comfortedOn = -99;
    /** War beim letzten Hinsehen noch ein Kind */
    boolean child;
    List<Stroke> strokes = new ArrayList<>();
    Vote lastVote;

    @SuppressWarnings("unused")
    private Citizen() {
    }

    Citizen(UUID id, int since) {
        this.id = id;
        this.since = since;
    }

    public UUID id() {
        return id;
    }

    /** null, wenn er keine feste Aufgabe hat. */
    public Job job() {
        return job;
    }

    public double skill() {
        return skill;
    }

    public int packed() {
        return packed;
    }

    /** Mit Grund, null wenn er noch nie abgestimmt hat. */
    public Vote lastVote() {
        return lastVote;
    }

    public int since() {
        return since;
    }

    public int won() {
        return won;
    }

    public int home() {
        return home;
    }

    /** An so vielen der letzten Tage hat ihn das am meisten gestört. */
    int suffered(Lack lack) {
        return (int) strokes.stream().filter(stroke -> stroke.lack() == lack).count();
    }

    void mark(Lack lack, int weight, int day) {
        strokes.add(new Stroke(lack, weight, day));
    }

    void forget(long day) {
        strokes.removeIf(stroke -> stroke.day() <= day - Numbers.REMEMBERED_DAYS);
    }
}
