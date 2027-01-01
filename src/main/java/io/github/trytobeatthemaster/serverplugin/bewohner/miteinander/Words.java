package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Gossip;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Memory;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.LongSupplier;

/** Schlägt im Antwortbuch nach und kennt dabei Sprecher, Lage und Gegenüber. */
public final class Words {

    /** Passt in eine Sprechblase. */
    public static final int BUBBLE = 60;

    private final Phrasebook book;
    private final Function<UUID, String> names;
    private final Function<Mind, Set<String>> surroundings;
    private final LongSupplier now;

    /**
     * @param names        Name eines Spielers oder Bewohners, null wenn unbekannt
     * @param surroundings Marken für Tageszeit und Wetter dort, wo er ist
     * @param now          Dorfzeit
     */
    public Words(Phrasebook book, Function<UUID, String> names, Function<Mind, Set<String>> surroundings, LongSupplier now) {
        this.book = book;
        this.names = names;
        this.surroundings = surroundings;
        this.now = now;
    }

    long now() {
        return now.getAsLong();
    }

    String name(UUID id) {
        String name = id == null ? null : names.apply(id);
        return name == null ? "jemand" : name;
    }

    /** Ein Satz, der noch zusammengesetzt wird. */
    final class Phrase {
        private final String topic;
        private final Mind speaker;
        private final Set<String> tags;
        private final Map<String, String> fills = new HashMap<>();

        private Phrase(String topic, Mind speaker) {
            this.topic = topic;
            this.speaker = speaker;
            tags = new HashSet<>(Tags.of(speaker, now()));
            tags.addAll(surroundings.apply(speaker));
            fills.put("ich", speaker.name());
        }

        /** Zu diesem Spieler, null geht auch. */
        Phrase to(UUID player) {
            if (player != null) {
                tags.addAll(Tags.toward(speaker, player, now()));
                fill("spieler", names.apply(player));
            }
            return this;
        }

        Phrase fill(String slot, String text) {
            if (text != null && !text.isBlank()) {
                fills.put(slot, text);
            }
            return this;
        }

        Phrase fill(String slot, UUID who) {
            return fill(slot, who == null ? null : names.apply(who));
        }

        Phrase tag(String tag, boolean applies) {
            if (applies) {
                tags.add(tag);
            }
            return this;
        }

        Optional<String> bubble() {
            return book.say(topic, speaker.id(), new Phrasebook.Situation(tags, fills), BUBBLE);
        }

        Optional<String> text() {
            return book.say(topic, speaker.id(), new Phrasebook.Situation(tags, fills));
        }

        /** Im Gespräch bleibt niemand eine Antwort schuldig. */
        String answer() {
            return text().orElse("Hm.");
        }
    }

    Phrase say(String topic, Mind speaker) {
        return new Phrase(topic, speaker);
    }

    boolean knows(String topic) {
        return book.has(topic);
    }

    /** Eine Neuigkeit, wie er sie weitererzählt. Leer, wenn ein Name fehlt. */
    Optional<String> gossip(Mind teller, Memory news) {
        return about("klatsch.", teller, news).tag("übertreibt", Gossip.exaggerates(teller, news)).bubble();
    }

    /**
     * Eine Erinnerung als Platzhalter: wer, wen und die Notiz als ganzer Satz. Von sich selbst redet niemand mit Namen:
     * Wer dabei war, trägt die Marke selbst, sein Platzhalter bleibt leer, und mit ist der andere Bewohner.
     */
    Phrase about(String prefix, Mind speaker, Memory memory) {
        boolean did = speaker.id().equals(memory.who());
        boolean met = speaker.id().equals(memory.whom());
        boolean pair = !memory.player() && (did || met);
        return say(prefix + Tags.tag(memory.topic()), speaker).tag("selbst", did || met)
            .fill("wer", did ? null : memory.who()).fill("wen", met ? null : memory.whom())
            .fill("mit", pair ? did ? memory.whom() : memory.who() : null).fill("tat", pair ? null : memory.note());
    }

    /** Die Erinnerung nüchtern in einem Satz, für Admins. Leer, wenn ein Name fehlt. */
    public static Optional<String> fact(Memory memory, Function<UUID, String> names) {
        String who = memory.who() == null ? null : names.apply(memory.who());
        String whom = memory.whom() == null ? null : names.apply(memory.whom());
        if (memory.topic() == Topic.TOD) {
            return Optional.ofNullable(whom).map(name -> name + " ist nicht mehr da.");
        }
        String sentence = switch (memory.topic()) {
            case HILFE -> "%s hat ein Monster verjagt.";
            case RETTUNG -> "%s hat %s gerettet.";
            case SCHLAG -> "%s hat %s gehauen.";
            case TOETUNG -> "%s war das mit %s.";
            case GESCHENK -> "%s hat %s etwas geschenkt.";
            case HANDEL -> "%s hat mit %s gehandelt.";
            case BITTE_ERFUELLT -> "%s hat %s einen Gefallen getan.";
            case VERSPRECHEN_GEBROCHEN -> "%s hat %s etwas versprochen und nicht gehalten.";
            case GESPRAECH -> "%s war bei einer Runde im Dorf dabei.";
            default -> null;
        };
        if (sentence == null) {
            return Optional.ofNullable(retell(memory, who));
        }
        return who == null || sentence.indexOf("%s", 2) > 0 && whom == null ? Optional.empty()
            : Optional.of(sentence.formatted(who, whom));
    }

    /** Ereignisse haben ganze Sätze als Notiz, Siedlungen nur "das Backhaus" oder "ist neu hier". null, wenn nichts zu sagen ist. */
    private static String retell(Memory memory, String who) {
        String note = memory.note();
        if (note.isEmpty() || note.matches(".*[.!?]")) {
            return note.isEmpty() ? null : note;
        }
        if (note.startsWith("ist ") || note.startsWith("hat ")) {
            return who == null ? null : who + " " + note + ".";
        }
        return (memory.topic() == Topic.BAU ? "Fertig geworden: " : memory.topic().bad() ? "Das gab Ärger: " : "Alle reden davon: ")
            + note + ".";
    }

    /** Wie lange etwas her ist und ob er selbst dabei war: "gestern, nur gehört". */
    public static String when(Memory memory, long now) {
        int days = (int) memory.days(now);
        return (days == 0 ? "heute" : days == 1 ? "gestern" : "vor " + days + " Tagen") + (memory.hearsay() > 0 ? ", nur gehört" : "");
    }

    /** Marken für Tageszeit und Wetter. */
    public static Set<String> surroundings(int time, boolean precipitation, boolean cold, boolean storm) {
        return Tags.of(time, precipitation, cold, storm);
    }

    static List<Topic> remarkable() {
        return List.of(Topic.RETTUNG, Topic.TOETUNG, Topic.TOD, Topic.SCHLAG, Topic.HILFE, Topic.BITTE_ERFUELLT,
            Topic.GESCHENK, Topic.STREIT, Topic.VERSOEHNUNG, Topic.EREIGNIS, Topic.BAU, Topic.RUECKSCHLAG, Topic.FEST);
    }
}
