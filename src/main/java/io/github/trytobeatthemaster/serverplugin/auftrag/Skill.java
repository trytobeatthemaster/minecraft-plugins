package io.github.trytobeatthemaster.serverplugin.auftrag;

/** Was eine Figur können kann. Nicht jede kann alles, siehe {@link Sheet#skills}. */
public enum Skill {
    GO("geh", "geh <ziel> [langsam|eilig]", 60, false, true),
    FOLLOW("folge", "folge <wer>", 60, true, true),
    LEAD("führe", "führe <wer> nach <ziel>", 180, false, true),
    GUARD("bewache", "bewache <ziel> [blöcke]", 120, true, true),
    STAY("warte", "warte", 60, true, true),
    SAY("sag", "sag <text> oder sag zu <wer>: <text>", 8, false, false),
    SHOW("zeig", "zeig <gegenstand|nichts>", 5, false, false),
    GESTURE("geste", "geste <name>", 8, false, false),
    LOOK("schau", "schau <ziel>", 5, false, false),
    SEARCH("such", "such <ziel> [blöcke]", 40, false, false),
    HIDE("versteck", "versteck <vor wem>", 30, false, true),
    FLEE("flieh", "flieh <vor wem>", 20, false, true),
    GATHER("kreis", "kreis <ziel>", 40, false, true),
    ATTACK("angriff", "angriff <wer>", 60, false, false),
    COLLECT("sammle", "sammle <was> <anzahl> [bei <ziel>]", 240, false, true),
    BRING("bring", "bring <was> <anzahl> nach <ziel>", 120, false, true),
    BUILD("bau", "bau <baustelle>", 600, true, false),
    MARK("melde", "melde <marke>", 5, false, false);

    private final String word;
    private final String usage;
    private final int seconds;
    private final boolean endless;
    private final boolean essential;

    Skill(String word, String usage, int seconds, boolean endless, boolean essential) {
        this.word = word;
        this.usage = usage;
        this.seconds = seconds;
        this.endless = endless;
        this.essential = essential;
    }

    /** Wort in der Schreibweise von {@link Notation}. */
    public String word() {
        return word;
    }

    public String usage() {
        return usage;
    }

    /** Dauer, wenn der Schritt nichts anderes sagt. */
    public int seconds() {
        return seconds;
    }

    /** Kann beliebig lange dauern. Ohne Bedingung ist der Schritt spätestens geschafft, wenn seine Zeit um ist. */
    public boolean endless() {
        return endless;
    }

    /** Misslingt es, ergibt der Rest des Auftrags meist keinen Sinn mehr. */
    public boolean essential() {
        return essential;
    }
}
