package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Wählt Fäden aus und führt den offenen zu Ende. Je Ort ist höchstens einer offen. */
final class Strands {

    static final List<Strand> ALL = Stream.of(Setbacks.ALL, Frictions.ALL, Wonders.ALL).flatMap(List::stream).toList();

    private static final int[] CHANCES = {55, 30, 15};
    private static final double GOOD_LUCK = 0.35;
    private static final double BAD_LUCK = 0.1;
    private static final int ECHO = 20;
    private static final int SEASONAL = 15;
    private static final int REPEATED = 40;
    private static final int FORGOTTEN = 108;
    private static final int[] LASTS = {3, 6};

    private final Today today;
    private final Settlement place;

    Strands(Today today) {
        this.today = today;
        place = today.place;
    }

    static Optional<Strand> find(String id) {
        return ALL.stream().filter(strand -> strand.id().equals(id)).findFirst();
    }

    void run() {
        if (place.tale != null) {
            if (today.day >= place.tale.due) {
                end();
            }
            return;
        }
        int waited = today.day - place.lastTale;
        if (!today.open || waited < Numbers.STRAND_EVERY || resting()
            || waited < Numbers.STRAND_AT_LATEST && !today.luck.chance("faden", 1 / 6.0)) {
            return;
        }
        pick().ifPresent(strand -> begin(strand, false));
    }

    private boolean resting() {
        return !today.visited && place.unseen >= 2;
    }

    /** Leer heißt erlaubt, sonst der Grund dagegen. */
    String forbidden(Strand strand) {
        if (place.tale != null) {
            return "In " + place.name() + " läuft schon etwas: " + place.tale.strand;
        }
        if (today.day - place.lastTale < Numbers.STRAND_EVERY) {
            return "In " + place.name() + " war gerade erst etwas, frühestens wieder in "
                + (Numbers.STRAND_EVERY - today.day + place.lastTale) + " Dorftagen";
        }
        if (today.day - place.told.getOrDefault(strand.id(), -99) < Numbers.SAME_STRAND_HERE) {
            return "Das gab es in " + place.name() + " vor Kurzem schon";
        }
        if (today.day - today.realm.state().told.getOrDefault(strand.id(), -99) < Numbers.SAME_STRAND_WORLD) {
            return "Das ist anderswo gerade erst passiert";
        }
        if (strand.setback() && (today.day - place.lastSetback < Numbers.SETBACK_HERE
            || today.day - today.realm.state().lastSetback < Numbers.SETBACK_WORLD || place.foodDays() < 3)) {
            return "Für einen Rückschlag ist es zu früh, oder der Ort hat zu wenig Vorrat";
        }
        return today.adults().size() >= 3 && strand.possible(today) ? "" : "Die Voraussetzungen fehlen gerade";
    }

    private record Scored(Strand strand, double points) {
    }

    private Optional<Strand> pick() {
        List<Scored> scored = new ArrayList<>();
        for (Strand strand : ALL) {
            if (forbidden(strand).isEmpty()) {
                int ago = today.day - place.told.getOrDefault(strand.id(), -999);
                double points = 30 * today.luck.roll("faden" + strand.id()) + (strand.echoes(today) ? ECHO : 0)
                    + (strand.seasonal() ? SEASONAL : 0)
                    - Math.max(0, REPEATED * (1 - ago / (double) FORGOTTEN));
                scored.add(new Scored(strand, points));
            }
        }
        scored.sort(Comparator.comparingDouble(Scored::points).reversed());
        double roll = 100 * today.luck.roll("fadenwahl");
        for (int i = 0; i < Math.min(CHANCES.length, scored.size()); i++) {
            roll -= CHANCES[i];
            if (roll < 0) {
                return Optional.of(scored.get(i).strand());
            }
        }
        return scored.stream().findFirst().map(Scored::strand);
    }

    boolean begin(Strand strand, boolean nudged) {
        Tale tale = new Tale();
        tale.strand = strand.id();
        tale.began = today.day;
        tale.due = today.day + today.luck.number("dauer", LASTS[0], LASTS[1]);
        tale.nudged = nudged;
        if (!strand.cast(today, tale)) {
            return false;
        }
        if (strand.echoes(today)) {
            today.realm.counters().add(Counters.What.FADEN_KETTE);
        }
        place.tale = tale;
        place.lastTale = today.day;
        place.told.put(strand.id(), today.day);
        place.toldTimes.merge(strand.id(), 1, Integer::sum);
        today.realm.state().told.put(strand.id(), today.day);
        if (strand.setback()) {
            place.lastSetback = today.day;
            today.realm.state().lastSetback = today.day;
        }
        introduce(tale);
        String sign = today.narrator.sayInTurn("zeichen." + strand.id(), place.toldTimes.get(strand.id()));
        today.changes.add(new Change.Began(place.id(), strand.id(), sign));
        if (strand.motives().size() == 2) {
            Question question = new Question(question(place, tale), place.id(),
                strand.motives().stream().map(motive -> new Option(motive, motive)).toList(), tale.motive, tale.due - 1,
                today.narrator.facts());
            today.realm.ask(question, today.nudges);
        }
        return true;
    }

    private static String question(Settlement place, Tale tale) {
        return place.id() + ":" + tale.began + ":" + tale.strand;
    }

    private void introduce(Tale tale) {
        today.narrator.about(tale.one, tale.other);
        place.building(tale.building).ifPresent(building -> today.narrator.with("haus", today.realm.noun(building)));
        if (!tale.neighbor.isEmpty()) {
            today.narrator.with("ziel", today.realm.find(tale.neighbor).name());
        }
        today.narrator.with("mal", Patterns.number(place.toldTimes.getOrDefault(tale.strand, 1)));
    }

    private void end() {
        Tale tale = place.tale;
        place.tale = null;
        Strand strand = find(tale.strand).orElse(null);
        // Fehlt inzwischen jemand aus der Besetzung, springt der Nächste ein
        if (strand == null || today.adults().size() < 3 || !recast(strand, tale)) {
            return;
        }
        String answer = today.realm.answer(question(place, tale));
        if (answer != null && strand.motives().contains(answer)) {
            tale.motive = answer;
        }
        introduce(tale);
        Strand.Grade grade = strand.setback() ? grade(strand, tale) : Strand.Grade.ABGEWEHRT;
        String outcome = strand.end(today, tale, grade);
        if (strand.setback()) {
            today.realm.counters().add(switch (grade) {
                case ABGEWEHRT -> Counters.What.ABGEWEHRT;
                case GLIMPFLICH -> Counters.What.GLIMPFLICH;
                case TEUER -> Counters.What.TEUER;
            });
            if (grade != Strand.Grade.ABGEWEHRT) {
                new Patterns(today).irony(tale, strand.remedies());
            }
        }
        today.changes.add(new Change.Ended(place.id(), tale.strand, outcome));
    }

    private boolean recast(Strand strand, Tale tale) {
        boolean complete = today.person(tale.one) != null && (tale.other == null || today.person(tale.other) != null)
            && (tale.building == 0 || place.building(tale.building).isPresent());
        return complete || strand.possible(today) && strand.cast(today, tale);
    }

    private Strand.Grade grade(Strand strand, Tale tale) {
        int guards = (int) strand.guards(today).stream().filter(guard -> guard).count() + tale.averted;
        // Wer das schon einmal erlebt hat, ist beim nächsten Mal vorbereitet
        guards += guards < 2 && place.toldTimes.getOrDefault(tale.strand, 1) > 1 ? 1 : 0;
        guards += today.luck.chance("glück", GOOD_LUCK) ? 1 : 0;
        guards -= today.luck.chance("pech", BAD_LUCK) ? 1 : 0;
        return guards >= 3 ? Strand.Grade.ABGEWEHRT : guards == 2 ? Strand.Grade.GLIMPFLICH : Strand.Grade.TEUER;
    }
}
