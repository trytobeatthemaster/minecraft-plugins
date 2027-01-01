package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Memory;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mood;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Names;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Section;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import io.github.trytobeatthemaster.serverplugin.koennen.Field;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Übersetzt einen Bewohner und seine Lage in Marken fürs Antwortbuch. */
final class Tags {

    /** So lange färbt eine Tat die Begrüßung. */
    static final double FRESH_DAYS = 3;
    private static final double LACKING = 45;

    private static final Map<String, String> JOBS = Map.ofEntries(Map.entry("farmer", "bauer"),
        Map.entry("fisherman", "fischer"), Map.entry("shepherd", "schäfer"), Map.entry("fletcher", "pfeilmacher"),
        Map.entry("librarian", "bibliothekar"), Map.entry("cartographer", "kartograf"), Map.entry("cleric", "heiler"),
        Map.entry("armorer", "plattner"), Map.entry("weaponsmith", "waffenschmied"),
        Map.entry("toolsmith", "werkzeugschmied"), Map.entry("butcher", "metzger"), Map.entry("leatherworker", "gerber"),
        Map.entry("mason", "maurer"), Map.entry("nitwit", "tagträumer"));

    private static final Map<Need, String> NEEDS = Map.of(Need.SATT, "hungrig", Need.WARM, "friert",
        Need.GESELLSCHAFT, "einsam", Need.SPASS, "gelangweilt", Need.RUHE, "müde", Need.SICHERHEIT, "besorgt");

    /** Alles, was im Antwortbuch vorkommen darf. */
    static final Set<String> KNOWN = known();

    private Tags() {
    }

    static String skill(Field field) {
        return "kann_" + field.id();
    }

    private static Set<String> known() {
        Set<String> known = new HashSet<>(JOBS.values());
        known.addAll(NEEDS.values());
        for (Field field : Field.values()) {
            known.add(skill(field));
        }
        for (Trait trait : Trait.values()) {
            known.add(trait.tag(-1));
            known.add(trait.tag(1));
        }
        for (Section section : Section.values()) {
            known.add(tag(section));
        }
        for (Mood mood : Mood.values()) {
            known.add(mood.title());
        }
        known.addAll(Names.QUIRK_TAGS);
        known.addAll(List.of("schmied", "kind", "erwachsen", "klar", "regen", "schnee", "gewitter", "feind", "misstrauisch",
            "neu", "fremd", "bekannt", "befreundet", "eng", "kühl", "freund", "dankbar", "gerettet", "gekränkt", "enttäuscht", "selbst",
            "gehoert", "übertreibt"));
        return known;
    }

    /** Wer er ist und wie es ihm geht. */
    static Set<String> of(Mind mind, long now) {
        Set<String> tags = new HashSet<>();
        for (Trait trait : Trait.values()) {
            tags.add(trait.tag(mind.traits().get(trait)));
        }
        tags.remove("");
        if (mind.adult()) {
            tags.add("erwachsen");
            String job = JOBS.get(mind.profession());
            if (job != null) {
                tags.add(job);
            }
            if (Set.of("armorer", "weaponsmith", "toolsmith").contains(mind.profession())) {
                tags.add("schmied");
            }
        } else {
            tags.add("kind");
        }
        tags.add(mind.quirkTag());
        tags.add(mind.mood(now).title());
        Need worst = mind.needs().worst();
        if (mind.needs().get(worst) < LACKING) {
            tags.add(NEEDS.get(worst));
        }
        return tags;
    }

    /** Wie er zu diesem Spieler steht. */
    static Set<String> toward(Mind mind, UUID player, long now) {
        Set<String> tags = new HashSet<>();
        Standing standing = mind.bonds().standing(player);
        tags.add(switch (standing) {
            case VERFEINDET -> "feind";
            case MISSTRAUISCH -> "misstrauisch";
            case FREMD -> "fremd";
            case BEKANNT, BEFREUNDET, ENG_BEFREUNDET -> "bekannt";
        });
        if (!mind.bonds().knows(player)) {
            tags.add("neu");
        }
        if (standing == Standing.BEFREUNDET) {
            tags.add("befreundet");
        } else if (standing == Standing.ENG_BEFREUNDET) {
            tags.add("eng");
        }
        if (standing.atLeast(Standing.BEFREUNDET)) {
            tags.add("freund");
        }
        if (!standing.atLeast(Standing.FREMD)) {
            tags.add("kühl");
        }
        for (Memory memory : mind.memories().all()) {
            // Augenzeugen spüren weder Beule noch Rettung am eigenen Leib
            boolean own = mind.id().equals(memory.whom());
            if (memory.hearsay() == 0 && player.equals(memory.who()) && memory.days(now) < FRESH_DAYS) {
                switch (memory.topic()) {
                    case HILFE, GESCHENK, BITTE_ERFUELLT -> tags.add("dankbar");
                    case RETTUNG -> {
                        if (own) {
                            tags.add("gerettet");
                        }
                    }
                    // Nach einer Entschuldigung steht dort eine Notiz
                    case SCHLAG -> {
                        if (own && memory.note().isEmpty()) {
                            tags.add("gekränkt");
                        }
                    }
                    case TOETUNG -> tags.add("gekränkt");
                    case VERSPRECHEN_GEBROCHEN -> {
                        if (memory.note().isEmpty()) {
                            tags.add("enttäuscht");
                        }
                    }
                    default -> { }
                }
            }
        }
        if (tags.contains("gekränkt")) {
            // Beides zugleich zu sagen klänge verwirrt
            tags.remove("dankbar");
            tags.remove("gerettet");
        }
        return tags;
    }

    static Set<String> of(int time, boolean precipitation, boolean cold, boolean storm) {
        return Set.of(tag(Section.at(time)), storm ? "gewitter" : !precipitation ? "klar" : cold ? "schnee" : "regen");
    }

    static String tag(Section section) {
        return section.name().toLowerCase(Locale.ROOT);
    }

    static String tag(Topic topic) {
        return topic.name().toLowerCase(Locale.ROOT);
    }
}
