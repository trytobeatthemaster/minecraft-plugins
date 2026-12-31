package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Erkennt an Stichworten, was jemand mit einem frei geschriebenen Satz meint. Ganz ohne Sprachmodell. */
public final class Understanding {

    /** Worum es geht. Die Reihenfolge ist der Vorrang, wenn mehrere Stichworte vorkommen. */
    public enum Intent {
        ENTSCHULDIGUNG, BELEIDIGUNG, MITKOMMEN, BEFINDEN, NEUES, TUN, HILFE, WITZ, BANDE, WEIHNACHTEN, WETTER, DANK, WEG,
        ABSCHIED, GRUSS, UNKLAR
    }

    private static final Map<Intent, List<String>> WORDS = new LinkedHashMap<>();

    static {
        WORDS.put(Intent.ENTSCHULDIGUNG, List.of("entschuldig", "tut mir leid", "sorry", "verzeih", "war keine absicht"));
        WORDS.put(Intent.BELEIDIGUNG, List.of("blöd", "dumm", "idiot", "doof", "hässlich", "halt die klappe", "nervst", "depp",
            "stinkst"));
        WORDS.put(Intent.MITKOMMEN, List.of("komm mit", "begleite", "folg mir", "kommst du mit", "gehen wir", "komm mal mit"));
        WORDS.put(Intent.BEFINDEN, List.of("wie geht", "wie gehts", "wie läuft", "geht es dir", "gehts dir", "alles gut",
            "alles klar", "wie fühlst", "gut geschlafen", "hast du hunger", "bist du müde", "schon gegessen"));
        WORDS.put(Intent.NEUES, List.of("was gibt es neues", "gibts neues", "neuigkeit", "was neues", "etwas neues", "gerücht",
            "klatsch", "schon gehört", "was ist passiert", "was war los", "erzähl mal", "erzähl was"));
        WORDS.put(Intent.TUN, List.of("was machst", "was tust", "was treibst", "arbeitest", "was wird das", "was hast du vor"));
        WORDS.put(Intent.HILFE, List.of("helfen", "hilfe", "brauchst du", "fehlt dir", "aufgabe", "auftrag", "bitte", "was tun für dich"));
        WORDS.put(Intent.WITZ, List.of("witz", "lustig", "spaß", "lachen"));
        WORDS.put(Intent.BANDE, List.of("frostbande", "bande", "griesgram", "geschenkeraub"));
        WORDS.put(Intent.WEIHNACHTEN, List.of("weihnacht", "advent", "plätzchen", "keks", "geschenk", "socken", "schneemann",
            "tannenbaum", "christbaum"));
        WORDS.put(Intent.WETTER, List.of("wetter", "schnee", "schneit", "regen", "regnet", "kalt", "sonne", "gewitter"));
        WORDS.put(Intent.DANK, List.of("danke", "dankeschön", "vielen dank"));
        WORDS.put(Intent.WEG, List.of("wo ist", "wo finde", "wo sind", "wie komme ich", "wo steckt", "hast du gesehen"));
        WORDS.put(Intent.ABSCHIED, List.of("tschüss", "tschüs", "ciao", "bis bald", "bis später", "bis dann", "gute nacht",
            "mach es gut", "machs gut"));
        WORDS.put(Intent.GRUSS, List.of("hallo", "hi", "hey", "moin", "servus", "guten morgen", "guten tag", "guten abend", "morgen",
            "tach", "na"));
    }

    private Understanding() {
    }

    public static Intent of(String text) {
        String clean = clean(text);
        for (Map.Entry<Intent, List<String>> entry : WORDS.entrySet()) {
            for (String word : entry.getValue()) {
                // Kurze Wörter nur für sich: "hi" steckt sonst in "hinten"
                if (word.length() <= 4 ? clean.contains(" " + word + " ") : clean.contains(" " + word)) {
                    return entry.getKey();
                }
            }
        }
        return Intent.UNKLAR;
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
