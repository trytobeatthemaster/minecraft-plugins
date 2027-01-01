package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.Wares;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Erkennt an Stichworten, was jemand mit einem frei geschriebenen Satz meint. Ganz ohne Sprachmodell. */
public final class Understanding {

    /** Worum es geht. Die Reihenfolge ist der Vorrang, wenn mehrere Stichworte vorkommen. */
    public enum Intent {
        ENTSCHULDIGUNG, NECKEN, BELEIDIGUNG, MITKOMMEN, BEFINDEN, NEUES, TUN, FEILSCHEN, SCHENKEN, HANDELN, HILFE, WITZ, WOHNEN, WER, ALTER,
        LIEBE, GOLEM, MONSTER, BANDE, WEG, WEIHNACHTEN, HUNGER, LOB, FREUNDSCHAFT, WETTER, DANK, ABSCHIED, GRUSS, LACHEN, JA, NEIN,
        FRAGE, UNKLAR
    }

    /** Steht zwischen zwei Stichworten, wenn dazwischen noch anderes kommen darf */
    private static final String GAP = " … ";
    private static final Map<Intent, List<String>> WORDS = new LinkedHashMap<>();
    /** Nur, wenn sonst nichts dasteht */
    private static final Map<Intent, Set<String>> ALONE = Map.of(
        Intent.JA, Set.of("ja", "jo", "jup", "jap", "jawohl", "klar", "na klar", "genau", "stimmt", "ok", "okay", "gern", "gerne", "ja gern",
            "ja gerne", "ja klar", "ja bitte", "sicher", "natürlich", "vielleicht", "mach ich"),
        Intent.NEIN, Set.of("nein", "nö", "ne", "nee", "nein danke", "niemals", "nie", "auf keinen fall", "lieber nicht", "nicht wirklich",
            "keine lust", "nein nein"));
    /** So fragt man nach einer Ware. "Mein Haus ist aus Holz" ist keine Frage danach */
    private static final List<String> WISH = List.of("brauch", "hast du", "habt ihr", "haben", "hätte", "will", "möchte", "gib", "nimmst",
        "nehmt ihr", "suche", "bekomm", "krieg", "abgeben", "bringe", "bring dir", "hab dir", "habe dir", "wo finde", "wo gibt", "gibt es", "wie viel",
        "wieviel", "besorg", "für dich", "für euch");
    /** "Brot bitte", "Vier Rahmen" */
    private static final int ORDER = 3;
    private static final Pattern QUESTION = Pattern.compile("^ (wer|wie|was|wo|wann|warum|wieso|weshalb|welche[rsn]?|wohin|woher|wozu|kannst|kennst|weißt|"
        + "glaubst|magst|hast|bist|willst|darf|gibt) ");

    static {
        WORDS.put(Intent.ENTSCHULDIGUNG, List.of("entschuldig", "tut mir leid", "sorry", "verzeih", "war keine absicht"));
        WORDS.put(Intent.NECKEN, List.of("beleidige mich", "beleidig mich", "beschimpf mich", "beschimpfe mich", "sag was gemeines",
            "sag etwas gemeines", "schimpfwort"));
        WORDS.put(Intent.BELEIDIGUNG, List.of("blöd", "dumm", "idiot", "doof", "hässlich", "halt die klappe", "nervst", "depp",
            "stinkst", "du bist … gemein", "nicht nett", "hasse dich"));
        WORDS.put(Intent.MITKOMMEN, List.of("komm mit", "begleite", "folg mir", "kommst du mit", "gehen wir", "komm mal mit"));
        WORDS.put(Intent.BEFINDEN, List.of("wie geht", "wie gehts", "wie läuft", "geht es dir", "gehts dir", "alles gut",
            "alles klar", "wie fühlst", "gut geschlafen", "hast du hunger", "bist du müde", "schon gegessen"));
        WORDS.put(Intent.NEUES, List.of("was gibt es neues", "gibts neues", "neuigkeit", "was neues", "etwas neues", "gerücht",
            "klatsch", "schon gehört", "was ist passiert", "was war los", "erzähl mal", "erzähl was", "erzähl etwas", "erzähl von"));
        WORDS.put(Intent.TUN, List.of("was machst", "was tust", "was treibst", "arbeitest", "was wird das", "was hast du vor"));
        WORDS.put(Intent.FEILSCHEN, List.of("günstiger", "billiger", "zu teuer", "rabatt", "nachlass", "besserer preis", "besseren preis",
            "mir zu viel", "taler … zu viel", "zu viel geld", "preis … runter", "runter … preis", "preis … herunter", "mit dem preis",
            "am preis", "gib … für … taler", "entgegenkommen", "weniger zahlen", "halben preis"));
        WORDS.put(Intent.SCHENKEN, List.of("schenkst du", "schenk mir", "schenke mir", "mir … schenken", "umsonst", "gratis", "kostenlos",
            "geschenkt haben", "geschenkt bekommen", "gib mir … taler"));
        WORDS.put(Intent.HANDELN, List.of("handeln", "tausch", "kaufen", "verkauf", "einkauf", "was kostet", "was kosten", "wie teuer", "angebot",
            "was zu essen", "ware", "deine waren", "eure waren", "preise", "was bietest", "was hast du da", "was hast du so", "hast du was für mich",
            "hast du etwas für mich", "zeig … laden", "geschäft"));
        WORDS.put(Intent.HILFE, List.of("helfen", "hilfe", "brauchst du", "fehlt dir", "aufgabe", "auftrag", "eine bitte", "deine bitte",
            "was tun für dich"));
        WORDS.put(Intent.WITZ, List.of("witz", "lustig", "spaß", "lachen"));
        WORDS.put(Intent.WOHNEN, List.of("wo wohnst", "wo lebst", "wo schläfst", "dein haus", "dein zuhause", "wohnst du"));
        WORDS.put(Intent.WER, List.of("wer bist", "wie heißt du", "wie heisst du", "dein name", "was bist du", "stell dich vor", "über dich",
            "von dir", "dein beruf", "was arbeitest"));
        WORDS.put(Intent.ALTER, List.of("wie alt", "geburtstag"));
        WORDS.put(Intent.LIEBE, List.of("verheiratet", "verliebt", "heiraten", "heirate", "liebe dich", "liebst du", "eine frau", "einen mann",
            "eine freundin", "einen freund", "single"));
        WORDS.put(Intent.GOLEM, List.of("golem"));
        WORDS.put(Intent.MONSTER, List.of("creeper", "zombie", "skelett", "monster", "spinne", "enderman", "phantom", "illager", "plünderer",
            "gesprengt", "explodiert", "hexe"));
        WORDS.put(Intent.BANDE, List.of("frostbande", "bande", "griesgram", "geschenkeraub"));
        WORDS.put(Intent.WEG, List.of("wo ist", "wo finde", "wo sind", "wie komme ich", "wo steckt", "hast du … gesehen"));
        WORDS.put(Intent.WEIHNACHTEN, List.of("weihnacht", "advent", "plätzchen", "keks", "geschenk", "socken", "schneemann",
            "tannenbaum", "christbaum"));
        WORDS.put(Intent.HUNGER, List.of("hunger", "hungrig", "verhunger", "magen knurrt"));
        WORDS.put(Intent.LOB, List.of("du bist … beste", "du bist … toll", "du bist … nett", "du bist … lieb", "du bist … super", "du bist … cool",
            "du bist … klasse", "du bist … klug", "du bist … schön", "gut gemacht", "mag dich", "hab dich lieb", "siehst gut aus", "respekt"));
        WORDS.put(Intent.FREUNDSCHAFT, List.of("magst du mich", "sind wir freunde", "mein freund", "meine freundin", "freunde sein",
            "freunde werden"));
        WORDS.put(Intent.WETTER, List.of("wetter", "schnee", "schneit", "regen", "regnet", "kalt", "sonne", "gewitter"));
        WORDS.put(Intent.DANK, List.of("danke", "dankeschön", "vielen dank"));
        WORDS.put(Intent.ABSCHIED, List.of("tschüss", "tschüs", "ciao", "bis bald", "bis später", "bis dann", "gute nacht",
            "mach es gut", "machs gut"));
        WORDS.put(Intent.GRUSS, List.of("hallo", "hi", "hey", "moin", "servus", "guten morgen", "guten tag", "guten abend", "morgen",
            "tach", "na"));
        WORDS.put(Intent.LACHEN, List.of("haha", "hihi", "hehe", "lol", "xd", "der war gut", "der war schlecht"));
    }

    private Understanding() {
    }

    public static Intent of(String text) {
        return of(text, Set.of());
    }

    /** @param goods Wörter für alles, womit gehandelt wird. Wer nach etwas davon fragt, will handeln */
    public static Intent of(String text, Collection<String> goods) {
        String clean = clean(text);
        for (Map.Entry<Intent, Set<String>> entry : ALONE.entrySet()) {
            if (entry.getValue().contains(clean.strip())) {
                return entry.getKey();
            }
        }
        for (Map.Entry<Intent, List<String>> entry : WORDS.entrySet()) {
            Intent intent = entry.getKey();
            if (entry.getValue().stream().anyMatch(words -> says(clean, words)) || intent == Intent.HANDELN && asksFor(clean, goods)) {
                return intent;
            }
        }
        return !clean.isBlank() && (text.contains("?") || QUESTION.matcher(clean).find()) ? Intent.FRAGE : Intent.UNKLAR;
    }

    private static boolean asksFor(String clean, Collection<String> goods) {
        return Wares.speaksOf(clean, goods) && !clean.contains(" gesehen ")
            && (clean.strip().split(" ").length <= ORDER || WISH.stream().anyMatch(wish -> says(clean, wish)));
    }

    /** Alle Teile kommen vor, und zwar in dieser Reihenfolge. */
    private static boolean says(String clean, String words) {
        int from = 0;
        for (String part : words.split(GAP)) {
            // Kurze Wörter nur für sich: "hi" steckt sonst in "hinten"
            String wanted = part.length() <= 4 ? " " + part + " " : " " + part;
            int at = clean.indexOf(wanted, from);
            if (at < 0) {
                return false;
            }
            from = at + part.length();
        }
        return true;
    }

    /** Kommt dieser Name als eigenes Wort vor? */
    public static boolean mentions(String text, String name) {
        return clean(text).contains(clean(name));
    }

    /** Klein geschrieben, ohne Satzzeichen, mit Leerzeichen an beiden Enden. */
    private static String clean(String text) {
        return " " + text.toLowerCase(Locale.GERMAN).replaceAll("[^\\p{L}\\p{N}]+", " ").strip() + " ";
    }
}
