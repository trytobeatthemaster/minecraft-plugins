package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Ein Bauwerk, das wirklich steht. */
public final class Building {

    private int number;
    private String work;
    private int stage;
    int x;
    int z;
    /** Tag des letzten Richtfests */
    int built;
    /** Zusatz zum Namen, etwa "von Gerda". Leer, wenn es nur eins davon gibt */
    String name = "";
    /** Name kam über einen Anstoß, das geht nur einmal */
    boolean renamed;
    /** Harmloser Pfusch, leer wenn alles gerade ist */
    String flaw = "";
    /** Bis zu diesem Tag fällt es aus */
    int shutUntil = -1;
    int emptySince = -1;
    /** Verfallen: steht da, nützt aber nichts, bis es jemand herrichtet */
    boolean ruin;
    /** War einmal verfallen und wurde hergerichtet */
    boolean mended;
    /** Bauplatz im Stadtplan, 0 ohne */
    int lot;
    /** Vorhaben des Stadtentwurfs, die hier fertig wurden */
    List<String> intents = new ArrayList<>();
    List<UUID> builders = new ArrayList<>();

    @SuppressWarnings("unused")
    private Building() {
    }

    Building(int number, String work, int x, int z, int built) {
        this.number = number;
        this.work = work;
        this.x = x;
        this.z = z;
        this.built = built;
        stage = 1;
    }

    public int number() {
        return number;
    }

    public String work() {
        return work;
    }

    public int stage() {
        return stage;
    }

    public int x() {
        return x;
    }

    public int z() {
        return z;
    }

    public String name() {
        return name;
    }

    public String flaw() {
        return flaw;
    }

    public boolean ruin() {
        return ruin;
    }

    public boolean usable(long day) {
        return day >= shutUntil;
    }

    void raise() {
        stage++;
    }

    double distance(int x, int z) {
        return Math.hypot(this.x - x, this.z - z);
    }
}
