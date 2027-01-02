package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ersetzt Namen von Spielern und alles, was Spieler benannt haben, durch Platzhalter und zurück. Nur die Platzhalter verlassen
 * den Server.
 */
public final class Masks {

    private static final Pattern SLOT = Pattern.compile("\\{([^{}]*)}");
    private static final int SHORTEST_STEM = 3;
    /** Kommen in Spielernamen vor und in jedem zweiten Satz */
    private static final Set<String> COMMON = Set.of("der", "die", "das", "den", "dem", "des", "ein", "eine", "von", "vom", "und", "mit", "ich",
        "ist", "bin", "mein", "the", "and", "not");
    /** Teile von "Der_Tom", "MaxMuster" und "eva123" */
    private static final Pattern PART = Pattern.compile("\\p{Lu}*\\p{Ll}+|\\p{Lu}+");

    /** Ein Name, wie er im Text vorkommen kann. */
    private record Alias(Pattern pattern, String slot) {
    }

    private final Map<UUID, String> slots = new HashMap<>();
    private final Map<String, String> names = new LinkedHashMap<>();
    private final List<Alias> aliases = new ArrayList<>();
    /** Wie Spieler einen Namen abwandeln, wenn sie selbst tippen */
    private final List<Alias> typed = new ArrayList<>();
    private int friends;
    private int neighbours;

    public void visitor(UUID id, String name) {
        addPlayer(id, name, "{besucher}");
    }

    /** Ein anderer Spieler. */
    void player(UUID id, String name) {
        if (!slots.containsKey(id)) {
            addPlayer(id, name, "{freund" + ++friends + "}");
        }
    }

    /** So heißt ein schon genannter Spieler außerdem, etwa sein Konto, wenn er einen Nick trägt. Angezeigt wird er wie bisher. */
    void alsoKnownAs(UUID id, String name) {
        recognizePlayer(name, slots.get(id));
    }

    /** Der Bewohner selbst, wenn ihn ein Spieler benannt hat. */
    void self(UUID id, String name) {
        add(id, name, "{ich}");
    }

    /** Ein anderer Bewohner, den ein Spieler benannt hat. */
    void neighbour(UUID id, String name) {
        if (!slots.containsKey(id)) {
            add(id, name, "{nachbar" + ++neighbours + "}");
        }
    }

    private void add(UUID id, String name, String slot) {
        slots.put(id, slot);
        names.put(slot, name);
        recognize(name, slot);
    }

    private void recognize(String name, String slot) {
        alias(name, slot);
        // Aus "Alex_99" wird im Gespräch oft nur "Alex"
        String stem = name.replaceAll("^[^\\p{L}]+|[^\\p{L}]+$", "");
        if (stem.length() >= SHORTEST_STEM && !stem.equals(name)) {
            alias(stem, slot);
        }
        loose(name, slot);
        sort();
    }

    private void addPlayer(UUID id, String name, String slot) {
        slots.put(id, slot);
        names.put(slot, name);
        recognizePlayer(name, slot);
    }

    private void recognizePlayer(String name, String slot) {
        recognize(name, slot);
        PART.matcher(name).results().map(MatchResult::group).filter(part -> part.length() >= SHORTEST_STEM
            && !COMMON.contains(part.toLowerCase(Locale.ROOT))).forEach(part -> loose(part, slot));
        sort();
    }

    private void sort() {
        // Lange zuerst, sonst bleibt von "Annabell" ein Rest hinter "Anna"
        Comparator<Alias> longest = Comparator.comparingInt(alias -> -alias.pattern().pattern().length());
        aliases.sort(longest);
        typed.sort(longest);
    }

    /** Auch mit Ziffern, Unterstrichen und x drum herum: "xTomx", "tom_", "Tom99". */
    private void loose(String name, String slot) {
        typed.add(new Alias(Pattern.compile("(?<![\\p{L}\\p{N}_{])[x\\d_]*" + Pattern.quote(name) + "(?:[x\\d_]*|(s))(?![\\p{L}\\p{N}_])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), slot));
    }

    private void alias(String name, String slot) {
        aliases.add(new Alias(Pattern.compile("(?<![\\p{L}\\p{N}_{])" + Pattern.quote(name) + "(s?)(?![\\p{L}\\p{N}_])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), slot));
    }

    /** Platzhalter für diese Person, sonst null. */
    String slot(UUID id) {
        return slots.get(id);
    }

    static String withoutSlots(String text) {
        return SLOT.matcher(text).replaceAll(" ");
    }

    /** So darf der Text hinausgehen. */
    public String hide(String text) {
        return hide(text, aliases);
    }

    /** Für alles, was ein Spieler getippt hat: ersetzt auch Teile von Namen und Abwandlungen. */
    public String hideTyped(String text) {
        return hide(hide(text), typed);
    }

    private static String hide(String text, List<Alias> aliases) {
        String hidden = text;
        for (Alias alias : aliases) {
            hidden = alias.pattern().matcher(hidden).replaceAll(match -> Matcher.quoteReplacement(alias.slot()
                + (match.group(1) == null ? "" : match.group(1))));
        }
        return hidden;
    }

    /** Mit den echten Namen. Leer, wenn ein Platzhalter vorkommt, den es nicht gibt. */
    Optional<String> reveal(String text) {
        if (SLOT.matcher(text).results().anyMatch(slot -> !names.containsKey(slot.group()))) {
            return Optional.empty();
        }
        String shown = SLOT.matcher(text).replaceAll(slot -> Matcher.quoteReplacement(names.get(slot.group())));
        return shown.contains("{") || shown.contains("}") ? Optional.empty() : Optional.of(shown);
    }
}
