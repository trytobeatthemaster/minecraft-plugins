package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.List;
import java.util.random.RandomGenerator;

/** Alles, was Figuren sagen, nach Anlass sortiert. Höchstens 60 Zeichen, damit es in eine Sprechblase passt. */
enum Line {
    EVERYDAY("Kalt heute. Gestern auch. Morgen wohl auch.", "Ich habe nur kurz den Teig probiert. Alles.",
        "Mein Nachbar singt wieder. Bitte hilf mir.", "Hast du auch Socken bekommen?",
        "Der Golem mag dich. Glaube ich."),
    THANKS("Das war knapp! Hier, frisch gebacken.", "Du bekommst den Keks ohne Delle.",
        "Ich hatte alles im Griff. Fast.", "Danke! Sag es nicht dem Golem."),
    SNOWBALL("Na warte!", "Das zählt nicht, ich hab geblinzelt!", "Frau Müller, Verstärkung!",
        "Treffer! Hast du das gesehen?"),
    ALARM("Die Bande! Versteckt die Plätzchen!", "Golem! Go-lem!", "Ich bin nicht da!",
        "Nicht schon wieder die Deko!"),
    TRADER_HELLO("Beste Ware! Fast nichts davon gestohlen.", "Umtausch nur bei Vollmond."),
    TRADER_RUMOR("Psst. Ich weiß da einen Ort."),
    TRADER_NO_RUMOR("Heute keine Gerüchte. Nicht mal erfundene."),
    TRADER_CHEAPER("Feilschen? Mein Herz! Na gut.", "So billig? Da weint mein Lama."),
    TRADER_SAME("Für dich nur heute: der übliche Preis."),
    TRADER_DEARER("Feilschen kostet extra. Steht im Kleingedruckten."),
    TRADER_AGAIN("Noch mal feilschen? Mein Lama guckt schon."),
    GANG("Halt! Geschenkekontrolle!", "Ich mach das nur bis Januar.", "Überstunden zahlt der König nie."),
    GANG_RETREAT("Rückzug! Ich hab Rücken!"),
    CAPTAIN("Im Namen des Königs: Schleifen her!", "Links herum! Das andere Links!",
        "Das steht so nicht im Dienstplan."),
    CAPTAIN_DROPPED("Wer hat das Paket fallen lassen?"),
    CAPTAIN_LEAVES("Ihr hört von unserem Schriftführer!"),
    ELF("Pause? Kenne ich nur vom Hörensagen.", "Nicht anfassen, der Lack ist frisch.",
        "Drei Listen, und auf keiner stehe ich.", "Sieben Rentiere. Es müssten acht sein.",
        "Wenn ein Paket knurrt: nicht schütteln."),
    SANTA("Ho ho ho! Moment, falscher Zettel.", "Der Schlitten steht im Halteverbot.",
        "Warst du brav? Ich frage nur der Form halber.", "Klirr mag keine Socken. Wer konnte das ahnen?",
        "Nimm einen Keks. Nimm zwei."),
    GOLEM("Rumms.", "Rumms?", "Rumms!", "(nickt sehr langsam)");

    static final int MAX_LENGTH = 60;

    private final List<String> texts;

    Line(String... texts) {
        this.texts = List.of(texts);
    }

    List<String> texts() {
        return texts;
    }

    /** Zufällige Zeile, aber nie zweimal hintereinander dieselbe, solange es eine Auswahl gibt. */
    String pick(String last, RandomGenerator random) {
        List<String> choice = texts.size() == 1 ? texts : texts.stream().filter(text -> !text.equals(last)).toList();
        return choice.get(random.nextInt(choice.size()));
    }
}
