package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/** Ein Anstoß von außen. Er kann fehlen, zu spät kommen oder Unsinn sein, das Regelwerk läuft trotzdem. */
public sealed interface Nudge {

    String place();

    Source source();

    String why();

    /** Antwort auf eine offene Frage. */
    record Choose(String place, Source source, String why, String question, String option) implements Nudge { }

    /** Bessere Worte. {@code text} ist "chronik:12" oder "bau:7". */
    record Word(String place, Source source, String why, String text, String wording) implements Nudge { }

    /** Ein Strich zählt eine Weile mehr oder weniger. */
    record Weigh(String place, Source source, String why, Lack lack, double factor) implements Nudge { }

    /** Tritt an die Stelle des letzten Antrags, sofern der nicht drängt. Abgestimmt wird wie immer. */
    record Propose(String place, Source source, String why, String work) implements Nudge { }

    /** Bestimmt ein Vorhaben. Es steht vorn, der Rat streitet nur noch über den Platz. */
    record Order(String place, Source source, String why, String work) implements Nudge { }

    /** Löst einen Faden aus. */
    record Begin(String place, Source source, String why, String strand) implements Nudge { }
}
