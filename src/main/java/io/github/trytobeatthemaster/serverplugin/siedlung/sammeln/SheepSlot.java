package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import java.util.UUID;

/** Ein fehlendes Schaf bekommt erst nach drei Dorftagen einen Nachfolger. */
record SheepSlot(UUID id, int missing) {
    static final int SIZE = 3;

    SheepSlot seen(boolean here, int day) {
        return new SheepSlot(id, here ? -1 : missing < 0 ? day : missing);
    }

    boolean replace(int day) {
        return missing >= 0 && day - missing >= 3;
    }

    static boolean wool(int sheared, int day) {
        return day > sheared;
    }
}
