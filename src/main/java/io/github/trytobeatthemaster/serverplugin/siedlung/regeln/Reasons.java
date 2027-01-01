package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Macht aus Gründen Sätze für Aushang und Gespräch. */
final class Reasons {

    private final Today today;
    private final Set<String> used = new LinkedHashSet<>();

    Reasons(Today today) {
        this.today = today;
    }

    /** "weil es genau neben seinem Haus steht", leer ohne Grund. */
    String because(UUID who, Because because, Motion motion) {
        Work work = today.realm.work(motion.work());
        Narrator narrator = new Narrator(today).about(who, because.who())
            .with("bau", motion.stage() == 1 && !Realm.mends(today.place, motion) ? work.noun()
                : today.realm.noun(today.place, motion))
            .with("ware", missing(motion, because)).with("art", because.about());
        String key = "weil." + because.kind().name().toLowerCase(Locale.ROOT);
        String precise = switch (because.kind()) {
            case KUER -> inTurn(narrator, key + "." + treat(because, motion, work));
            case SELBST, ALLE, WESEN, GEGEN_WESEN -> inTurn(narrator, key + "." + because.about().toLowerCase(Locale.ROOT));
            default -> "";
        };
        String text = precise.isEmpty() ? inTurn(narrator, key) : precise;
        return text.isEmpty() ? "" : Character.toLowerCase(text.charAt(0)) + text.substring(1);
    }

    /** Worum es bei der Kür geht: um etwas Nützliches, um Altes oder um die Art des Baus. */
    private String treat(Because because, Motion motion, Work work) {
        return !because.about().isEmpty() ? because.about() : Realm.mends(today.place, motion) ? "alt" : work.craft().id();
    }

    private String inTurn(Narrator narrator, String kind) {
        String text = narrator.sayInTurn(kind, today.place.saidTimes.getOrDefault(kind, 0));
        if (!text.isEmpty()) {
            used.add(kind);
        }
        return text;
    }

    /** Der Aushang hängt: Beim nächsten Mal klingen dieselben Gründe anders. */
    void said() {
        used.forEach(kind -> today.place.saidTimes.merge(kind, 1, Integer::sum));
    }

    /** Aushang nach der Abstimmung. */
    String poster(Motion motion, Ballot ballot, boolean accepted, boolean forced) {
        StringBuilder text = new StringBuilder(accepted ? "Beschlossen: " : "Abgelehnt: ")
            .append(what(motion));
        text.append(", ").append(ballot.count(Vote.Stance.DAFUER)).append(" dafür, ")
            .append(ballot.count(Vote.Stance.DAGEGEN)).append(" dagegen. ");
        if (!accepted && ballot.count(Vote.Stance.DAFUER) > ballot.count(Vote.Stance.DAGEGEN)) {
            text.append("Zu wenige haben die Hand gehoben. ");
        }
        if (forced) {
            text.append("Zweimal abgelehnt, jetzt drängt die Not. ");
        }
        boolean told = motion.lack() == null && motion.why() != null && !motion.why().isBlank();
        if (told) {
            text.append(motion.why().strip()).append(' ');
        }
        Vote speaker = ballot.votes().stream().filter(vote -> vote.who().equals(motion.speaker())).findFirst().orElse(null);
        text.append(sentence(told ? withoutTreat(speaker) : speaker, 1, motion, " wollte es, ", " hat es vorgeschlagen."));
        return text.append(sentence(ballot.sharpest(), -1, motion, " war dagegen, ", " war dagegen.")).toString().strip();
    }

    /** Der Entwurf nennt schon einen Grund, da wäre "weil es schön wird" einer zu viel. */
    private static Vote withoutTreat(Vote vote) {
        return vote == null ? null : new Vote(vote.who(), vote.score(),
            vote.reasons().stream().filter(because -> because.kind() != Because.Kind.KUER).toList(), vote.about());
    }

    private String what(Motion motion) {
        Noun noun = today.realm.noun(today.place, motion);
        return Realm.mends(today.place, motion) ? noun.the() + " wieder herrichten" : noun.a();
    }

    /** Ohne Abstimmung, weil schon lange nichts Neues entstand. */
    String agreed(Motion motion) {
        String why = motion.why() == null ? "" : motion.why().strip();
        return "Beschlossen: " + what(motion) + ", darüber war man sich gleich einig." + (why.isEmpty() ? "" : " " + why);
    }

    String ordered(Motion motion) {
        String noun = what(motion);
        return "Beschlossen: " + noun + ". " + (motion.why().isBlank() ? "" : "Grund: " + motion.why().strip()
            + (motion.why().strip().endsWith(".") ? "" : "."));
    }

    private String missing(Motion motion, Because because) {
        return motion.missing() != null && because.kind() != Because.Kind.WARE ? motion.missing().title() : because.about();
    }

    private String sentence(Vote vote, int side, Motion motion, String withReason, String without) {
        if (vote == null) {
            return "";
        }
        String name = today.folk.mind(vote.who()).name();
        String reason = vote.reasons().stream().filter(because -> because.kind() != Because.Kind.EIGENER
                && because.weight() * side > 0)
            .map(because -> because(vote.who(), because, motion)).filter(text -> !text.isEmpty()).findFirst().orElse("");
        return name + (reason.isEmpty() ? without : withReason + reason + ".") + " ";
    }
}
