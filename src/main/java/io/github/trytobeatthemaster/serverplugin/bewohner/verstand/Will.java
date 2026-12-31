package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Was ein Bewohner gerade vorhat, und die Regeln dazu: nicht zappeln, nicht hängen bleiben, Vanilla genug Zeit lassen.
 * Alle Zeiten in Server-Ticks. Übersteht keinen Neustart, danach entscheidet er einfach neu.
 */
public final class Will {

    /** So oft wird überlegt, ob es etwas Besseres gibt. */
    static final int THINK_TICKS = 10 * 20;
    static final int MIN_TICKS = 6 * 20;
    private static final double SWITCH_MARGIN = 20;
    /** Anteil der Zeit, den wir höchstens nehmen, bei der Arbeit und sonst */
    private static final double WORK_SHARE = 0.15;
    private static final double FREE_SHARE = 0.5;
    /** Kinder, Tagträumer und alle ohne Beruf haben für Vanilla weniger zu tun */
    private static final double IDLE_SHARE = 0.7;
    /** Am Stück, damit Vermehrung, Berufssuche und Aufsammeln funktionieren */
    static final int LONG_BREAK = 40 * 20;
    /** Kurz durchatmen, sonst wirkt er gehetzt, wenn ihn mehrere nacheinander grüßen */
    private static final int BREATH = 15 * 20;
    private static final int BREAK_EVERY = 3 * 60 * 20 - LONG_BREAK;
    private static final int RESUME_WITHIN = 60 * 20;
    private static final int BLOCKED_TICKS = 10 * 60 * 20;
    private static final int FAILURES = 3;
    private static final int FAILURE_WINDOW = 20 * 60 * 20;
    private static final int DOUBT_TICKS = 5 * 60 * 20;
    private static final int DIARY = 20;

    public enum End {
        DONE,
        /** Ziel nicht erreicht */
        FAILED,
        /** Zu einem Treffen kam niemand */
        LONELY,
        /** Etwas Wichtigeres kam dazwischen, danach macht er weiter */
        INTERRUPTED
    }

    private Choice current;
    private long since;
    private Choice paused;
    private long pausedAt;
    private long nextThought;
    private long restUntil;
    /** Bei der Arbeit gilt das hier, mit eigener Rechnung, sonst zählte sie nach jeder Pause neu */
    private long workRestUntil;
    private long breakUntil;
    private long lastBreak;
    private boolean doubtful;
    private String why = "hat noch nicht überlegt";
    private final Map<Point, Long> blocked = new HashMap<>();
    private final Deque<Long> failures = new ArrayDeque<>();
    private final Map<Deed, Long> lastDone = new HashMap<>();
    private final Deque<String> diary = new ArrayDeque<>();

    // ------------------------------------------------------------ Entscheiden

    public boolean due(long now) {
        return now >= nextThought;
    }

    /** Überlegt früher als geplant, etwa weil ihn jemand ruft. */
    public void nudge(long at) {
        nextThought = Math.min(nextThought, at);
    }

    /**
     * Überlegt neu. Ein Ergebnis heißt: ab jetzt das, was vorher lief, hört auf. Leer heißt: weiter wie bisher.
     */
    public Optional<Choice> think(Mind mind, Situation now, Village village) {
        long tick = now.now();
        nextThought = tick + THINK_TICKS - 40 + (long) (80 * Dice.roll(mind.id(), "takt", tick));
        if (current == null && paused != null) {
            Choice old = paused;
            paused = null;
            if (tick - pausedAt < RESUME_WITHIN && old.deed().fits(now.section()) && old.deed().possible(mind, now)
                && allows(old.deed(), now, false)) {
                return Optional.of(begin(old, tick));
            }
        }
        Choice best = Decider.best(mind, now, village, this);
        if (best == null || best.score() < Decider.threshold(mind) && !best.deed().priority().above(Priority.TREFFEN)) {
            if (current == null) {
                why = best == null ? "nichts passt gerade" + (tick < rest(now.working()) ? ", Vanilla ist dran" : "")
                    : "nichts lohnt sich, am ehesten " + best.deed().id() + " mit " + Math.round(best.score()) + " Punkten";
            }
            return Optional.empty();
        }
        if (current != null) {
            if (!worthSwitching(best, tick)) {
                return Optional.empty();
            }
            settle(mind, tick, now.working());
        }
        return Optional.of(begin(village.enter(best, mind.id(), tick), tick));
    }

    private boolean worthSwitching(Choice best, long now) {
        if (best.deed() == current.deed()) {
            return false;
        }
        if (best.deed().priority().above(current.deed().priority())) {
            return true;
        }
        return best.deed().priority() == current.deed().priority() && now - since >= MIN_TICKS
            && best.score() >= current.score() + SWITCH_MARGIN;
    }

    private Choice begin(Choice choice, long now) {
        current = choice;
        since = now;
        why = choice.why();
        return choice;
    }

    /** joining: Es ist eine Einladung, keine eigene Idee. */
    boolean allows(Deed deed, Situation now, boolean joining) {
        if (deed.besides() || deed.priority().above(Priority.TREFFEN)) {
            return true;
        }
        if (now.now() < breakUntil || now.soldOut()) {
            return false;
        }
        return now.now() >= rest(now.working()) || joining && !now.working();
    }

    private long rest(boolean working) {
        return working ? workRestUntil : restUntil;
    }

    /** Würde sich jetzt auf eine Verabredung einlassen. */
    public boolean sociable(long now, boolean working) {
        boolean idle = current == null || current.deed().besides()
            || current.deed().priority() == Priority.ALLTAG && now - since >= MIN_TICKS;
        return idle && now >= breakUntil && (!working || now >= workRestUntil);
    }

    // ----------------------------------------------------------------- Beenden

    public void end(End how, Mind mind, long now, boolean working) {
        if (current == null) {
            return;
        }
        Choice old = current;
        settle(mind, now, working);
        nextThought = Math.min(nextThought, now + 20);
        switch (how) {
            case DONE -> mind.enjoyed(old.deed());
            case FAILED -> {
                blocked.put(old.place(), now + BLOCKED_TICKS);
                failures.removeIf(time -> now - time > FAILURE_WINDOW);
                failures.add(now);
                if (failures.size() >= FAILURES) {
                    failures.clear();
                    doubtful = true;
                    restUntil = workRestUntil = breakUntil = lastBreak = now + DOUBT_TICKS;
                }
            }
            case INTERRUPTED -> {
                if (!old.deed().shared()) {
                    paused = old;
                    pausedAt = now;
                }
            }
            case LONELY -> { }
        }
    }

    /** Rechnet ab, wie viel Zeit danach Vanilla gehört. */
    private void settle(Mind mind, long now, boolean working) {
        Choice old = current;
        current = null;
        if (old.gathering() != null) {
            old.gathering().leave(mind.id());
        }
        lastDone.put(old.deed(), now);
        diary.addLast(old.deed().id());
        if (diary.size() > DIARY) {
            diary.removeFirst();
        }
        blocked.values().removeIf(until -> until <= now);
        if (old.deed().besides()) {
            return;
        }
        long took = now - since;
        breakUntil = Math.max(breakUntil, now + BREATH);
        restUntil = Math.max(restUntil, now) + owed(took, mind.idler() ? IDLE_SHARE : FREE_SHARE);
        if (working) {
            workRestUntil = Math.max(workRestUntil, now) + owed(took, WORK_SHARE);
        }
        if (rest(working) - now >= LONG_BREAK || now - lastBreak > BREAK_EVERY) {
            breakUntil = lastBreak = now + LONG_BREAK;
        }
    }

    private static long owed(long took, double share) {
        return (long) (took * (1 - share) / share);
    }

    // ------------------------------------------------------------------- Lesen

    /** null in der Vanilla-Zeit. */
    public Choice current() {
        return current;
    }

    /** Dauert viel länger, als es dürfte. */
    public boolean overdue(long now) {
        return current != null && now - since > current.deed().limit();
    }

    public long since() {
        return since;
    }

    /** Begründung für den Admin. */
    public String why() {
        return why;
    }

    public List<String> diary() {
        return List.copyOf(diary);
    }

    /** Dreimal hintereinander gescheitert: Vielleicht ist er doch eingesperrt. Meldet es genau einmal. */
    public boolean takeDoubt() {
        boolean result = doubtful;
        doubtful = false;
        return result;
    }

    /** Dort kam er neulich nicht hin. */
    public boolean blocked(Point place, long now) {
        return blocked.getOrDefault(place, Long.MIN_VALUE) > now;
    }

    long lastDone(Deed deed) {
        return lastDone.getOrDefault(deed, Long.MIN_VALUE / 4);
    }
}
