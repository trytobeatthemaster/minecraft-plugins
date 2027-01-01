package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/** Prüft jeden Anstoß und wendet nur an, was Tempo, Vorrat und Obergrenzen zulassen. */
final class Door {

    private static final int WEIGHT_LASTS = 5;
    private static final int WEIGHT_EVERY = 12;
    private static final int PROPOSAL_LASTS = 24;
    private static final int PROPOSAL_EVERY = 12;
    private static final int ORDER_LASTS = 36;
    /** Etwa einer von vier Bauten. Die übrigen gehören dem Ort */
    private static final int ORDER_EVERY = 36;
    private static final int WORDS_PER_DAY = 3;
    private static final int LONGEST_NAME = 24;
    private static final int LONGEST_SENTENCE = 180;
    private static final int LONGEST_REASON = 120;

    private final Realm realm;

    Door(Realm realm) {
        this.realm = realm;
    }

    /** Nichts, was von außen kommt, darf den Tag anhalten. Auch keine Klasse, die nach dem Neuladen fehlt. */
    void receive(Nudges nudges, Function<String, Today> days) {
        List<Nudge> arrived;
        try {
            arrived = nudges.arrived();
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            return;
        }
        for (Nudge nudge : arrived == null ? List.<Nudge>of() : arrived) {
            if (nudge == null) {
                continue;
            }
            Verdict verdict;
            try {
                Today today = nudge.place() == null ? null : days.apply(nudge.place());
                verdict = today == null ? Verdict.no("Diesen Ort gibt es nicht") : judge(today, nudge);
            } catch (RuntimeException | LinkageError | StackOverflowError e) {
                verdict = Verdict.no("Der Anstoß war nicht zu verstehen");
            }
            try {
                nudges.judged(nudge, verdict);
            } catch (RuntimeException | LinkageError | StackOverflowError e) {
                // Wer anstößt, kann den Tag nicht aufhalten
            }
        }
    }

    private Verdict judge(Today today, Nudge nudge) {
        if (nudge.source() == null) {
            return Verdict.no("Ohne Absender geht nichts");
        }
        boolean leads = nudge.source() == Source.SPIELLEITUNG;
        if (leads && !today.place.grows() && (nudge instanceof Nudge.Propose || nudge instanceof Nudge.Order)) {
            return Verdict.no(today.place.name() + " macht gerade eine Baupause, das Wachstum steht auf 0");
        }
        return switch (nudge) {
            case Nudge.Choose choose -> realm.choose(today.day, choose);
            case Nudge.Word word -> word(today, word);
            case Nudge.Weigh weigh -> leads ? weigh(today, weigh) : notAllowed();
            case Nudge.Propose propose -> leads ? propose(today, propose) : notAllowed();
            case Nudge.Order order -> leads ? order(today, order) : notAllowed();
            case Nudge.Begin begin -> leads ? begin(today, begin) : notAllowed();
        };
    }

    private static Verdict notAllowed() {
        return Verdict.no("Das darf nur die Spielleitung");
    }

    private Verdict weigh(Today today, Nudge.Weigh weigh) {
        if (weigh.lack() == null || !(weigh.factor() >= 0.5 && weigh.factor() <= 1.5)) {
            return Verdict.no("Gewichte gehen von 0,5 bis 1,5");
        }
        Settlement.Weight weight = today.place.weight;
        if (weight != null && weight.until() >= today.day) {
            return Verdict.no("In " + today.place.name() + " gilt schon ein Gewicht bis Dorftag " + weight.until());
        }
        if (weight != null && weight.until() - WEIGHT_LASTS + WEIGHT_EVERY > today.day) {
            return Verdict.no("Das letzte Gewicht in " + today.place.name() + " ist noch keine " + WEIGHT_EVERY + " Dorftage her");
        }
        today.place.weight = new Settlement.Weight(weigh.lack(), weigh.factor(), today.day + WEIGHT_LASTS);
        return Verdict.yes("Gilt " + WEIGHT_LASTS + " Dorftage");
    }

    private Verdict propose(Today today, Nudge.Propose propose) {
        if (today.place.wanted != null) {
            return Verdict.no("Es wartet schon ein Vorschlag: " + today.place.wanted.work());
        }
        if (today.day - today.place.lastProposal < PROPOSAL_EVERY) {
            return Verdict.no("Der letzte Vorschlag ist erst " + (today.day - today.place.lastProposal) + " Dorftage her");
        }
        Verdict verdict = buildable(today, propose.work());
        if (verdict.accepted()) {
            today.place.wanted = new Settlement.Wanted(propose.work(), reason(today, propose.why()), today.day + PROPOSAL_LASTS,
                false);
            today.place.lastProposal = today.day;
        }
        return verdict;
    }

    /**
     * Bestimmt, was gebaut wird. Vorrat, Platz, Abstand und Ruhetage gelten trotzdem, und was schon aushängt, wird noch
     * abgestimmt.
     */
    private Verdict order(Today today, Nudge.Order order) {
        Settlement place = today.place;
        if (place.wanted != null && place.wanted.ordered()) {
            return Verdict.no("Es wartet schon eine Anordnung: " + place.wanted.work());
        }
        if (today.day - place.lastOrder < ORDER_EVERY) {
            return Verdict.no("Die letzte Anordnung ist erst " + (today.day - place.lastOrder) + " Dorftage her");
        }
        if (reason(today, order.why()).isEmpty()) {
            return Verdict.no("Eine Anordnung braucht einen kurzen Grund ohne Sonderzeichen");
        }
        Verdict verdict = buildable(today, order.work());
        if (verdict.accepted()) {
            place.wanted = new Settlement.Wanted(order.work(), reason(today, order.why()), today.day + ORDER_LASTS, true);
            place.lastOrder = today.day;
        }
        return verdict;
    }

    private Verdict buildable(Today today, String id) {
        Optional<Work> work = id == null ? Optional.empty() : realm.catalog().find(id);
        Options options = new Options(today);
        if (work.isEmpty()) {
            return Verdict.no("Diese Bauanleitung kennt der Katalog nicht", instead(options));
        }
        Optional<Options.Pick> pick = options.named(id);
        if (pick.isEmpty()) {
            Stage stage = work.get().stage(1);
            String reason = today.place.rank.atLeast(stage.rank())
                ? "In " + today.place.name() + " geht das gerade nicht: Es steht schon, passt nicht hierher oder das "
                    + "Material ist nicht zu bekommen"
                : "Dafür muss " + today.place.name() + " erst " + stage.rank().title() + " werden";
            return Verdict.no(reason, instead(options));
        }
        if (pick.get().target() == 0 && (work.get().land() || work.get().staked())
            && new Sites(today).best(work.get(), new Intents(today).fulfilledBy(pick.get()).orElse(null)).isEmpty()) {
            return Verdict.no("Dafür ist in " + today.place.name() + " kein Platz", instead(options));
        }
        return Verdict.yes("Kommt in den nächsten Rat, sobald das laufende Vorhaben fertig ist");
    }

    private static String instead(Options options) {
        return options.freeChoice().map(pick -> pick.work().id()).orElse("");
    }

    private Verdict begin(Today today, Nudge.Begin begin) {
        Optional<Strand> strand = begin.strand() == null ? Optional.empty() : Strands.find(begin.strand());
        if (strand.isEmpty()) {
            return Verdict.no("Diesen Faden gibt es nicht");
        }
        if (today.day - realm.state().lastNudgedStrand < Numbers.EVENING) {
            return Verdict.no("Höchstens einer je Abend");
        }
        if (!today.open) {
            return Verdict.no("Gerade spielen nicht alle in der Survival-Welt");
        }
        Strands strands = new Strands(today);
        String forbidden = strands.forbidden(strand.get());
        if (!forbidden.isEmpty() || !strands.begin(strand.get(), true)) {
            return Verdict.no(forbidden.isEmpty() ? "Es findet sich niemand dafür" : forbidden);
        }
        realm.state().lastNudgedStrand = today.day;
        return Verdict.yes("Hat begonnen");
    }

    // ------------------------------------------------------------------- Worte

    private Verdict word(Today today, Nudge.Word word) {
        String[] target = word.text() == null ? new String[0] : word.text().split(":");
        if (target.length != 2 || !target[1].matches("\\d{1,6}")) {
            return Verdict.no("Text gibt es als chronik:Nummer oder bau:Nummer");
        }
        if (full(today)) {
            return Verdict.no("Für heute ist es genug, höchstens " + WORDS_PER_DAY + " Texte je Ort und Tag");
        }
        int number = Integer.parseInt(target[1]);
        if (target[0].equals("bau")) {
            return name(today, number, word.wording());
        }
        Optional<Annals.Entry> entry = today.place.annals.all().stream().filter(known -> known.id() == number).findFirst();
        if (!target[0].equals("chronik") || entry.isEmpty()) {
            return Verdict.no("Diesen Text gibt es nicht");
        }
        if (entry.get().reworded()) {
            return Verdict.no("Dieser Satz wurde schon einmal ersetzt");
        }
        String known = entry.get().text();
        Set<String> people = realm.names(today.folk);
        String problem = Words.plain(word.wording(), LONGEST_SENTENCE);
        if (problem.isEmpty()) {
            problem = Words.invented(word.wording(), known + " " + today.place.name(), people, today.players);
        }
        if (problem.isEmpty()) {
            problem = Words.lost(word.wording(), known, people);
        }
        if (!problem.isEmpty()) {
            return Verdict.no(problem);
        }
        count(today);
        today.place.annals.reword(number, word.wording().strip());
        return Verdict.yes("Der Satz ist ersetzt");
    }

    private Verdict name(Today today, int number, String wording) {
        Optional<Building> building = today.place.building(number);
        if (building.isEmpty()) {
            return Verdict.no("Dieses Bauwerk gibt es nicht");
        }
        if (building.get().renamed) {
            return Verdict.no("Es hat schon einen neuen Namen");
        }
        if (building.get().name.startsWith("„")) {
            return Verdict.no("Den Namen hat ein Spieler vergeben, er bleibt");
        }
        String problem = Words.plain(wording, LONGEST_NAME);
        if (problem.isEmpty()) {
            problem = Words.invented(wording, today.realm.noun(building.get()).word() + " " + today.place.name(),
                realm.names(today.folk), today.players);
        }
        if (!problem.isEmpty()) {
            return Verdict.no(problem);
        }
        count(today);
        building.get().renamed = true;
        building.get().name = "„" + wording.strip().replaceAll("[„“\"]", "") + "“";
        return Verdict.yes("So heißt es jetzt");
    }

    /** Höchstens so viele Worte je Ort und Tag, und jeder Text nur einmal. */
    private static boolean full(Today today) {
        return today.place.wordsDay == today.day && today.place.wordCount >= WORDS_PER_DAY;
    }

    private static void count(Today today) {
        today.place.wordCount = today.place.wordsDay == today.day ? today.place.wordCount + 1 : 1;
        today.place.wordsDay = today.day;
    }

    /** Leer, wenn der Grund nicht aushängen darf. */
    private static String reason(Today today, String why) {
        return !Words.plain(why, LONGEST_REASON).isEmpty()
            || Words.tokens(why).stream().anyMatch(token -> today.players.contains(token.toLowerCase(Locale.ROOT)))
            ? "" : why.strip();
    }
}
