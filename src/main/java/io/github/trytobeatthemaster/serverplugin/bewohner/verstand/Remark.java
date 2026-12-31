package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;

/** Was einem Bewohner unterwegs von selbst herausrutscht. Neuer Satz: eine Zeile. Höchstens 60 Zeichen. */
public enum Remark {
    /** Der Gast bleibt zurück */
    CALL(List.of("Kommst du?", "Hier entlang!", "Ich warte. Aber nicht ewig."),
        List.of("Meine Suppe kommt schneller voran als du!", "Soll ich dich ziehen?")),
    /** Er holt den Gast ab */
    FETCH(List.of("Da bist du ja. Weiter!", "Nicht verlaufen, bitte."),
        List.of("Gefunden! Jetzt bist du dran mit Verstecken.")),
    LOST_WAY(List.of("Hier komme ich nicht weiter.", "Der Weg war gestern noch da."),
        List.of("Wer hat hier eine Wand hingestellt?")),
    ENEMY(List.of("Vorsicht! Da ist einer!", "Da drüben! Pass auf!"),
        List.of("Der da sieht nicht nach Plätzchen aus!")),
    CALM(List.of("Ist es weg?", "Gut. Weiter geht's."), List.of("Habt ihr gesehen, wie tapfer ich war?")),
    TOO_FAR(List.of("Weiter gehe ich nicht. Wer füttert sonst den Ofen?", "Bis hierhin. Ab da ist Ausland."),
        List.of("Noch ein Schritt, und ich brauche einen Reisepass."));

    private final List<String> plain;
    private final List<String> silly;

    Remark(List<String> plain, List<String> silly) {
        this.plain = plain;
        this.silly = silly;
    }

    public String line(Mind who, RandomGenerator random) {
        List<String> lines = who.traits().get(Trait.ALBERN) > 0 && random.nextBoolean() ? silly : plain;
        return lines.get(random.nextInt(lines.size()));
    }

    List<String> all() {
        return Stream.concat(plain.stream(), silly.stream()).toList();
    }
}
