package io.github.trytobeatthemaster.serverplugin.hausbau;

import java.util.Locale;

/** Himmelsrichtung. Norden ist -z. */
public enum Side {
    NORTH(0, -1), EAST(1, 0), SOUTH(0, 1), WEST(-1, 0);

    public final int dx;
    public final int dz;

    Side(int dx, int dz) {
        this.dx = dx;
        this.dz = dz;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Side opposite() {
        return turn(2);
    }

    /** Vierteldrehungen im Uhrzeigersinn, von oben gesehen. */
    public Side turn(int quarters) {
        return values()[Math.floorMod(ordinal() + quarters, 4)];
    }

    /** Eine Wand auf dieser Seite läuft entlang x. */
    boolean wallAlongX() {
        return dx == 0;
    }
}
