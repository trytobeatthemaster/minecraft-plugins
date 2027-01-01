package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Der Rat an der Glocke. Einen Tag vorher hängt die Tagesordnung aus, dann wird abgestimmt. */
final class Council {

    /** Vom letzten Rat bis zum nächsten Aushang, nach einer Absage oder wenn neben dem Bau beraten wird */
    private static final int ROUND = 3;

    private final Today today;
    private final Settlement place;

    Council(Today today) {
        this.today = today;
        place = today.place;
    }

    void run() {
        if (busy() || !today.open || place.foodDays() < 1 || resting()) {
            return;
        }
        if (!place.agenda.isEmpty()) {
            hold();
        } else if (today.day >= place.nextCouncil && today.realm.sites() < Numbers.WORLD_SITES) {
            new Agenda(today).post();
        }
    }

    /** Laternen, Wege und Zierde macht der Startort nebenher, sie nehmen keinem Haus den Bautrupp weg. */
    private boolean busy() {
        List<Project> begun = place.underway();
        return today.hurries() ? begun.size() > Growth.BEGUN || begun.stream().filter(project -> !today.small(project.work())).count()
            >= Growth.BEGUN : !begun.isEmpty();
    }

    /** Wer nach langer Zeit wiederkommt, soll den Ort noch erkennen. */
    private boolean resting() {
        return !today.visited && place.unseen >= Numbers.MOST_UNSEEN;
    }

    private void hold() {
        List<Motion> agenda = Questions.settle(today, place.agenda);
        place.agenda = new ArrayList<>();
        if (place.pegsPulled) {
            agenda = agenda.stream().map(Motion::swapped).toList();
            place.pegsPulled = false;
        }
        boolean begun = false;
        for (Motion motion : agenda) {
            if (begun && busy()) {
                break;
            }
            if (today.person(motion.speaker()) == null || motion.target() > 0 && place.building(motion.target()).isEmpty()) {
                continue;
            }
            if (motion.ordered() ? order(motion) : today.overdue() && motion.newBuilding() && motion.lack() == null ? agree(motion) : vote(motion)) {
                place.words.clear();
                if (today.hurries() && today.small(motion.work())) {
                    // Darüber redet niemand lange, das nächste Haus kommt gleich mit dran
                    begun = true;
                    continue;
                }
                return;
            }
        }
        place.words.clear();
        if (!begun) {
            place.nextCouncil = today.day + round();
        }
    }

    private int round() {
        return today.hurries() ? Growth.ROUND : ROUND;
    }

    private boolean vote(Motion motion) {
        int refused = refusedTimes(motion);
        Ballot ballot = new Ballot(today, motion, refused).hold();
        boolean forced = motion.urgent() && refused >= 2 && !ballot.accepted();
        boolean accepted = ballot.accepted() || forced;
        Vote sharpest = ballot.sharpest();
        for (Vote vote : ballot.votes()) {
            Citizen citizen = place.citizen(vote.who()).orElseThrow();
            citizen.lastVote = vote;
            if (accepted && vote.stance() == Vote.Stance.DAFUER) {
                citizen.won++;
            }
        }
        place.citizen(motion.speaker()).ifPresent(speaker -> speaker.spokeOn = today.day);
        if (sharpest != null) {
            place.citizen(sharpest.who()).orElseThrow().objectedOn = today.day;
        }
        Reasons reasons = new Reasons(today);
        String poster = reasons.poster(motion, ballot, accepted, forced);
        today.changes.add(new Change.Decided(place.id(), motion.work(), accepted, ballot.votes(), poster));
        if (accepted) {
            Quarrels.outvoted(today, motion, ballot);
            new Patterns(today).decided(motion, ballot);
            place.refusals.removeIf(refusal -> refusal.work().equals(motion.work()));
            begin(motion, ballot.with(Vote.Stance.DAFUER), ballot.with(Vote.Stance.DAGEGEN));
        } else {
            place.refusals.removeIf(refusal -> refusal.work().equals(motion.work()));
            place.refusals.add(new Refusal(motion.work(), motion.speaker(), sharpest == null ? null : sharpest.who(), today.day,
                refused + 1));
            place.citizen(motion.speaker()).ifPresent(speaker -> speaker.refusedOn = today.day);
            new Intents(today).refused(motion.intent(), refused + 1);
            Quarrels.refused(today, motion, sharpest);
            new Patterns(today).refused(motion, ballot, refused + 1);
        }
        reasons.said();
        return accepted;
    }

    /** Alle wollen endlich wieder etwas Neues sehen, darüber streitet heute niemand. */
    private boolean agree(Motion motion) {
        today.changes.add(new Change.Decided(place.id(), motion.work(), true, List.of(), new Reasons(today).agreed(motion)));
        begin(motion, List.copyOf(today.everyone()), List.of());
        return true;
    }

    /** Die Spielleitung hat es bestimmt. Gestritten wird nur, welcher der zwei Pflöcke es wird. */
    private boolean order(Motion motion) {
        List<UUID> against = List.of();
        if (motion.other() != null) {
            int near = Sites.neighbor(place, today.realm, motion.plot().x(), motion.plot().z());
            against = today.adults().stream().filter(person -> near > 0 && (person.citizen().home == near
                || place.citizens().stream().anyMatch(other -> other.home() == near && today.bond(person.id(), other.id()) >= 40)))
                .map(Today.Person::id).toList();
            if (against.size() * 2 > today.adults().size()) {
                motion = motion.swapped();
                against = List.of();
            }
        }
        today.changes.add(new Change.Decided(place.id(), motion.work(), true, List.of(), new Reasons(today).ordered(motion)));
        List<UUID> grumbling = against;
        begin(motion, today.everyone().stream().filter(id -> !grumbling.contains(id)).toList(), against);
        return true;
    }

    private void begin(Motion motion, List<UUID> inFavor, List<UUID> against) {
        Project project = place.project(motion, today.day, today.realm.cost(place, motion).total());
        project.inFavor.addAll(inFavor);
        project.against.addAll(against);
        if (today.hurries()) {
            // Beraten wird, während am letzten Haus noch gehämmert wird
            place.waiting.add(project);
            place.nextProject();
            place.nextCouncil = today.day + round();
        } else {
            place.project = project;
        }
    }

    private int refusedTimes(Motion motion) {
        return place.refusals.stream().filter(refusal -> refusal.work().equals(motion.work())).mapToInt(Refusal::times).findFirst()
            .orElse(0);
    }
}
