package io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe;

/** Ablauf eines Ereignisses. Wird einmal je Sekunde mit der aktuellen Lage gefüttert. */
public final class GroupRun {

    public enum Result {
        SUCCESS, FAILURE,
        /** Niemand hat die Herausforderung angenommen */
        DECLINED,
        /** Alle Spieler sind gegangen, oder das Ereignis wurde beendet */
        ABANDONED
    }

    /**
     * Lage vor Ort.
     *
     * @param players  lebende Spieler in der Nähe
     * @param foes     lebende Gegner
     * @param lost     alle Güter sind weg, zum Beispiel die Geschenke
     * @param answered ein Spieler hat geantwortet
     * @param blocked  etwas stört, die Zeit steht still
     */
    public record Situation(int players, int foes, boolean lost, boolean answered, boolean blocked) {
    }

    /** So lange warten, bis frisch erschienene Gegner sicher mitgezählt sind. */
    private static final int DEFEAT_DELAY = 2;

    private final GroupPlan plan;
    private Phase phase;
    private int seconds;
    private int lonely;
    private int foesAtStart;
    private Result result;

    public GroupRun(GroupPlan plan) {
        this.plan = plan;
        this.phase = plan.phases().getFirst();
    }

    /** Beginnt mitten im Plan, wenn das Vorspiel schon woanders erzählt wurde. */
    public GroupRun(GroupPlan plan, String phase) {
        this.plan = plan;
        this.phase = plan.phase(phase);
    }

    /** Rückt eine Sekunde vor. true, wenn gerade eine andere Phase begonnen hat oder alles vorbei ist. */
    public boolean tick(Situation now) {
        if (result != null) {
            return false;
        }
        lonely = now.players() > 0 ? 0 : lonely + 1;
        if (lonely >= plan.abandonSeconds()) {
            result = Result.ABANDONED;
            return true;
        }
        if (now.blocked()) {
            return false;
        }
        seconds++;
        foesAtStart = Math.max(foesAtStart, now.foes());
        if (now.lost() && phase.onLost() != null) {
            enter(plan.phase(phase.onLost()));
            return true;
        }
        boolean reached = switch (phase.goal()) {
            case TIME -> false;
            case DEFEAT -> seconds > DEFEAT_DELAY && now.foes() == 0;
            case ANSWER -> now.answered();
        };
        if (reached) {
            advance(null);
            return true;
        }
        if (seconds >= phase.seconds()) {
            advance(phase.onTimeout());
            return true;
        }
        return false;
    }

    /** Beendet die Phase sofort, für Admins. */
    public void skip() {
        if (result == null) {
            advance(null);
        }
    }

    private void advance(String target) {
        if (target != null) {
            enter(plan.phase(target));
        } else if (phase.end() != null) {
            result = phase.end();
        } else {
            Phase next = plan.after(phase);
            if (next == null) {
                result = Result.SUCCESS;
            } else {
                enter(next);
            }
        }
    }

    private void enter(Phase next) {
        phase = next;
        seconds = 0;
        foesAtStart = 0;
    }

    public void abandon() {
        if (result == null) {
            result = Result.ABANDONED;
        }
    }

    public Phase phase() {
        return phase;
    }

    public int seconds() {
        return seconds;
    }

    public int secondsLeft() {
        return Math.max(0, phase.seconds() - seconds);
    }

    /** Ausgang, null solange das Ereignis läuft. */
    public Result result() {
        return result;
    }

    /** Füllstand der Boss-Leiste zwischen 0 und 1: übrige Gegner oder übrige Zeit. */
    public float fill(int foes) {
        double value = phase.goal() == Phase.Goal.DEFEAT
            ? foesAtStart == 0 ? 1 : (double) foes / foesAtStart
            : (double) secondsLeft() / phase.seconds();
        return (float) Math.clamp(value, 0, 1);
    }
}
