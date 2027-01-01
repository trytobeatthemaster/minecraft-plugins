package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/** Stellt am Vorabend die Tagesordnung auf: Aus den Strichen werden höchstens zwei Anträge mit abgesteckten Plätzen. */
final class Agenda {

    private static final int LONGEST = 2;
    private static final int WISH = 3;
    private static final int LONG_SILENT = 60;
    private static final double OWN_IDEAS = 1 / 3.0;

    private final Today today;
    private final Settlement place;
    private final Options options;

    Agenda(Today today) {
        this.today = today;
        place = today.place;
        options = new Options(today);
    }

    /** false, wenn heute nichts ansteht. */
    boolean post() {
        List<Motion> motions = regular();
        if (motions.isEmpty()) {
            return false;
        }
        // Jeder dritte Bau gehört dem Ort: Was er zum Wachsen braucht, schiebt kein Anstoß beiseite
        boolean own = ambitious() && motions.getFirst().lack() == null;
        suggested().filter(motion -> !own).ifPresent(motion -> {
            place.wanted = null;
            if (motion.ordered()) {
                motions.clear();
            } else if (motions.size() == LONGEST || !motions.getLast().urgent()) {
                // Ein Antrag mehr wäre eine Gelegenheit mehr, etwas anzunehmen
                motions.removeLast();
            }
            if (motions.stream().noneMatch(other -> other.work().equals(motion.work()))) {
                motions.add(motion);
            }
        });
        place.wishes.clear();
        place.agenda = motions;
        place.agendaDay = today.day;
        today.changes.add(new Change.Posted(place.id(), motions.stream().map(Motion::work).toList(),
            motions.stream().flatMap(motion -> Stream.of(motion.plot(), motion.other()))
                .filter(Objects::nonNull).toList()));
        Questions.ask(today, motions);
        return true;
    }

    /** Was der Ort von sich aus berät. Steht nichts an, wartet auch der Anstoß: Er ändert, was gebaut wird, nie wie oft. */
    private List<Motion> regular() {
        List<Motion> motions = new ArrayList<>();
        if (today.overdue()) {
            motion(options.planned(Options.Pick::fresh).or(() -> options.freeChoice(Options.Pick::fresh)), null, 0, false, "").ifPresent(motions::add);
        } else if (ambitious()) {
            motion(options.planned(pick -> true).or(options::pride), null, 0, false, "").ifPresent(motions::add);
        }
        fromStrokes(motions);
        if (motions.isEmpty() && (today.hurries()
            || today.day - place.lastFinished >= place.patience(Numbers.FREE_CHOICE_AFTER + 2 * place.rank.ordinal()))) {
            motion(wish(), null, 0, false, "").ifPresent(motions::add);
        }
        if (today.hurries() && motions.size() == 1 && today.small(motions.getFirst().work())) {
            motion(options.planned(pick -> pick.work().land()), null, 0, false, "").ifPresent(motions::add);
        }
        return motions;
    }

    /** Zuerst, was der Stadtentwurf vorsieht. Jedes dritte Mal hat der Ort einen eigenen Einfall. */
    private Optional<Options.Pick> wish() {
        return today.luck.chance("eigensinn", OWN_IDEAS) ? options.freeChoice() : options.planned(pick -> true).or(options::freeChoice);
    }

    /** Käme dasselbe zu oft hintereinander, wartet der Vorschlag auf den nächsten Rat. */
    private Optional<Motion> suggested() {
        Settlement.Wanted wanted = place.wanted;
        return wanted == null ? Optional.empty()
            : motion(options.named(wanted.work()).filter(pick -> !options.repeats(pick)), null, 0, wanted.ordered(), wanted.why());
    }

    /** Wer groß genug ist, denkt bei jedem dritten Bau an morgen, auch wenn heute etwas zwickt. */
    private boolean ambitious() {
        return place.history.size() % 3 == 0 && (place.rank.atLeast(Rank.GROSSES_DORF)
            || place.rank == Rank.DORF && place.heads() >= 17 || today.hurries());
    }

    private void fromStrokes(List<Motion> motions) {
        for (Map.Entry<Lack, Double> entry : points().entrySet()) {
            if (motions.size() == LONGEST || entry.getValue() < Numbers.WORTH_A_MOTION) {
                break;
            }
            Lack lack = entry.getKey();
            motion(options.against(lack), lack, (int) Math.round(entry.getValue()), false, "")
                .filter(motion -> motions.stream().noneMatch(other -> other.work().equals(motion.work()))).ifPresent(motions::add);
        }
    }

    /** Punkte je Strich, höchste zuerst. */
    private Map<Lack, Double> points() {
        Map<Lack, Double> points = new EnumMap<>(Lack.class);
        for (Today.Person person : today.adults()) {
            for (Citizen.Stroke stroke : person.citizen().strokes) {
                points.merge(stroke.lack(), (double) stroke.weight(), Double::sum);
            }
        }
        place.wishes.values().forEach(lack -> points.computeIfPresent(lack, (key, sum) -> sum + WISH));
        if (place.weight != null && place.weight.until() >= today.day) {
            points.computeIfPresent(place.weight.lack(), (key, sum) -> sum * place.weight.factor());
        }
        Map<Lack, Double> sorted = new LinkedHashMap<>();
        points.entrySet().stream().sorted(Map.Entry.<Lack, Double>comparingByValue(Comparator.reverseOrder())
            .thenComparing(Map.Entry.comparingByKey())).forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
        return sorted;
    }

    private Optional<Motion> motion(Optional<Options.Pick> pick, Lack lack, int points, boolean ordered, String why) {
        if (pick.isEmpty() || today.adults().isEmpty()) {
            return Optional.empty();
        }
        Work work = pick.get().work();
        Intent intent = new Intents(today).fulfilledBy(pick.get()).orElse(null);
        List<Plot> plots = List.of();
        if (pick.get().target() == 0 && (work.land() || work.staked())) {
            plots = new Sites(today).best(work, intent);
            if (plots.isEmpty()) {
                return Optional.empty();
            }
        }
        return Optional.of(new Motion(work.id(), lack, lack == Lack.BAUSTOFF ? place.missed : null, pick.get().target(),
            pick.get().stage(), points, speaker(work, lack), plots.isEmpty() ? null : plots.getFirst(),
            plots.size() > 1 ? plots.get(1) : null, ordered, why.isBlank() && intent != null ? intent.why() : why,
            intent == null ? "" : intent.id()));
    }

    /** Wer am häufigsten darunter litt. Bei der Kür, wer lange nichts gesagt oder noch nie gewonnen hat, nur kein Geizhals. */
    private UUID speaker(Work work, Lack lack) {
        return today.best(person -> true, person -> lack != null ? person.citizen().suffered(lack) * 10
            + lack.suits(person.trait(lack.trait())) + today.roll(person, "wort")
            : today.roll(person, "wort" + work.id()) * 3 + Math.min(LONG_SILENT, today.day - person.citizen().spokeOn) / 20.0
                + (person.citizen().won() == 0 ? 3 : 0) - (Ballot.minds(person, work.craft()) != null ? 9 : 0)
                - (failed(person, work) ? 5 : 0)).id();
    }

    /** Wer damit schon einmal durchgefallen ist, lässt beim nächsten Anlauf jemand anderen reden. */
    private boolean failed(Today.Person person, Work work) {
        return place.refusals.stream()
            .anyMatch(refusal -> refusal.work().equals(work.id()) && person.id().equals(refusal.speaker()));
    }
}
