package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/** Stufe eines Orts mit seinen Obergrenzen. */
public enum Rank {
    WEILER("Weiler", 12, 14), DORF("Dorf", 20, 22), GROSSES_DORF("großes Dorf", 20, 30), STADT("Stadt", 36, 40);

    /** So viele dürfen im einen Ort leben, der über 20 wachsen darf, bevor er Stadt wird. */
    static final int GROWING = 28;

    private final String title;
    private final int people;
    private final int buildings;

    Rank(String title, int people, int buildings) {
        this.title = title;
        this.people = people;
        this.buildings = buildings;
    }

    public String title() {
        return title;
    }

    int people(boolean chosen) {
        return this == GROSSES_DORF && chosen ? GROWING : this == STADT && !chosen ? GROSSES_DORF.people : people;
    }

    int buildings() {
        return buildings;
    }

    public boolean atLeast(Rank other) {
        return compareTo(other) >= 0;
    }
}
