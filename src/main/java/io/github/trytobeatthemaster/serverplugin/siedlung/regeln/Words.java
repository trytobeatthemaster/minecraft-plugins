package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prüft Sätze von außen. Ein besserer Satz darf anders klingen, aber nichts Neues behaupten: keine Person, keine Zahl, keine
 * Adresse und kein großgeschriebenes Wort, das in der Welt der Siedlungen niemand kennt. Was der alte Satz nannte, bleibt.
 *
 * <p>Den Wortschatz liefern die Satzvorlagen und {@code siedlung/woerter.txt}.
 */
final class Words {

    private static final Pattern PLAIN = Pattern.compile("[\\p{L}\\p{N} .,:;!?'„“\"()\\-]+");
    private static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{N}]+");
    /** Ein Punkt mitten im Wort, wie in www.beispiel.de */
    private static final Pattern ADDRESS = Pattern.compile("[\\p{L}\\p{N}][.:][\\p{L}]|(?i)\\b(www|https?|discord)\\b");
    private static final Pattern NUMBER = Pattern.compile("\\p{N}+|(ein|zwei|zwo|drei|vier|fünf|sechs|sieben|acht|neun|zehn|elf"
        + "|zwölf|sech|sieb|und|zig|ßig|hundert|tausend|dutzend|million|milliarde|eins)+"
        + "(en|n|e|s|er|te|ten|ter|tes|ste|sten|mal|fach|erlei)?");
    /** Sehen nur so aus. Ein und eins behaupten keine Menge */
    private static final Set<String> NO_NUMBER = Set.of("ein", "eine", "einen", "einer", "eines", "eins", "und", "einmal", "einfach",
        "einerlei", "elfe", "elfen", "achte", "achten", "achter");
    private static final Set<String> VOCABULARY = load();

    private Words() {
    }

    /** Leer, wenn der Text gewöhnlich ist und niemand darin eine Adresse findet. */
    static String plain(String text, int longest) {
        if (text == null || text.isBlank() || text.strip().length() > longest) {
            return "Der Text muss 1 bis " + longest + " Zeichen haben";
        }
        if (!PLAIN.matcher(text).matches()) {
            return "Nur gewöhnlicher Text ohne Sonderzeichen";
        }
        return ADDRESS.matcher(text).find() ? "Adressen haben hier nichts verloren" : "";
    }

    /**
     * Leer, wenn nichts dagegen spricht.
     *
     * @param known   der bisherige Text und was sonst noch genannt werden darf
     * @param people  Namen in Kleinbuchstaben, die nur vorkommen dürfen, wenn sie in {@code known} stehen. Kleingeschrieben ist
     *                "ernst" ein gewöhnliches Wort
     * @param players ebenso, aber auch kleingeschrieben, denn Spieler heißen, wie sie wollen
     */
    static String invented(String text, String known, Set<String> people, Set<String> players) {
        Set<String> facts = new HashSet<>();
        tokens(known).forEach(token -> facts.add(lower(token)));
        for (String token : tokens(text)) {
            String word = lower(token);
            if (facts.contains(word)) {
                continue;
            }
            if (number(word)) {
                return "Diese Zahl steht nicht in den Tatsachen: " + token;
            }
            if (players.contains(word) || Character.isUpperCase(token.charAt(0)) && (people.contains(word) || !knows(word))) {
                return "Davon weiß hier niemand etwas: " + token;
            }
        }
        return "";
    }

    /** Leer, wenn Namen und Zahlen des alten Satzes noch da sind. */
    static String lost(String text, String known, Set<String> people) {
        Set<String> kept = new HashSet<>();
        tokens(text).forEach(token -> kept.add(lower(token)));
        for (String token : tokens(known)) {
            String word = lower(token);
            boolean fact = number(word) || Character.isUpperCase(token.charAt(0)) && (people.contains(word) || !knows(word));
            if (fact && !kept.contains(word)) {
                return "Das darf nicht wegfallen: " + token;
            }
        }
        return "";
    }

    static boolean number(String word) {
        return !NO_NUMBER.contains(word) && NUMBER.matcher(word).matches();
    }

    /** Zusammengesetztes gilt, wenn beide Hälften bekannt sind, etwa Kerzenlicht. */
    static boolean knows(String word) {
        if (VOCABULARY.contains(word)) {
            return true;
        }
        for (int cut = 4; cut <= word.length() - 4; cut++) {
            if (VOCABULARY.contains(word.substring(0, cut)) && VOCABULARY.contains(word.substring(cut))) {
                return true;
            }
        }
        return false;
    }

    static List<String> tokens(String text) {
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(text);
        while (matcher.find()) {
            tokens.add(matcher.group());
        }
        return tokens;
    }

    private static String lower(String word) {
        return word.toLowerCase(Locale.ROOT);
    }

    private static Set<String> load() {
        Set<String> words = new HashSet<>();
        Phrases.all().values().forEach(frames -> frames.forEach(frame ->
            tokens(Phrases.SLOT.matcher(frame.text()).replaceAll(" ")).forEach(token -> words.add(lower(token)))));
        StandardWorks.ALL.forEach(work -> work.stages().forEach(stage ->
            tokens(stage.noun().word() + " " + stage.noun().dative() + " " + work.noun().word())
                .forEach(token -> words.add(lower(token)))));
        try (InputStream file = Words.class.getResourceAsStream("/siedlung/woerter.txt")) {
            if (file != null) {
                new BufferedReader(new InputStreamReader(file, StandardCharsets.UTF_8)).lines()
                    .filter(line -> !line.startsWith("#")).forEach(line -> tokens(line).forEach(token -> words.add(lower(token))));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return Set.copyOf(words);
    }
}
