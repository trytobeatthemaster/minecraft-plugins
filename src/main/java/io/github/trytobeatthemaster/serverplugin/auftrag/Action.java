package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.function.UnaryOperator;

/** Was eine Figur in einem Schritt tut. Das Wie bleibt ihr überlassen: Weg, Tempo bei Gefahr, Haltung, eigene Art. */
public sealed interface Action {

    int LONGEST_TEXT = 140;
    double WIDEST = 48;
    int MOST_ITEMS = 64;

    enum Pace { SLOW, NORMAL, FAST }

    enum Gesture {
        WAVE("winken"), NOD("nicken"), SHAKE("kopfschütteln"), BOW("verbeugen"), CHEER("jubeln"), LAUGH("lachen"),
        CRY("weinen"), TREMBLE("zittern"), POINT("zeigen"), WORK("arbeiten"), DANCE("tanzen"), THINK("grübeln");

        private final String word;

        Gesture(String word) {
            this.word = word;
        }

        public String word() {
            return word;
        }
    }

    Skill skill();

    /** Derselbe Schritt mit ersetzten Zielen. */
    default Action with(UnaryOperator<Target> change) {
        return this;
    }

    record Go(Target to, Pace pace) implements Action {
        @Override
        public Skill skill() {
            return Skill.GO;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return new Go(change.apply(to), pace);
        }
    }

    record Follow(Target whom) implements Action {
        @Override
        public Skill skill() {
            return Skill.FOLLOW;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return new Follow(change.apply(whom));
        }
    }

    /** Geht voraus und wartet, wenn der andere zurückbleibt. Geschafft, wenn beide da sind. */
    record Lead(Target whom, Target to) implements Action {
        @Override
        public Skill skill() {
            return Skill.LEAD;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return new Lead(change.apply(whom), change.apply(to));
        }
    }

    record Guard(Target what, double radius) implements Action {
        public Guard {
            checkRadius(radius);
        }

        @Override
        public Skill skill() {
            return Skill.GUARD;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return new Guard(change.apply(what), radius);
        }
    }

    /** Bleibt, wo sie ist, und sieht sich um. Das muss jeder Körper können, auch ohne {@link Skill#STAY}. */
    record Stay() implements Action {
        @Override
        public Skill skill() {
            return Skill.STAY;
        }
    }

    /**
     * Geschafft, wenn der Satz lange genug zu lesen war.
     *
     * @param to null: alle in der Nähe
     */
    record Say(String text, Target to) implements Action {
        public Say {
            text = clean(text);
        }

        @Override
        public Skill skill() {
            return Skill.SAY;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return to == null ? this : new Say(text, change.apply(to));
        }
    }

    /**
     * Hält etwas sichtbar in der Hand, bis zum Ende des Auftrags. Nur Anzeige, der Gegenstand entsteht nie wirklich.
     *
     * @param item Kennung wie "lantern", leer für nichts
     */
    record Show(String item) implements Action {
        @Override
        public Skill skill() {
            return Skill.SHOW;
        }
    }

    record Gesticulate(Gesture gesture) implements Action {
        @Override
        public Skill skill() {
            return Skill.GESTURE;
        }
    }

    record Look(Target at) implements Action {
        @Override
        public Skill skill() {
            return Skill.LOOK;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return new Look(change.apply(at));
        }
    }

    /** Sucht sichtbar die Gegend ab. Findet selbst nichts, das entscheidet der Auftraggeber. */
    record Search(Target around, double radius) implements Action {
        public Search {
            checkRadius(radius);
        }

        @Override
        public Skill skill() {
            return Skill.SEARCH;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return new Search(change.apply(around), radius);
        }
    }

    /** Geschafft, sobald sie in Deckung ist. */
    record Hide(Target from) implements Action {
        @Override
        public Skill skill() {
            return Skill.HIDE;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return new Hide(change.apply(from));
        }
    }

    /** Geschafft, sobald sie weit genug weg ist. */
    record Flee(Target from) implements Action {
        @Override
        public Skill skill() {
            return Skill.FLEE;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return new Flee(change.apply(from));
        }
    }

    /** Stellt sich mit den anderen um einen Ort und schaut zur Mitte. */
    record Gather(Target around) implements Action {
        @Override
        public Skill skill() {
            return Skill.GATHER;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return new Gather(change.apply(around));
        }
    }

    /** Geschafft, wenn der andere besiegt ist. Dorfbewohner können das nie. */
    record Attack(Target whom) implements Action {
        @Override
        public Skill skill() {
            return Skill.ATTACK;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return new Attack(change.apply(whom));
        }
    }

    /**
     * Holt sichtbar etwas aus der Umgebung und trägt es danach bei sich. Woher und was dafür gerechnet wird, weiß der
     * Körper. Vorräte bucht der Auftraggeber, sobald der Schritt geschafft ist.
     *
     * @param what Kennung wie "oak_log" oder ein Vorrat wie "holz"
     */
    record Collect(String what, int amount, Target around) implements Action {
        public Collect {
            checkAmount(amount);
        }

        @Override
        public Skill skill() {
            return Skill.COLLECT;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return new Collect(what, amount, change.apply(around));
        }
    }

    /** Trägt etwas zum Ziel und legt es dort ab oder übergibt es. */
    record Bring(String what, int amount, Target to) implements Action {
        public Bring {
            checkAmount(amount);
        }

        @Override
        public Skill skill() {
            return Skill.BRING;
        }

        @Override
        public Action with(UnaryOperator<Target> change) {
            return new Bring(what, amount, change.apply(to));
        }
    }

    /**
     * Hilft auf einer laufenden Baustelle, bis alles steht. Blöcke setzt nur die Baustelle, nie die Figur.
     *
     * @param site Kennung der Baustelle
     */
    record Build(String site) implements Action {
        @Override
        public Skill skill() {
            return Skill.BUILD;
        }
    }

    /** Sagt Gruppe und Auftraggeber, dass sie so weit ist. Das erledigt {@link Run} ohne den Körper. */
    record Mark(String name) implements Action {
        @Override
        public Skill skill() {
            return Skill.MARK;
        }
    }

    /**
     * Prüft einen Satz, den eine Figur sagen soll. Die Zeichen der Ebenen setzt nur das Plugin, sonst sähe Geplauder
     * aus wie eine wichtige Meldung.
     */
    static String clean(String text) {
        String clean = text.replaceAll("[\\p{Cntrl}❄✦§]", " ").replaceAll("\\s+", " ").strip();
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("Der Satz ist leer.");
        }
        if (clean.length() > LONGEST_TEXT) {
            throw new IllegalArgumentException("Der Satz hat " + clean.length() + " Zeichen, höchstens " + LONGEST_TEXT
                + ". Teile ihn auf zwei Schritte auf.");
        }
        return clean;
    }

    private static void checkAmount(int amount) {
        if (amount < 1 || amount > MOST_ITEMS) {
            throw new IllegalArgumentException("Die Anzahl muss zwischen 1 und " + MOST_ITEMS + " liegen.");
        }
    }

    private static void checkRadius(double radius) {
        if (!(radius >= 1 && radius <= WIDEST)) {
            throw new IllegalArgumentException("Der Umkreis muss zwischen 1 und " + (int) WIDEST + " Blöcken liegen.");
        }
    }
}
