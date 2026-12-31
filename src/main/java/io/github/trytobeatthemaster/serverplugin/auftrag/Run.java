package io.github.trytobeatthemaster.serverplugin.auftrag;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body.Act;
import io.github.trytobeatthemaster.serverplugin.auftrag.Body.Status;
import java.util.OptionalDouble;
import java.util.function.Consumer;

/** Ein laufender Auftrag einer Figur: führt durch die Schritte, achtet auf Zeit und Bedingungen und meldet. */
final class Run {

    /** Hängt der Server länger, zählt nur so viel. Sonst liefe nach einem Ruckler alles auf einmal ab. */
    private static final long LONGEST_TICK = 1000;
    /** Wer eine Figur anspricht, während sie noch winkt, soll danach nicht noch einmal klicken müssen */
    private static final long ADDRESSED_GRACE = 5000;

    private final Assignment assignment;
    private final String figure;
    private final Body body;
    private final Crew crew;
    private final Consumer<Report> reports;
    private final Condition.View view = new View();
    private int index;
    private long last = -1;
    private long left;
    private long stepLeft;
    private Act act;
    private Action playing;
    /** Die Handlung ist fertig, der Schritt wartet noch auf seine Bedingung. */
    private boolean settled;
    private boolean addressed;
    /** Wie lange das im laufenden Auftrag her ist */
    private long sinceAddressed;
    private boolean addressUsed;
    private Reason hold;
    private boolean closed;

    Run(Assignment assignment, String figure, Body body, Crew crew, Consumer<Report> reports) {
        this.assignment = assignment;
        this.figure = figure;
        this.body = body;
        this.crew = crew;
        this.reports = reports;
        left = assignment.seconds() * 1000L;
        prepare();
    }

    Assignment assignment() {
        return assignment;
    }

    boolean closed() {
        return closed;
    }

    void addressed() {
        addressed = true;
        sinceAddressed = 0;
        addressUsed = false;
    }

    void tick(long now, Reason hold) {
        if (closed) {
            return;
        }
        long passed = last < 0 ? 0 : Math.clamp(now - last, 0, LONGEST_TICK);
        last = now;
        if (hold != Reason.WORLD_PAUSED) {
            left -= passed;
        }
        try {
            if (left <= 0) {
                close(Report.Kind.FAILED, Reason.TIME_UP);
            } else if (hold != null) {
                pause(hold);
            } else {
                if (this.hold != null) {
                    this.hold = null;
                    report(Report.Kind.RESUMED, null, "");
                }
                stepLeft -= passed;
                sinceAddressed += passed;
                while (!closed && advance()) {
                    // Fertige Schritte kosten keinen Takt
                }
            }
        } catch (RuntimeException e) {
            close(Report.Kind.FAILED, Reason.BROKEN);
            throw e;
        }
    }

    private void pause(Reason why) {
        if (hold == null) {
            hold = why;
            stopAct();
            report(Report.Kind.PAUSED, why, "");
        }
    }

    /** true, wenn der nächste Schritt gleich beginnen kann. */
    private boolean advance() {
        Step step = assignment.steps().get(index);
        // Wer sich versteckt, steht am Anfang noch daneben. "bis nah spieler 3" heißt: bis er gefunden wird
        boolean counts = settled || !(step.action() instanceof Action.Hide);
        if (counts && step.until() != null && step.until().holds(view)) {
            return next();
        }
        if (step.action() instanceof Action.Mark(String name)) {
            if (!settled) {
                settled = true;
                crew.mark(assignment.role(), name);
                report(Report.Kind.MARK, null, name);
                return !closed;
            }
        } else {
            Status status = play(step);
            if (closed) {
                return false;
            }
            if (status.problem() != null) {
                return miss(step, status.problem());
            }
            settled |= status.finished();
        }
        if (settled && step.until() == null) {
            return next();
        }
        if (stepLeft <= 0) {
            return step.until() == null && step.action().skill().endless() ? next() : miss(step, Reason.TIME_UP);
        }
        return false;
    }

    private Status play(Step step) {
        boolean[] missing = {false};
        // Bis die Bedingung stimmt, bleibt die Figur nach getaner Arbeit stehen
        Action wanted = settled ? new Action.Stay() : step.action().with(target -> {
            Target found = crew.resolve(target);
            missing[0] |= found == null;
            return found;
        });
        if (missing[0]) {
            return Status.failed(Reason.TARGET_GONE);
        }
        // Rückt in der Gruppe jemand nach, ist das Ziel ein anderes
        if (act == null || !wanted.equals(playing)) {
            stopAct();
            playing = wanted;
            act = body.begin(wanted, assignment);
        }
        return act.tick();
    }

    private boolean miss(Step step, Reason why) {
        if (step.otherwise() == Step.Otherwise.GIVE_UP) {
            close(Report.Kind.FAILED, why);
            return false;
        }
        report(Report.Kind.STEP_FAILED, why, "");
        return !closed && move();
    }

    private boolean next() {
        stopAct();
        report(Report.Kind.STEP_DONE, null, "");
        return !closed && move();
    }

    private boolean move() {
        stopAct();
        if (index + 1 == assignment.steps().size()) {
            close(Report.Kind.DONE, null);
            return false;
        }
        index++;
        prepare();
        return true;
    }

    private void prepare() {
        stepLeft = assignment.steps().get(index).seconds() * 1000L;
        settled = false;
        addressed &= !addressUsed && sinceAddressed <= ADDRESSED_GRACE;
    }

    private void stopAct() {
        if (act != null) {
            Act stopping = act;
            act = null;
            playing = null;
            stopping.stop();
        }
    }

    void close(Report.Kind kind, Reason why) {
        if (closed) {
            return;
        }
        closed = true;
        try {
            stopAct();
        } finally {
            report(kind, why, "");
        }
    }

    private void report(Report.Kind kind, Reason why, String text) {
        reports.accept(new Report(assignment.id(), figure, assignment.role(), kind, index + 1, why, text));
    }

    private final class View implements Condition.View {
        @Override
        public OptionalDouble distance(Target from, Target to) {
            Target start = crew.resolve(from);
            Target end = crew.resolve(to);
            return start == null || end == null ? OptionalDouble.empty() : body.distance(start, end);
        }

        @Override
        public boolean addressed() {
            addressUsed |= addressed;
            return addressed;
        }

        @Override
        public double health() {
            return body.health();
        }

        @Override
        public long dayTime() {
            return body.dayTime();
        }

        @Override
        public boolean marked(String name) {
            return crew.marked(name);
        }

        @Override
        public boolean everyone(String name) {
            return crew.everyone(name);
        }
    }
}
