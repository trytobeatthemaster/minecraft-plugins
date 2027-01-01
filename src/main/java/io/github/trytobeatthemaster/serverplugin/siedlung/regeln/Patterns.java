package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.List;
import java.util.UUID;

/** Erkennt, was sich zu erzählen lohnt: Ironie, Umkehr, knappe Entscheidungen, Wiederholungen, verdächtige Ruhe. */
final class Patterns {

    private static final int QUIET = 9;

    private final Today today;
    private final Settlement place;

    Patterns(Today today) {
        this.today = today;
        place = today.place;
    }

    void decided(Motion motion, Ballot ballot) {
        Noun noun = noun(motion);
        Refusal refusal = refusal(motion.work());
        if (refusal != null && refusal.opponent() != null && ballot.with(Vote.Stance.DAFUER).contains(refusal.opponent())) {
            today.narrator.about(refusal.opponent(), motion.speaker()).with("bau", noun).write(false, "muster.umkehr");
            return;
        }
        long margin = ballot.count(Vote.Stance.DAFUER) - ballot.count(Vote.Stance.DAGEGEN);
        if (margin == 1) {
            Vote last = ballot.votes().stream().filter(vote -> vote.stance() == Vote.Stance.DAFUER)
                .filter(vote -> vote.reasons().stream().anyMatch(because -> because.kind() == Because.Kind.UEBERREDET))
                .findFirst().orElse(null);
            if (last != null) {
                today.narrator.about(last.who(), motion.speaker()).with("bau", noun)
                    .with("dafuer", ballot.count(Vote.Stance.DAFUER)).with("dagegen", ballot.count(Vote.Stance.DAGEGEN))
                    .write(false, "muster.knapp");
            }
        }
    }

    void refused(Motion motion, Ballot ballot, int times) {
        if (ballot.sharpest() == null) {
            return;
        }
        Vote sharpest = ballot.sharpest();
        Reasons reasons = new Reasons(today);
        String reason = sharpest.reasons().stream().filter(because -> because.weight() < 0).findFirst()
            .map(because -> reasons.because(sharpest.who(), because, motion)).orElse("");
        today.narrator.about(motion.speaker(), sharpest.who()).with("bau", noun(motion)).with("weil", reason).with("mal", number(times))
            .write(false, times > 3 ? "muster.noch_ein_nein" : times == 3 ? "muster.dritter_korb" : "rat.abgelehnt");
    }

    /** Ein Rückschlag trifft den Ort, und jemand hatte die Vorkehrung verhindert. */
    boolean irony(Tale tale, List<Craft> remedies) {
        for (Refusal refusal : place.refusals) {
            Work work = today.realm.work(refusal.work());
            if (refusal.opponent() != null && remedies.contains(work.craft()) && today.person(refusal.opponent()) != null) {
                return today.narrator.about(refusal.opponent(), refusal.speaker()).with("bau", work.noun())
                    .write(false, "muster.ironie");
            }
        }
        return false;
    }

    void quiet() {
        int days = today.day - Math.max(place.annals.lastDay(), place.quietSince);
        if (days < QUIET || today.adults().isEmpty()) {
            return;
        }
        place.quietSince = today.day;
        UUID who = today.best(person -> true, person -> today.roll(person, "ruhe")).id();
        today.narrator.about(who, null).with("zahl", number(days)).write(false, "muster.ruhe");
    }

    private Refusal refusal(String work) {
        return place.refusals.stream().filter(refusal -> refusal.work().equals(work)).findFirst().orElse(null);
    }

    private Noun noun(Motion motion) {
        return today.realm.noun(place, motion);
    }

    /** "fünf Lasten", leer wenn nichts fehlt. */
    static String loads(int count) {
        return count <= 0 ? "" : count == 1 ? "eine Last" : number(count) + " Lasten";
    }

    static String number(int count) {
        String[] words = {"null", "ein", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun", "zehn", "elf", "zwölf"};
        return count < words.length ? words[count] : String.valueOf(count);
    }
}
