package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.List;

/** Ortschronik. */
public final class Annals {

    /**
     * @param id    für Anstöße, die den Wortlaut verbessern
     * @param frame benutzte Vorlage, damit sie sich nicht abnutzt
     * @param reworded der Wortlaut kam über einen Anstoß
     */
    public record Entry(int id, int day, String kind, String frame, String text, boolean reworded) {
    }

    static final int LIMIT = 60;
    static final int PER_EVENING = 3;
    /** So viele Einträge lang wird derselbe Satz nicht wiederholt */
    static final int FRESH = 40;

    private List<Entry> entries = new ArrayList<>();
    private int next = 1;

    /** false, wenn der Abend schon voll ist. Wichtiges kommt immer hinein. */
    boolean write(int day, String kind, String frame, String text, boolean important) {
        if (!important && today(day) >= PER_EVENING) {
            return false;
        }
        entries.add(new Entry(next++, day, kind, frame, text, false));
        if (entries.size() > LIMIT) {
            entries.removeFirst();
        }
        return true;
    }

    long today(int day) {
        return entries.stream().filter(entry -> entry.day() / Numbers.EVENING == day / Numbers.EVENING).count();
    }

    boolean fresh(String frame) {
        return entries.stream().skip(Math.max(0, entries.size() - FRESH)).noneMatch(entry -> entry.frame().equals(frame));
    }

    /** false, wenn es diesen Eintrag nicht mehr gibt. */
    boolean reword(int id, String text) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).id() == id) {
                Entry old = entries.get(i);
                entries.set(i, new Entry(id, old.day(), old.kind(), old.frame(), text, true));
                return true;
            }
        }
        return false;
    }

    /** So viele Einträge gab es insgesamt. */
    int next() {
        return next - 1;
    }

    int lastDay() {
        return entries.isEmpty() ? 0 : entries.getLast().day();
    }

    public List<Entry> all() {
        return List.copyOf(entries);
    }
}
