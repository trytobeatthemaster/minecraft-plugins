package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Trait;
import java.util.List;
import java.util.UUID;

/** Ein Faden: Vorzeichen, Gelegenheit, Folge, Merkzeichen. Fortsetzungen sind nie fest verdrahtet. */
abstract class Strand {

    enum Grade { ABGEWEHRT, GLIMPFLICH, TEUER }

    private static final int ECHO_DAYS = 45;

    private final String id;
    private final List<Trace.Kind> echoes;

    Strand(String id, Trace.Kind... echoes) {
        this.id = id;
        this.echoes = List.of(echoes);
    }

    String id() {
        return id;
    }

    boolean setback() {
        return false;
    }

    abstract boolean possible(Today today);

    /** Beteiligte und Ausgang nach Regeln. false, wenn sich niemand dafür findet. */
    boolean cast(Today today, Tale tale) {
        Today.Person one = today.best(person -> true, person -> today.roll(person, id));
        tale.one = one == null ? null : one.id();
        return one != null;
    }

    /** Die zwei guten Antworten, leer wenn es nichts zu entscheiden gibt. */
    List<String> motives() {
        return List.of();
    }

    /** Vorkehrungen aus Bau, Vorrat und Miteinander. Nur Rückschläge haben welche. */
    List<Boolean> guards(Today today) {
        return List.of();
    }

    /** Bauten, die davor schützen. */
    List<Craft> remedies() {
        return List.of();
    }

    /** Folge für den Ort samt Satz. Liefert die Kennung des Ausgangs. */
    abstract String end(Today today, Tale tale, Grade grade);

    /** Nur in einer Jahreszeit möglich und deshalb dann bevorzugt. */
    boolean seasonal() {
        return false;
    }

    boolean echoes(Today today) {
        return echoes.stream().anyMatch(kind -> today.place.lately(kind, today.day, ECHO_DAYS));
    }

    // ----------------------------------------------------- gemeinsames Handwerk

    static Today.Person most(Today today, Trait trait, int sign, UUID except) {
        return today.best(person -> !person.id().equals(except), person -> sign * person.trait(trait)
            + today.roll(person, "besetzung" + trait));
    }

    static Today.Person rival(Today today, UUID one) {
        return today.best(person -> !person.id().equals(one), person -> -today.bond(one, person.id())
            + today.roll(person, "gegenüber"));
    }

    static Today.Person friend(Today today, UUID one) {
        return today.best(person -> !person.id().equals(one), person -> today.bond(one, person.id())
            + today.roll(person, "gegenüber"));
    }

    /** Neigung des ganzen Orts: über null überwiegt diese Eigenschaft. */
    static boolean leaning(Today today, Trait trait, String purpose) {
        return today.adults().stream().mapToInt(person -> person.trait(trait)).average().orElse(0)
            + 1.6 * today.luck.roll(purpose) - 0.8 > 0;
    }

    static void cheer(Today today, int fun) {
        today.everyone().forEach(id -> today.folk.felt(id, Need.SPASS, fun));
    }

    void tell(Today today, Tale tale, String outcome) {
        today.narrator.write(true, "faden." + id + "." + outcome);
    }
}
