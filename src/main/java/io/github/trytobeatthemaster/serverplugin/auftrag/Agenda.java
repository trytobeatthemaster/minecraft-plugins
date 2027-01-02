package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** Auftragsbuch einer Figur. Es läuft höchstens ein Auftrag, der wichtigere verdrängt den anderen. */
public final class Agenda {

    private final String figure;
    private final Body body;
    private Run run;

    public Agenda(String figure, Body body) {
        this.figure = figure;
        this.body = body;
    }

    public Refusal check(Assignment assignment, Set<Skill> skills) {
        List<Skill> missing = assignment.steps().stream().map(step -> step.action().skill())
            .filter(skill -> skill != Skill.MARK && !skills.contains(skill)).distinct().toList();
        if (!missing.isEmpty()) {
            return new Refusal(Reason.UNABLE, "kann nicht: " + words(missing) + ". Möglich sind: " + words(skills));
        }
        Assignment running = current();
        if (running != null) {
            int order = assignment.rank().compareTo(running.rank());
            if (order < 0 || order == 0 && !assignment.by().equals(running.by())) {
                return new Refusal(Reason.BUSY);
            }
        }
        return null;
    }

    /** Siehe {@link Performer#accept}. Eigene Einwände der Figur vorher prüfen. */
    public Refusal accept(Assignment assignment, Set<Skill> skills, Crew crew, Consumer<Report> reports) {
        Refusal refusal = check(assignment, skills);
        if (refusal != null) {
            return refusal;
        }
        if (current() != null) {
            close(Reason.REPLACED);
            if (current() != null) {
                // Der Verdrängte hat auf die Meldung hin sofort etwas Neues erteilt
                return new Refusal(Reason.BUSY);
            }
        }
        run = new Run(assignment, figure, body, crew, reports);
        return null;
    }

    private static String words(java.util.Collection<Skill> skills) {
        return skills.stream().sorted(Comparator.naturalOrder()).map(Skill::word).collect(Collectors.joining(", "));
    }

    /**
     * Mindestens einmal je Sekunde rufen, solange die Figur geladen ist.
     *
     * @param now  Millisekunden einer Uhr, die nie zurückgeht
     * @param hold was gerade Vorrang hat (Schlaf, Handel, Gefahr), sonst null. Der Auftrag wartet dann
     * @return true, wenn der Auftrag die Figur gerade steuert
     */
    public boolean tick(long now, Reason hold) {
        Run ticking = run;
        if (ticking == null) {
            return false;
        }
        ticking.tick(now, hold);
        return current() != null && hold == null;
    }

    /** Ein Spieler hat die Figur angesprochen. */
    public void addressed() {
        if (run != null) {
            run.addressed();
        }
    }

    public void cancel(String assignment, Reason reason) {
        if (current() != null && current().id().equals(assignment)) {
            close(reason);
        }
    }

    /** Beendet, was läuft: beim Tod, Entladen und Abschalten. */
    public void close(Reason reason) {
        if (run != null) {
            Run closing = run;
            run = null;
            closing.close(Report.Kind.FAILED, reason);
        }
    }

    /** null, wenn nichts läuft. */
    public Assignment current() {
        return run == null || run.closed() ? null : run.assignment();
    }
}
