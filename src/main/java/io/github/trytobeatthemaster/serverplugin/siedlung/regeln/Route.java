package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/** Strecke zwischen zwei Orten. Wer oft geht, baut sie aus. */
public final class Route {

    static final int JOURNEYS_PER_STAGE = 5;
    static final int MOST = 3;

    private String one;
    private String other;
    int journeys;
    int stage;
    /** Haltung zueinander von -100 bis 100 */
    double relation = 10;

    @SuppressWarnings("unused")
    private Route() {
    }

    Route(String one, String other) {
        this.one = one;
        this.other = other;
    }

    boolean joins(String a, String b) {
        return one.equals(a) && other.equals(b) || one.equals(b) && other.equals(a);
    }

    public String one() {
        return one;
    }

    public String other() {
        return other;
    }

    public int stage() {
        return stage;
    }

    public double relation() {
        return relation;
    }
}
