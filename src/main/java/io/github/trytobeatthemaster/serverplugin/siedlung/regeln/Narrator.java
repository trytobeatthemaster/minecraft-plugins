package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** Macht aus Tatsachen Sätze. Findet sich keine frische Vorlage, schweigt er lieber. */
final class Narrator {

    private final Today today;
    private final Map<String, String> facts = new LinkedHashMap<>();

    Narrator(Today today) {
        this.today = today;
    }

    /** Neuer Satz: erst die Beteiligten nennen, dann erzählen. */
    Narrator about(UUID one, UUID other) {
        facts.clear();
        facts.put("ort", today.place.name());
        // Hat das Lager noch kein Dach, liegt der Strohsack in der Gaststube
        facts.put("schlaf", today.roofless() ? "in der Gaststube" : "im Lager");
        facts.put("zeit", Season.at(today.day).title());
        person("a", one);
        // Wer mit sich selbst zu tun hätte, wird nur einmal genannt
        person("b", other != null && other.equals(one) ? null : other);
        return this;
    }

    private void person(String slot, UUID id) {
        Mind mind = id == null ? null : today.folk.mind(id);
        if (mind != null) {
            facts.put(slot, mind.name());
            facts.put(slot + ".weiblich", today.folk.female(id) ? "ja" : "nein");
            facts.put(slot + ".marotte", mind.quirk());
        }
    }

    Narrator with(String slot, Object value) {
        facts.put(slot, String.valueOf(value));
        return this;
    }

    Narrator with(String slot, Noun noun) {
        facts.put(slot, noun.the());
        facts.put(slot + ".wort", noun.word());
        facts.put(slot + ".ein", noun.a());
        facts.put(slot + ".den", noun.accusative());
        facts.put(slot + ".dem", noun.to());
        facts.put(slot + ".im", noun.in());
        facts.put(slot + ".vom", noun.from());
        return this;
    }

    Map<String, String> facts() {
        return Map.copyOf(facts);
    }

    /** Schreibt in die Chronik. Die erste Art, zu der es einen frischen Satz gibt, gewinnt. */
    boolean write(boolean important, String... kinds) {
        for (String kind : kinds) {
            Phrases.Frame frame = choose(kind);
            if (frame != null) {
                String text = frame.fill(facts);
                Annals annals = today.place.annals;
                if (!annals.write(today.day, kind, frame.id(), text, important)) {
                    return false;
                }
                today.realm.used(frame.id());
                today.changes.add(new Change.Told(today.place.id(), annals.all().getLast().id(), kind, text));
                return true;
            }
        }
        return false;
    }

    /** Für Aushang und Gespräch, ohne Eintrag. Leer, wenn es nichts zu sagen gibt. */
    String say(String kind) {
        List<String> lines = lines(kind);
        return lines.isEmpty() ? "" : today.luck.pick("sagt" + kind + facts.get("a"), lines);
    }

    /** Beim nächsten Mal kommt der nächste Satz, damit sich Vorzeichen am selben Ort nicht gleich wiederholen. */
    String sayInTurn(String kind, int turn) {
        List<String> lines = lines(kind);
        return lines.isEmpty() ? "" : lines.get(Math.floorMod(turn + today.place.uuid().hashCode(), lines.size()));
    }

    private List<String> lines(String kind) {
        return Phrases.of(kind).stream().map(frame -> frame.fill(facts)).filter(line -> line != null).toList();
    }

    private Phrases.Frame choose(String kind) {
        List<Annals.Entry> known = today.place.annals.all();
        boolean joked = !known.isEmpty() && known.getLast().frame().endsWith("!");
        List<Phrases.Frame> fresh = Phrases.of(kind).stream()
            .filter(frame -> today.place.annals.fresh(frame.id()) && frame.fill(facts) != null).toList();
        List<Phrases.Frame> plain = narrow(fresh, frame -> !clumsy(frame.fill(facts)));
        List<Phrases.Frame> unknown = narrow(plain, frame -> known.stream().noneMatch(entry -> entry.frame().equals(frame.id())));
        List<Phrases.Frame> best = narrow(narrow(unknown, frame -> !today.realm.usedLately(frame.id())),
            frame -> !joked || !frame.joke());
        return best.isEmpty() ? null : today.luck.pick("satz" + kind + known.size(), best);
    }

    /** "Willi hat dem Haus von Willi ein Stockwerk aufgesetzt" klingt, als gäbe es zwei davon. */
    private boolean clumsy(String text) {
        return Stream.of("a", "b").map(facts::get).filter(Objects::nonNull)
            .anyMatch(name -> text.contains("von " + name) && text.indexOf(name) != text.lastIndexOf(name));
    }

    private static List<Phrases.Frame> narrow(List<Phrases.Frame> frames, Predicate<Phrases.Frame> wish) {
        List<Phrases.Frame> kept = new ArrayList<>(frames);
        kept.removeIf(wish.negate());
        return kept.isEmpty() ? frames : kept;
    }
}
