package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.Locale;
import java.util.Optional;

/** Wo ein Bau hingehört. Entwurf, Bauplatz und Katalog benutzen dieselben Wörter. */
public enum Spot {
    WASSERKANTE, PLATZFRONT, ECKE, ZEILE, LOCKER, RAND, HOEHE,
    /** Ein Stück einer Anlage wie Kai oder Wall: Der Plan legt die Stelle fest. Es rückt nicht, braucht keine Tür, und Wege führen hindurch */
    ANLAGE;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Spot> find(String id) {
        for (Spot spot : values()) {
            if (spot.id().equals(id)) {
                return Optional.of(spot);
            }
        }
        return Optional.empty();
    }
}
