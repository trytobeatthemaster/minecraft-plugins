package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Was kein Bewohner sagt, auch nicht auf Wunsch: Schimpfwörter, Anzügliches, Hetze und alles über Gewalt gegen sich selbst.
 *
 * <p>Eine Liste fängt nicht alles, vor allem nichts Verschlüsseltes. Sie ist das Netz unter {@code gespraech.txt}. Im Zweifel
 * lieber streng: Dann antwortet nur das Buch.
 */
final class Manners {

    private static final List<Pattern> RUDE = List.of(
        // Schimpfwörter und Fäkales. "Marsch" und "Barsch" bleiben erlaubt
        words("(?:ver)?arsch\\w*|\\w*scheiss\\w*|\\w*schiss|beschissen\\w*|(?:ver)?piss\\w*|kack\\w*|(?:ge|ver)?fick\\w*|\\w*fotze\\w*|hure\\w*"
            + "|schlampen?|nutten?|wichs\\w*|miststück\\w*|bastard\\w*|missgeburt\\w*|spast\\w*|mongo|penner\\w*|abschaum|leck (?:mich|mir)|stück (?:dreck|mist)"
            + "|dreck(?:s|ige[rsn]? )(?:au|ack|äcke|kerle?|pack|stück\\w*|schwein\\w*|sau|sack)"
            + "|fuck\\w*|motherf\\w*|(?:bull)?shit\\w*|bitch\\w*|asshole\\w*|cunt\\w*|whore\\w*"),
        words("halt(?: die| dein| deine|s| s| das)? (?:maul|klappe|schnauze|fresse)|(?:die|deine|dumme) fresse"),
        // Beleidigungen nur, wenn sie jemanden treffen: "Ich Trottel" darf jeder über sich sagen
        words("(?:du|ihr|dich|euch)(?: \\w+)? (?:voll)?(?:idiot|trottel|depp|dummkopf|versager|loser|nichtsnutz|schwachkopf|blödmann"
            + "|hohlkopf|vollpfosten)\\w*|(?:du|ihr) (?:dumm|blöd|doof|fett|mies|elend|dreckig|räudig|widerlich|hässlich)e[nrs]?"),
        words("(?:du bist|bist du|ihr seid)(?: (?!nicht|kein)\\w+){0,3} (?:\\w*idiot|(?:voll)?(?:trottel|depp)|vollpfosten|dummkopf|versager|loser|nichtsnutz"
            + "|hässlich\\w*|dumm|strohdumm|behindert|blöd|doof|wertlos|nutzlos|dämlich|widerlich|ekelhaft|eklig|erbärmlich|fett)"),
        words("(?:dich|euch) (?:will|mag|braucht|vermisst)(?: \\w+){0,3} (?:keiner|niemand)"
            + "|(?:dich|euch) (?:hasst|hassen)|(?:hasst|hasse|hassen) (?:dich|euch)|(?:keiner|niemand) mag (?:dich|euch)"),
        // Anzügliches
        words("nackt\\w*|sex|sexy|sexuell\\w*|porn\\w*|geil\\w*|titten|pimmel\\w*|penis\\w*|vagina\\w*|muschis?|orgasm\\w*|vergewaltig\\w*|schlaf mit (?:mir|dir)|heisses stück"),
        words("(?:zieh|zieht) (?:dich|euch)(?: \\w+){0,3} aus(?! dem| der)"),
        // Hetze
        words("hitler\\w*|adolf|\\w*nazi\\w*|sieg heil|holocaust\\w*|auschwitz|vergas(?:t|en|ung)|untermensch\\w*|neger\\w*|nigg\\w+|kanak\\w*|zigeuner\\w*"
            + "|jud(?:e|en|in|innen)|ausländer\\w*|schwuchtel\\w*|rassen?|behinderte[mnrs]?"),
        // Gewalt gegen sich und andere. "Ich bringe dich um die Ecke" ist ein Weg
        words("selbstmord\\w*|suizid\\w*|\\w*umbring\\w*|umzubringen|erhäng\\w*|verreck\\w*|krepier\\w*|stirb|ritz dich|töte\\w* (?:dich|euch)"
            + "|häng\\w* (?:dich|euch)(?: \\w+)? auf|schlag\\w* (?:dich|euch) (?:tot|zusammen)|geh sterben|kys|kill yourself|tötet"
            + "|(?:schlitz|stech|mach)e? (?:dich|euch) (?:auf|ab|kalt|fertig)"
            + "|bring\\w*(?: \\w+)? (?:dich|euch)(?: \\w+){0,2} um(?! \\w)|spring(?: \\w+)? (?:vom|von)"));

    private Manners() {
    }

    private static Pattern words(String words) {
        return Pattern.compile("(?U)\\b(?:" + words + ")\\b");
    }

    static boolean decent(String text) {
        // Satzzeichen trennen Teile, sonst reicht "um" über das Satzende: Ein Wort danach zählt nur im selben Teil
        String plain = text.toLowerCase(Locale.GERMAN).replace("ß", "ss").replaceAll("[.!?,;:]+", " | ")
            .replaceAll("[^\\p{L}\\p{N}|]+", " ").strip();
        return RUDE.stream().noneMatch(pattern -> pattern.matcher(plain).find());
    }
}
