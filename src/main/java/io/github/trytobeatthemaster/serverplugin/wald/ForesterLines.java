package io.github.trytobeatthemaster.serverplugin.wald;

import java.util.List;
import java.util.random.RandomGenerator;

/** Was der Förster sagt. Höchstens 60 Zeichen, damit es in eine Sprechblase passt. */
final class ForesterLines {

    /** Diese Regel erklärt er jedem zuerst. */
    static final String RULE = "Steht Gebautes oder eine Fackel am Stumpf, lasse ich ihn.";
    static final String WANTED = "Ich hätte Zeit. Ein Schild „Förster“ am Stamm genügt.";
    static final String CHEST = "Setzlinge in der Kiste. Jemand denkt mit.";
    static final List<String> HIRED = List.of("Förster also. Bäume widersprechen wenigstens nicht.",
        "Gut. Aber ich pflanze nur, gefällt wird woanders.");
    static final List<String> PLANTED = List.of("Einer weg, einer hin. Mehr ist Wald nicht.", "So. Und jetzt bitte nicht drauftreten.",
        "Tief gesetzt, gerade gesetzt, fertig.", "Den siehst du in ein paar Tagen wieder.",
        "Der sieht jetzt nach nichts aus. Das kommt noch.", "Schatten bestellt. Lieferung dauert.");
    static final List<String> LEFT = List.of("Hier wird gebaut. Dann eben kein Baum.", "Da steht schon etwas. Ich habe nichts gesehen.");
    static final List<String> TALK = List.of("Ich fälle nichts. Einer muss ja anders sein.", "Setzlinge gern in die Kiste an meiner Stelle.",
        "Vier Setzlinge im Quadrat. Dann wird es ein großer.", "Ein ruhiger Beruf. Bis die Axt kommt.");
    static final int MAX_LENGTH = 60;

    private ForesterLines() {
    }

    static String pick(List<String> lines, RandomGenerator random) {
        return lines.get(random.nextInt(lines.size()));
    }

    static String status(int stumps) {
        return switch (stumps) {
            case 0 -> "Kein Stumpf im Revier. Verdächtig ruhig.";
            case 1 -> "Ein Stumpf steht noch aus. Kommt dran.";
            default -> stumps + " Stümpfe stehen noch aus. Eins nach dem anderen.";
        };
    }
}
