package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class PhrasesTest {

    private static final Set<String> SLOTS = Set.of(
        "a", "b", "c", "ort", "zeit", "a.marotte", "b.marotte", "bau", "bau.wort", "bau.ein", "bau.den", "bau.dem",
        "bau.im", "bau.vom", "haus", "haus.wort", "haus.ein", "haus.den", "haus.dem", "haus.im", "haus.vom", "zahl",
        "lasten", "haeuser", "gegner", "spieler", "fehler", "ziel", "ware", "art", "weil", "mal", "dafuer", "dagegen",
        "betten", "sache", "schlaf", "katze", "ziege", "gast", "kind");

    @Test
    void everyTemplateCanBeFilled() {
        List<String> wrong = new ArrayList<>();
        Map<String, String> facts = new HashMap<>();
        SLOTS.forEach(slot -> facts.put(slot, "Gerda"));
        Phrases.all().forEach((kind, frames) -> frames.forEach(frame -> {
            Matcher slot = Phrases.SLOT.matcher(frame.text());
            while (slot.find()) {
                if (!SLOTS.contains(slot.group(1).toLowerCase(Locale.ROOT))) {
                    wrong.add(kind + ": " + slot.group());
                }
            }
            String text = frame.fill(facts);
            if (text == null || text.matches(".*[{}\\[\\]|].*") || text.toLowerCase(Locale.ROOT).contains("episch")) {
                wrong.add(kind + ": " + frame.text());
            }
        }));
        assertEquals(List.of(), wrong);
        assertTrue(Phrases.all().values().stream().mapToInt(List::size).sum() >= 300);
    }

    @Test
    void everyWorkStrandAndReasonHasASentence() {
        List<String> missing = new ArrayList<>();
        for (Work work : Catalog.standard().all()) {
            for (int stage = 1; stage <= work.stages().size(); stage++) {
                String kind = "bau." + work.id() + (stage == 1 ? "" : "." + stage);
                if (Phrases.of(kind).isEmpty()) {
                    missing.add(kind);
                }
            }
        }
        Strands.ALL.forEach(strand -> {
            if (Phrases.of("zeichen." + strand.id()).isEmpty()) {
                missing.add("zeichen." + strand.id());
            }
            if (Phrases.all().keySet().stream().noneMatch(kind -> kind.startsWith("faden." + strand.id() + "."))) {
                missing.add("faden." + strand.id());
            }
        });
        for (Lack lack : Lack.values()) {
            for (String kind : List.of("weil.selbst.", "weil.alle.")) {
                if (Phrases.of(kind + lack.name().toLowerCase(Locale.ROOT)).isEmpty()) {
                    missing.add(kind + lack);
                }
            }
        }
        for (Trait trait : Trait.values()) {
            for (int side : new int[] {-2, 2}) {
                if (Phrases.of("weil.gegen_wesen." + trait.word(side)).isEmpty()) {
                    missing.add("weil.gegen_wesen." + trait.word(side));
                }
            }
        }
        assertEquals(List.of(), missing);
    }

    @Test
    void bendsWordsAndSentenceStarts() {
        Noun well = Noun.of("der Brunnen");
        assertEquals("den Brunnen", well.accusative());
        assertEquals("einen Brunnen", well.a());
        Noun field = Noun.of("der zweite Acker/zweiten Acker");
        assertEquals("dem zweiten Acker", field.to());
        assertEquals("einen zweiten Acker", field.a());
        assertEquals("ein zweites Tor", Noun.of("das zweite Tor/zweiten Tor").a());
        assertEquals("ein Haus mit dem Dach", Noun.of("das Haus").with("mit dem Dach").a());
        assertEquals("der Stube von Gerda", Noun.of("die Stube").with("von Gerda").to());
        assertEquals("in der Stube von Gerda", Noun.of("die Stube").with("von Gerda").in());
        assertEquals("im zweiten Acker", field.in());
        Phrases.Frame frame = new Phrases.Frame("x", "{bau} steht. {zahl} halfen, [er|sie] auch: {Bau}.", false);
        assertEquals("Das Haus steht. Drei halfen, sie auch: Das Haus.",
            frame.fill(Map.of("bau", "das Haus", "zahl", "drei", "a.weiblich", "ja")));
    }

    /** Das Regelwerk soll ohne Server laufen. */
    @Test
    void rulesKnowNothingOfTheServer() throws IOException {
        Path folder = Path.of("src/main/java/io/github/trytobeatthemaster/serverplugin/siedlung/regeln");
        Pattern allowed = Pattern.compile("import (static )?(java\\.|io\\.github\\.trytobeatthemaster\\.serverplugin\\.bewohner\\."
            + "(verstand\\.|Actor;)).*");
        List<String> foreign = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.toList()) {
                String code = Files.readString(file);
                code.lines().filter(line -> line.startsWith("import ") && !allowed.matcher(line).matches())
                    .forEach(line -> foreign.add(file.getFileName() + " " + line));
                if (code.contains("org.bukkit") || code.contains("Math.random") || code.contains("new Random")
                    || code.contains("currentTimeMillis")) {
                    foreign.add(file.getFileName().toString());
                }
            }
        }
        assertEquals(List.of(), foreign);
    }
}
