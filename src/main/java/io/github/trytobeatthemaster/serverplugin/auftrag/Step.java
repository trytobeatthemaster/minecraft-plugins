package io.github.trytobeatthemaster.serverplugin.auftrag;

/**
 * Ein Schritt. Mit Bedingung dauert er, bis sie stimmt, auch wenn die Figur früher fertig ist oder noch unterwegs.
 *
 * @param until     null: bis die Handlung fertig ist
 * @param seconds   spätestens dann ist Schluss. Pausen der Figur zählen nicht mit
 * @param otherwise was gilt, wenn er misslingt oder die Bedingung bis dahin nicht stimmt
 */
public record Step(Action action, Condition until, int seconds, Otherwise otherwise) {

    public static final int LONGEST = Assignment.LONGEST;

    public enum Otherwise {
        /** Der Auftrag ist gescheitert. */
        GIVE_UP,
        /** Weiter mit dem nächsten Schritt. */
        GO_ON
    }

    public Step {
        if (seconds < 1 || seconds > LONGEST) {
            throw new IllegalArgumentException("Ein Schritt dauert 1 bis " + LONGEST + " Sekunden, nicht " + seconds + ".");
        }
    }

    public static Step of(Action action) {
        return until(action, null);
    }

    public static Step until(Action action, Condition until) {
        Skill skill = action.skill();
        return new Step(action, until, until == null ? skill.seconds() : Math.max(60, skill.seconds()),
            skill.essential() || until != null ? Otherwise.GIVE_UP : Otherwise.GO_ON);
    }
}
