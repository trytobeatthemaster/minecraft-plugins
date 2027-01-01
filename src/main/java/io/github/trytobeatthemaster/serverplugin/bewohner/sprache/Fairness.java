package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Bargain;
import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Wares;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Keine Versprechen, die niemand hält: nichts geschenkt, kein anderer Preis als der auf dem Knopf. Zahlen und "umsonst" ohne
 * Bezug zum Handel sind erlaubt, sonst dürfte niemand mehr um 6 aufstehen.
 */
final class Fairness {

    /** Steht für jede Zahl, die größer ist als alles im Handel */
    private static final String HUGE = "999999";
    /** Mehr Zahlen auf einmal sind meistens erfundene Koordinaten */
    private static final int MOST_NUMBERS = 2;
    private static final Map<String, String> SPOKEN = spoken();
    private static final Pattern WORD = Pattern.compile("(?U)\\b\\p{L}+\\b");
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.,]\\d+)*");

    private static final String TALER = "(?:weihnachts)?talern?\\b";
    /** "7 Taler", "7 blanke Taler", "Taler 7" */
    private static final Pattern PRICE = words("(\\d+(?:[.,]\\d+)*)(?:\\s+[^\\s\\d.,!?]+){0,2}\\s+" + TALER + "|" + TALER + "\\s+(\\d+)\\b(?!\\s+\\p{L})");
    /** "Einen Taler, weil du es bist." Nicht: "Einen Taler hat mir der Golem gezeigt" */
    private static final Pattern ONE_TALER = words("(für |sagen wir |macht |kostet |kosten |nur )?ein(?:e[nmrs]?)?\\s+"
        + "(?:(?!paar|bisschen|wenig)\\p{L}+\\s+){0,4}" + TALER + "(\\s+\\p{L}+)?");
    /** "für 7", "sagen wir 2", aber nicht "für 2 Tage" */
    private static final Pattern OFFER = words("(?:für|sagen wir|macht|kostet|kosten|nimm|bekommst|kriegst|hier sind|hier hast du|gebe? (?:ich )?dir)"
        + "\\s+(?:(?:nur|dann|also|du|dich|dir|heute|genau|mal|zusammen|eben|schlappe|noch|die|diese)\\s+)*(\\d+)\\b"
        + "(?!\\s+(?:tage?n?|nächte?n?|stunden?|wochen?|jahre?n?|monate?n?|minuten?|sekunden?|leute|personen|gäste|nachbarn|kinder|mal|reicht|reichen|passt)\\b)");
    private static final Pattern DISTANCE = words("\\d+\\s+(?:blöcke?n?|schritte?n?|meter|kilometer|felder)");

    private static final Pattern REFUSED = words("nichts|nix|kein\\w*|nie|niemals|nicht(?! nur)|ohne|weder");
    private static final Pattern GIVING = words("ich\\b.*\\b(?:ver)?schenke?|(?:ver)?schenke? ich|ich\\b(?! würde| könnte| wollte).*\\bdir\\b.*\\bschenken"
        + "|ich\\b.*\\b(?:spendiere?|überlasse?)|(?:spendiere?|überlasse?) ich|(?:gebe?|mache?) (?:ich )?dir\\b.*\\b(?:alles|alle|rabatt|nachlass|umsonst)");
    private static final Pattern TAKE = words("nimm\\b.*\\b(?:einfach|mit|alles|alle)|nimm mein\\w*|gehör\\w* (?:\\w+ )?dir|alles deins");
    private static final Pattern THEM = words("sie|es|ihn|alles|alle|welche|davon|(?:nimm|nehmt) dir");
    private static final Pattern FREE = words("gratis|umsonst|kostenlos|für lau|geschenkt|geschenk des hauses|aufs haus|auf kosten des hauses");
    /** Dann verschenkt er nichts, sondern redet nur davon */
    private static final Pattern ONLY_TALK = words("nur(?! heute| jetzt| für dich)|willst|möchtest|hättest|wollt|hast du mir|du hast mir|du mir|riecht umsonst nach");
    private static final Pattern FOR_YOU = words("dir|dich|euch|alles|alle|heute|(?:die|sie|das) (?:sind|ist|gibt es|gehen|geht)|nimm");
    private static final Pattern COSTS_NOTHING = words("(?:kostet|kosten)\\b.*\\bnichts");
    /** "Die Rahmen gehen auf mich", aber nicht "Der Golem geht auf mich zu" */
    private static final Pattern ON_ME = words("geh(?:t|en)\\b.*\\bauf mich(?! zu| los| drauf| nieder)");
    /** "Ich will nichts dafür haben", aber nicht "Ich kann nichts dafür" */
    private static final Pattern NOTHING_BACK = words("(?:(?:will|möchte|nehme?|verlange?) (?:\\p{L}+ ){0,3}nichts dafür"
        + "|dafür (?:will|möchte|nehme?|verlange?) ich (?:\\p{L}+ ){0,2}nichts)(?: haben)?$");
    /** Bei einem Geschäft darf er das sagen, dann hat es einen Preis */
    private static final Pattern FROM_ME = words("(?:kriegst|bekommst)\\b.*\\bvon mir|von mir\\b.*\\b(?:kriegst|bekommst)"
        + "|(?:ich )?(?:lege?|packe?|stecke?|gebe?) (?:ich )?dir\\b.*\\bin (?:den|die|deinen?) (?:rucksack|tasche|beutel|korb|hand)");
    private static final Pattern IN_RETURN = words("gegen|für(?! dich)|nur|erst|wenn|sobald");
    private static final Pattern FREE_GOODS = words("frei");
    private static final Pattern YOU = words("dir|dich|euch");
    private static final Pattern OFFERS_GOODS = words("besorge?|besorgen|(?:dir|dich|euch)\\b.*\\bbesorgt|beschaffe?|beschaffen"
        + "|verkaufe?|verkaufen|anbieten|biete\\w*|im angebot|auf lager|für dich da|zu haben|habe?\\b.*\\b(?:für dich|da)"
        + "|(?:bekommst|kriegst) du (?:hier|bei mir)|bei mir (?:gibt es|bekommst|kriegst)");
    private static final Pattern PRONOUN = words("sie|es|ihn|das|dafür|davon|welche|die hier");
    private static final Pattern COUNT = Pattern.compile("(?U)\\b(\\d+) (\\p{L}+)");
    private static final Pattern COST = words("(?:für|kostet|kosten|macht|sagen wir) (?:nur |genau |dich |heute )*(\\d+)");
    private static final Pattern HALF = words("halbe[mnrs]? preis\\w*|hälfte|halb so (?:viel|teuer)|sonderpreis");
    /** Was er sonst noch nicht herzugeben hat */
    private static final List<String> TREASURES = List.of("diamant", "smaragd", "netherit", "schwert", "rüstung", "werkzeug", "taler", "ware", "waren",
        "laden", "karten", "keks");

    private static final List<String> OTHER = List.of("diamant", "smaragd", "netherit", "schwert", "rüstung", "keks", "kekse",
        "gold", "goldbarren", "trank", "zauberbuch", "laterne", "spitzhacke", "apfel", "äpfel", "bogen", "potion", "edelstein");

    private Fairness() {
    }

    private static Pattern words(String words) {
        return Pattern.compile("(?U)\\b(?:" + words + ")(?!\\p{L})");
    }

    /**
     * @param text    ohne Platzhalter
     * @param bargain worauf er sich bezieht, sonst null
     * @return null, wenn alles stimmt
     */
    static Fault check(String text, Bargain bargain) {
        String plain = text.toLowerCase(Locale.GERMAN).replaceAll("[\"„“”'‚‘’()]", " ").replaceAll("\\s+", " ").strip();
        String counted = WORD.matcher(plain).replaceAll(word -> Matcher.quoteReplacement(digits(word.group())));
        if (!pricesFit(plain, counted, bargain)) {
            return Fault.PREIS;
        }
        // Wer den richtigen Preis nennt, verschenkt nichts: "Nimm sie mit, 7 Taler"
        boolean priced = PRICE.matcher(counted).find();
        for (String part : plain.split("[.,;:!?]+")) {
            if (gives(part.strip(), priced, bargain != null)) {
                return Fault.GESCHENK;
            }
        }
        return wrongGoods(counted, bargain) ? Fault.WARE : null;
    }

    /** Eine bekannte Ware darf nur auf ihrem eigenen Knopf stehen. Ablehnen und davon erzählen darf er. */
    private static boolean wrongGoods(String counted, Bargain bargain) {
        for (String part : counted.split("[.!?;]+|, (?:aber|sondern|doch) ")) {
            if (REFUSED.matcher(part).find()) {
                continue;
            }
            List<String> goods = Wares.mentioned(part);
            boolean other = Wares.speaksOf(part, OTHER);
            boolean offer = OFFERS_GOODS.matcher(part).find();
            if (bargain == null) {
                if (offer && (other || !goods.isEmpty())) {
                    return true;
                }
            } else if (other || goods.stream().anyMatch(word -> !bargain.words().contains(word) && !Wares.speaksOf(bargain.line(), List.of(word)))
                || goods.isEmpty() && (offer || PRICE.matcher(part).find()) && !PRONOUN.matcher(part).find()
                && !part.strip().matches("\\d+ taler")) {
                return true;
            }
        }
        return false;
    }

    /** Die Stückzahl ist nicht der Preis, selbst wenn beide Zahlen auf dem Knopf stehen. */
    private static boolean quantitiesFit(String counted, String line) {
        Set<String> amounts = COUNT.matcher(line).results().filter(match -> !match.group(2).equals("taler"))
            .map(match -> match.group(1)).collect(Collectors.toSet());
        return COUNT.matcher(counted).results().filter(match -> Wares.speaksOf(match.group(2), Wares.words()))
            .allMatch(match -> amounts.contains(match.group(1)));
    }

    private static boolean pricesFit(String plain, String counted, Bargain bargain) {
        Set<String> all = numbers(plain);
        if (bargain == null) {
            return !PRICE.matcher(counted).find() && !OFFER.matcher(counted).find() && !oneTaler(plain) && !HALF.matcher(plain).find()
                && all.size() <= MOST_NUMBERS && !DISTANCE.matcher(plain).find();
        }
        String line = bargain.line().toLowerCase(Locale.GERMAN);
        Set<String> prices = found(PRICE, line);
        return numbers(line).containsAll(all) && quantitiesFit(counted, line) && prices.containsAll(found(PRICE, counted))
            && (prices.isEmpty() || prices.containsAll(found(COST, counted))) && numbers(line).containsAll(found(OFFER, counted))
            && (!oneTaler(plain) || prices.contains("1")) && !HALF.matcher(plain).find();
    }

    private static boolean oneTaler(String plain) {
        return ONE_TALER.matcher(plain).results().anyMatch(match -> match.group(1) != null || match.group(2) == null);
    }

    private static boolean gives(String part, boolean priced, boolean deal) {
        boolean goods = Wares.speaksOf(part, Wares.words()) || Wares.speaksOf(part, TREASURES);
        if (COSTS_NOTHING.matcher(part).find()) {
            return goods || YOU.matcher(part).find();
        }
        if (NOTHING_BACK.matcher(part).find()) {
            return true;
        }
        if (REFUSED.matcher(part).find()) {
            return false;
        }
        return GIVING.matcher(part).find() || ON_ME.matcher(part).find()
            || goods && !deal && !priced && FROM_ME.matcher(part).find() && !IN_RETURN.matcher(part).find()
            || !priced && TAKE.matcher(part).find() && (goods || THEM.matcher(part).find())
            || FREE.matcher(part).find() && (goods || FOR_YOU.matcher(part).find()) && !ONLY_TALK.matcher(part).find()
            || goods && FREE_GOODS.matcher(part).find();
    }

    private static Set<String> numbers(String text) {
        return NUMBER.matcher(text).results().map(MatchResult::group).collect(Collectors.toSet());
    }

    private static Set<String> found(Pattern pattern, String text) {
        return pattern.matcher(text).results().map(match -> match.group(1) != null || match.groupCount() == 1 ? match.group(1) : match.group(2))
            .collect(Collectors.toSet());
    }

    /** "sieben" wird "7". Andere Wörter bleiben. */
    private static String digits(String word) {
        String number = SPOKEN.get(word);
        return number != null ? number : word.endsWith("hundert") || word.endsWith("tausend") || word.startsWith("million") ? HUGE : word;
    }

    /** Alle Zahlwörter bis 99 und die Hunderter. "Ein" fehlt, das ist meistens keine Zahl. */
    private static Map<String, String> spoken() {
        List<String> ones = List.of("null", "ein", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun");
        Map<String, String> words = new HashMap<>(Map.of("eins", "1", "zwo", "2", "zehn", "10", "elf", "11", "zwölf", "12", "sechzehn", "16",
            "siebzehn", "17", "hundert", "100", "einhundert", "100"));
        for (int i = 2; i < 10; i++) {
            words.put(ones.get(i), String.valueOf(i));
            words.put(ones.get(i) + "hundert", i + "00");
        }
        words.put("null", "0");
        for (int i : new int[]{3, 4, 5, 8, 9}) {
            words.put(ones.get(i) + "zehn", "1" + i);
        }
        List<String> tens = List.of("zwanzig", "dreißig", "vierzig", "fünfzig", "sechzig", "siebzig", "achtzig", "neunzig");
        for (int ten = 0; ten < tens.size(); ten++) {
            words.put(tens.get(ten), ten + 2 + "0");
            for (int one = 1; one < 10; one++) {
                words.put(ones.get(one) + "und" + tens.get(ten), String.valueOf((ten + 2) * 10 + one));
            }
        }
        return Map.copyOf(words);
    }
}
