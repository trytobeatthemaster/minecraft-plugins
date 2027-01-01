package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.util.Locale;
import java.util.Optional;

/** Gebäudeart. Neue Bauanleitungen sagen damit, wozu sie dienen, ohne dass der Rat sie kennen muss. */
public enum Craft {
    HAUS, FELDHOF, STEG, SCHAEFEREI, HOLZPLATZ, STEINBRUCH, STOLLEN, BACKHAUS, SCHMIEDE, LAGER, MARKT, STUBE, BRUNNEN,
    LATERNEN, WEG, WACHTURM, MAUER, SCHMUCK, BESONDERES, WAHRZEICHEN, GEWERBE, HAFENANLAGE;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Craft> find(String id) {
        for (Craft craft : values()) {
            if (craft.id().equals(id)) {
                return Optional.of(craft);
            }
        }
        return Optional.empty();
    }
}
