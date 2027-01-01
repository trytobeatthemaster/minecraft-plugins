package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deed;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Deeds;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Errand;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Memory;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.koennen.Skills;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.random.RandomGenerator;

/** Was ein Bewohner einem Spieler antwortet. Jede Antwort kommt aus seinem Zustand und seinem Gedächtnis. */
public final class Replies {

    private static final double RECENT_DAYS = 2.5;
    private static final double STRONG = 30;

    private Skills skills = id -> Set.of();
    private BiConsumer<UUID, String> spoke = (id, topic) -> { };
    private final Words words;
    private final RandomGenerator random;
    /** Was er diesem Spieler schon erzählt hat, nur bis zum Neuladen */
    private final Map<UUID, Map<UUID, Set<Long>>> told = new HashMap<>();

    public Replies(Words words, RandomGenerator random) {
        this.words = words;
        this.random = random;
    }

    public void setSkills(Skills skills, BiConsumer<UUID, String> spoke) {
        this.skills = skills;
        this.spoke = spoke;
    }

    void spoke(UUID player, String topic) {
        spoke.accept(player, topic);
    }

    public Words words() {
        return words;
    }

    /** Einfach zu einem Anlass, ohne Besonderes. */
    String plain(String topic, Mind mind, UUID player) {
        return words.say(topic, mind).to(player).answer();
    }

    /** Antwort auf einen frei geschriebenen Satz, soweit Reden allein genügt. */
    String answer(Mind mind, UUID player, String text) {
        return answer(mind, player, Understanding.of(text));
    }

    String answer(Mind mind, UUID player, Understanding.Intent intent) {
        return switch (intent) {
            case BEFINDEN -> wellbeing(mind, player);
            case NEUES -> news(mind, player);
            case TUN -> plain("tun", mind, player);
            case WITZ -> plain("witz", mind, player);
            case BANDE -> plain("bande", mind, player);
            case WEIHNACHTEN -> plain("weihnachten", mind, player);
            case WETTER -> plain("wetter", mind, player);
            case DANK -> plain("dank", mind, player);
            case WEG -> plain("weg.unbekannt", mind, player);
            case GRUSS -> plain("gruss", mind, player);
            case BELEIDIGUNG -> plain("beleidigt", mind, player);
            case ABSCHIED -> plain("abschied", mind, player);
            // Erwachsene handeln dann wirklich, siehe TalkDesk
            case HANDELN, FEILSCHEN -> plain("handel.kind", mind, player);
            case HILFE -> plain("hilfe.nein", mind, player);
            case MITKOMMEN -> plain("begleiten.nein", mind, player);
            case SCHENKEN, WOHNEN, WER, ALTER, LIEBE, GOLEM, MONSTER, HUNGER, LOB, FREUNDSCHAFT, LACHEN, NECKEN, JA, NEIN ->
                plain(intent.name().toLowerCase(Locale.GERMAN), mind, player);
            case FRAGE -> plain("ratlos.frage", mind, player);
            case ENTSCHULDIGUNG, UNKLAR -> plain("ratlos", mind, player);
        };
    }

    /** Begrüßung im Gespräch. Verbindet beide etwas, kommt er manchmal gleich darauf zu sprechen. */
    String greeting(Mind mind, UUID player) {
        var knownSkills = skills.of(player);
        if (!knownSkills.isEmpty() && random.nextInt(6) == 0) {
            Words.Phrase phrase = words.say("koennen", mind).to(player);
            knownSkills.forEach(talent -> phrase.tag(Tags.skill(talent.field), true));
            Optional<String> line = phrase.text();
            if (line.isPresent()) {
                return line.get();
            }
        }
        String hello = plain("gruss", mind, player);
        Set<Long> known = told(mind, player);
        Optional<Memory> memory = mind.memories().strongest(words.now(), entry -> player.equals(entry.who())
            // Wer sich freut, hält einem nicht im selben Atemzug etwas vor
            && entry.topic().bad() == mind.bonds().value(player) < 0 && !known.contains(entry.incident()) && entry.strength(words.now()) >= Topic.NEWS / 2);
        if (memory.isEmpty() || random.nextInt(3) == 0) {
            return hello;
        }
        known.add(memory.get().incident());
        return personal(mind, player, memory.get()).orElse(hello);
    }

    /** Dem Spieler ins Gesicht: Das warst doch du. */
    private Optional<String> personal(Mind mind, UUID player, Memory memory) {
        return words.about("dich.", mind, memory).to(player).tag("gehoert", memory.hearsay() > 0)
            .fill("wer", memory.hearsay() > 0 ? memory.from() : memory.who()).text();
    }

    String wellbeing(Mind mind, UUID player) {
        String state = plain("befinden", mind, player);
        return mind.memories().strongest(words.now(), memory -> memory.days(words.now()) < RECENT_DAYS && memory.hearsay() == 0
                && memory.strength(words.now()) >= STRONG && !(memory.topic() == Topic.GESCHENK && player.equals(memory.who())))
            .flatMap(memory -> words.about("weil.", mind, memory).text()).map(why -> state + " " + why)
            .filter(Replies::fits).orElse(state);
    }

    /** Erst Neuigkeiten, dann was sie vorhaben, dann Marotten und das Wetter. */
    String news(Mind mind, UUID player) {
        Set<Long> known = told(mind, player);
        Optional<Memory> news = mind.memories().all().stream()
            .filter(memory -> memory.isNews(words.now()) && !known.contains(memory.incident()))
            .max(Comparator.comparingDouble(memory -> memory.strength(words.now())));
        if (news.isPresent()) {
            Memory memory = news.get();
            known.add(memory.incident());
            if (player.equals(memory.who())) {
                Optional<String> personal = personal(mind, player, memory);
                if (personal.isPresent()) {
                    return personal.get();
                }
            }
            Optional<String> text = words.gossip(mind, memory);
            if (text.isPresent()) {
                String source = memory.hearsay() == 0 ? null
                    : words.say("neues.gehoert", mind).fill("wer", memory.from()).text().orElse(null);
                return source == null || !fits(text.get() + " " + source) ? text.get() : text.get() + " " + source;
            }
        }
        if (random.nextInt(2) == 0 || !known.add(-1L)) {
            Optional<String> plan = plan(mind, player);
            if (plan.isPresent() && known.add(-2L)) {
                return plan.get();
            }
            return random.nextBoolean() ? plain("marotte", mind, player) : plain("neues.nichts", mind, player);
        }
        return plan(mind, player).orElseGet(() -> plain("neues.nichts", mind, player));
    }

    /** Wozu er sich verabredet hat. */
    private Optional<String> plan(Mind mind, UUID player) {
        for (Errand errand : mind.errands()) {
            Optional<Deed> deed = Deeds.find(errand.deed()).filter(Deed::shared);
            if (deed.isPresent() && errand.with() == null) {
                String wish = switch (errand.deed()) {
                    case "singen" -> "am Abend wird gesungen";
                    case "abendwache" -> "am Abend halten wir Wache";
                    default -> null;
                };
                return words.say("neues.plan", mind).to(player).fill("wunsch", wish).text();
            }
        }
        return Optional.empty();
    }

    /**
     * @param deed null, wenn er gerade nichts Eigenes tut
     */
    String doing(Mind mind, UUID player, Deed deed) {
        if (deed == null) {
            return plain("tun", mind, player);
        }
        return words.say("tun." + deed.id(), mind).to(player).text()
            .orElseGet(() -> words.say("tun.sonst", mind).fill("tat", deed.title()).answer());
    }

    /** Was er von jemandem im Dorf hält. */
    String opinion(Mind mind, UUID other) {
        double bond = mind.bonds().value(other);
        String kind = mind.bonds().family(other) ? "familie" : bond >= Standing.BEKANNT.from() ? "gut" : bond < -5 ? "schlecht" : "mittel";
        return words.say("person." + kind, mind).fill("wen", other).answer();
    }

    /** Eine Bitte in Worten. stage: "bitte." zum Fragen, "bitte.offen." zum Erinnern, "bitte.dank." am Ende. */
    String favor(String stage, Mind mind, UUID player, Favor favor) {
        Words.Phrase phrase = words.say(stage + favor.kind().id(), mind).to(player);
        return fill(phrase, favor).text().orElseGet(() -> words.say("bitte.dank", mind).to(player).answer());
    }

    static Words.Phrase fill(Words.Phrase phrase, Favor favor) {
        return phrase.fill("ware", favor.label).fill("ort", favor.label).fill("wen", favor.otherName);
    }

    private Set<Long> told(Mind mind, UUID player) {
        return told.computeIfAbsent(player, id -> new HashMap<>()).computeIfAbsent(mind.id(), id -> new HashSet<>());
    }

    void forget(UUID player) {
        told.remove(player);
    }

    private static boolean fits(String text) {
        return text.length() <= Phrasebook.MAX_LENGTH;
    }

    /** So viele ganze Sätze, wie in eine Sprechblase passen. */
    static String bubble(String text) {
        if (text.length() <= Words.BUBBLE) {
            return text;
        }
        List<String> sentences = new ArrayList<>(List.of(text.split("(?<=[.!?]) ")));
        StringBuilder bubble = new StringBuilder(sentences.getFirst());
        for (String sentence : sentences.subList(1, sentences.size())) {
            if (bubble.length() + 1 + sentence.length() > Words.BUBBLE) {
                break;
            }
            bubble.append(' ').append(sentence);
        }
        return bubble.toString();
    }
}
