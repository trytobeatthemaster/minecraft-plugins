package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.Voice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deed;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Memory;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Told;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Venture;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;

/**
 * Was Bewohner unterwegs und untereinander reden. Jede Unterhaltung hat einen Anlass: eine Neuigkeit, eine Verabredung, eine gemeinsame
 * Erinnerung, ihr Befinden, der Beruf oder jemand, den beide kennen.
 */
public final class BookVoice implements Voice {

    private static final int LINE_CHANCE = 3;
    /** Länger hört niemand zu */
    private static final int MAX_LINES = 6;
    private static final double OPINION = 12;

    private final Replies replies;
    private final Words words;
    private final RandomGenerator random;

    public BookVoice(Replies replies, RandomGenerator random) {
        this.replies = replies;
        words = replies.words();
        this.random = random;
    }

    /** Sammelt, was gesagt wird. Was nicht passt, bleibt ungesagt. */
    private static final class Script {
        final List<Spoken> lines = new ArrayList<>();

        boolean add(Mind who, Optional<String> text) {
            text.ifPresent(line -> lines.add(new Spoken(who.id(), line)));
            return text.isPresent();
        }
    }

    @Override
    public Optional<String> line(Mind who, Deed deed) {
        List<String> own = deed.show(who).lines();
        if (random.nextInt(LINE_CHANCE) > 0) {
            // Manchmal zeigt sich dabei seine Marotte, meistens schweigt er
            return random.nextInt(6 * LINE_CHANCE) == 0 && !deed.shared() ? words.say("marotte", who).bubble() : Optional.empty();
        }
        return own.isEmpty() ? Optional.empty() : Optional.of(own.get(random.nextInt(own.size())));
    }

    @Override
    public Optional<String> reply(Mind who, UUID to, String text, boolean errand) {
        Optional<String> cold = words.say("abweisend", who).to(to).bubble();
        return cold.isPresent() ? cold : errand ? words.say("auftrag", who).to(to).bubble()
            : Optional.of(Replies.bubble(text.isEmpty() ? replies.greeting(who, to) : replies.answer(who, to, text)));
    }

    @Override
    public List<Spoken> exchange(Round round) {
        Script script = new Script();
        List<Mind> members = round.members();
        if (members.size() < 2) {
            return script.lines;
        }
        Mind first = members.getFirst();
        Mind second = members.get(1);
        switch (round.deed().id()) {
            case "streit" -> {
                pair(script, "streit", first, "streit.antwort", second);
                script.add(first, words.say("streit.ende", first).bubble());
            }
            case "singen" -> sing(script, members);
            default -> {
                if (round.deed().gossips()) {
                    talk(script, round);
                } else if (words.knows("runde." + round.deed().id())) {
                    pair(script, "runde." + round.deed().id(), first, "runde." + round.deed().id() + ".antwort", second);
                } else {
                    List<String> own = round.deed().show(first).lines();
                    script.add(first, own.isEmpty() ? Optional.empty() : Optional.of(own.get(random.nextInt(own.size()))));
                }
            }
        }
        return List.copyOf(script.lines.subList(0, Math.min(MAX_LINES, script.lines.size())));
    }

    private void pair(Script script, String topic, Mind first, String reply, Mind second) {
        script.add(first, words.say(topic, first).fill("wen", second.id()).bubble());
        script.add(second, words.say(reply, second).fill("wen", first.id()).bubble());
    }

    private void sing(Script script, List<Mind> members) {
        for (int i = 0; i < 3; i++) {
            Mind singer = members.get(i % members.size());
            script.add(singer, words.say("singen.vers", singer).bubble());
        }
        Mind last = members.get(3 % members.size());
        script.add(last, words.say("singen.danach", last).bubble());
    }

    // --------------------------------------------------------------- Plaudern

    private void talk(Script script, Round round) {
        List<Mind> members = round.members();
        Mind first = members.getFirst();
        Mind second = members.get(1);
        if (round.deed().id().equals("mittagsrunde") && round.news().isEmpty()) {
            pair(script, "mittag", first, "mittag.antwort", second);
        }
        int room = round.venture() == null ? 2 : 1;
        for (Told told : round.news().stream().limit(room).toList()) {
            news(script, told, members);
        }
        if (round.venture() != null) {
            plan(script, round.venture(), members);
        }
        if (script.lines.size() < 3) {
            smallTalk(script, first, second);
        }
    }

    private void news(Script script, Told told, List<Mind> members) {
        Mind teller = told.teller();
        Memory news = told.news();
        Optional<String> text = words.gossip(teller, news);
        if (text.isEmpty()) {
            return;
        }
        if (script.lines.isEmpty() && random.nextBoolean()) {
            script.add(teller, words.say("klatsch.anfang", teller).bubble());
        }
        script.add(teller, text);
        members.stream().filter(mind -> mind != teller).skip(script.lines.size() / 3 % (members.size() - 1)).findFirst()
            .ifPresent(listener -> script.add(listener, reaction(listener, news)));
    }

    /** Je nachdem, was er vom Täter hält und wem es passiert ist. */
    private Optional<String> reaction(Mind listener, Memory news) {
        if (news.topic() == Topic.TOD || news.topic() == Topic.TOETUNG) {
            return words.say("klatsch.trauer", listener).bubble();
        }
        double bond = news.player() ? listener.bonds().value(news.who()) : 0;
        boolean bad = news.topic().bad();
        if (Math.abs(bond) > OPINION && random.nextBoolean() && bond < 0 == bad) {
            return words.say(bad ? "klatsch.feind" : "klatsch.freund", listener).to(news.who()).bubble();
        }
        // Über viele Ecken Gehörtes oder Schlechtes über einen Freund glaubt man nicht gleich
        boolean doubts = news.hearsay() > 0 && random.nextInt(3) == 0 || bad && bond > OPINION;
        return words.say(doubts ? "klatsch.zweifel" : bad ? "klatsch.schlecht" : "klatsch.gut", listener).bubble();
    }

    private void plan(Script script, Venture venture, List<Mind> members) {
        Mind host = by(members, venture.host());
        script.add(host, words.say("vorschlag." + venture.deed().id(), host)
            .fill("wann", venture.tomorrow() ? "morgen Abend" : "heute Abend").bubble());
        venture.yes().stream().filter(id -> !id.equals(host.id())).limit(2)
            .forEach(id -> script.add(by(members, id), words.say("vorschlag.ja", by(members, id)).bubble()));
        venture.no().stream().findFirst()
            .ifPresent(id -> script.add(by(members, id), words.say("vorschlag.nein", by(members, id)).bubble()));
    }

    private static Mind by(List<Mind> members, UUID id) {
        return members.stream().filter(mind -> mind.id().equals(id)).findFirst().orElseThrow();
    }

    private void smallTalk(Script script, Mind first, Mind second) {
        List<Runnable> ideas = new ArrayList<>();
        Memory shared = shared(first, second);
        if (shared != null) {
            ideas.add(() -> pairWith(script, words.about("klatsch.", first, shared).bubble()
                .flatMap(fact -> words.say("plausch.erinnern", first).fill("tat", fact).bubble()), first, second));
        }
        opinion(first).ifPresent(player -> ideas.add(() -> discuss(script, player, first, second)));
        ideas.add(() -> wellbeing(script, first, second));
        if (words.say("plausch.fach", first).bubble().isPresent()) {
            ideas.add(() -> pair(script, "plausch.fach", first, "plausch.fachantwort", second));
        }
        if (random.nextInt(4) == 0) {
            ideas.add(() -> pair(script, "marotte", first, "plausch.fachantwort", second));
        }
        ideas.get(random.nextInt(ideas.size())).run();
        if (random.nextInt(3) == 0) {
            script.add(second, words.say("plausch.ende", second).bubble());
        }
    }

    private void pairWith(Script script, Optional<String> memory, Mind first, Mind second) {
        if (script.add(first, memory)) {
            script.add(second, words.say("plausch.erinnert", second).bubble());
        } else {
            wellbeing(script, first, second);
        }
    }

    private void wellbeing(Script script, Mind first, Mind second) {
        script.add(first, words.say("plausch.anfang", first).fill("wen", second.id()).bubble());
        script.add(second, words.say("befinden", second).bubble());
        boolean down = second.mood(words.now()).ordinal() < 2;
        script.add(first, words.say(down ? "plausch.trost" : "plausch.zustimmung", first).bubble());
    }

    /** Beide reden über denselben Spieler, jeder aus seiner Erfahrung. */
    private void discuss(Script script, UUID player, Mind first, Mind second) {
        double mine = first.bonds().value(player);
        double yours = second.bonds().value(player);
        script.add(first, words.say(mine > 0 ? "plausch.meinung.gut" : "plausch.meinung.schlecht", first).to(player).bubble());
        script.add(second, words.say(Math.abs(yours) < 3 ? "plausch.meinung.neutral" : mine > 0 == yours > 0
            ? "plausch.meinung.ja" : "plausch.meinung.nein", second).to(player).bubble());
    }

    /** Zu wem er die stärkste Meinung hat. */
    private static Optional<UUID> opinion(Mind mind) {
        return mind.bonds().all().entrySet().stream()
            .filter(entry -> entry.getValue().player() && Math.abs(entry.getValue().value()) >= OPINION)
            .max(Comparator.comparingDouble(entry -> Math.abs(entry.getValue().value()))).map(Map.Entry::getKey);
    }

    /** Was beide wissen, wichtig genug ist und nicht dem Zuhörer selbst passiert ist, null wenn nichts. */
    private Memory shared(Mind first, Mind second) {
        return first.memories().strongest(words.now(), memory -> Words.remarkable().contains(memory.topic())
            && memory.strength(words.now()) >= Topic.NEWS && second.memories().knows(memory.incident())
            && !second.id().equals(memory.who()) && !second.id().equals(memory.whom())).orElse(null);
    }
}
