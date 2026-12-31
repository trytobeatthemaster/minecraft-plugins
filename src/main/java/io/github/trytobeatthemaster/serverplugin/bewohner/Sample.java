package io.github.trytobeatthemaster.serverplugin.bewohner;

import java.util.List;
import java.util.Locale;

/** Fertige Szenen zum Ausprobieren. Neues Beispiel: eine Zeile. {1}, {2}, {3} sind die Bewohner in der Nähe. */
enum Sample {
    BESUCH("Jemand kommt vorbei, wartet und führt dich nach Hause", 1,
        "{1}: zeig lantern ; geh spieler ; geste winken ; warte | bis angesprochen | höchstens 120 | sonst ende ; "
            + "sag Endlich! Ich dachte schon, du schaust nur so. ; führe spieler nach zuhause ; geste verbeugen ; sag Da wären wir."),
    SUCHTRUPP("Drei suchen etwas im Schnee, einer findet es", 3,
        "finder={1},{2},{3}: such spieler 12 | höchstens 90 ; geste jubeln ; sag Ich hab's! Nein. Doch! ; melde gefunden // "
            + "helfer?={2},{3}: such spieler 16 | bis marke gefunden | höchstens 120 ; geh rolle:finder eilig ; geste nicken // "
            + "zweifler?={3}: folge rolle:helfer | bis marke gefunden | höchstens 120 ; sag Das ist ein Stein. ; geste kopfschütteln"),
    AUFFUEHRUNG("Drei führen ein sehr kurzes Theaterstück auf", 3,
        "held={1},{2},{3}: kreis spieler ; melde da ; warte | bis alle da | höchstens 60 | sonst weiter ; geste verbeugen ; "
            + "sag Wir spielen: Der Schneemann, der nicht schmelzen wollte. ; melde eins ; warte | bis marke zwei | höchstens 20 | sonst weiter ; "
            + "geste zittern ; sag Mir wird so warm ums Herz! ; melde drei ; geste verbeugen // "
            + "sonne={2},{3}: kreis spieler ; melde da ; warte | bis marke eins | höchstens 90 | sonst ende ; zeig glowstone ; geste tanzen ; "
            + "sag Ich bin die Sonne. Ich meine es nur gut. ; melde zwei ; warte | bis marke drei | höchstens 30 | sonst weiter ; geste verbeugen // "
            + "publikum?={3}: kreis spieler ; melde da ; warte | bis marke drei | höchstens 120 | sonst weiter ; geste jubeln ; "
            + "sag Zugabe! Oder lieber Suppe."),
    WACHE("Zwei bewachen dich eine Minute lang", 2,
        "wache={1},{2}: zeig bell ; bewache spieler 9 | höchstens 60 ; sag Alles ruhig. Fast zu ruhig. // "
            + "späher?={2}: folge spieler | höchstens 60 ; schau spieler ; geste nicken"),
    VERSTECKEN("Einer versteckt sich vor dir, bis du ihn findest", 1,
        "{1}: versteck spieler ; warte | bis nah spieler 3 oder angesprochen | höchstens 120 | sonst weiter ; geste lachen ; "
            + "sag Du hast geschummelt! Ich saß ganz still.");

    private final String about;
    private final int people;
    private final String text;

    Sample(String about, int people, String text) {
        this.about = about;
        this.people = people;
        this.text = text;
    }

    String word() {
        return this == AUFFUEHRUNG ? "aufführung" : name().toLowerCase(Locale.ROOT);
    }

    String about() {
        return about;
    }

    int people() {
        return people;
    }

    /** @param cast Kennungen, mindestens {@link #people} */
    String text(List<String> cast) {
        String result = text;
        for (int i = 0; i < people; i++) {
            result = result.replace("{" + (i + 1) + "}", cast.get(i));
        }
        return result;
    }
}
