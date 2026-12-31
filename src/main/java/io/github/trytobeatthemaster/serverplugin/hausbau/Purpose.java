package io.github.trytobeatthemaster.serverplugin.hausbau;

import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/** Wozu ein Haus dient. Daraus folgen Größe, Baukörper und Einrichtung. */
public enum Purpose {
    WOHNHAUS("Wohnhaus"), LADEN("Laden"), WERKSTATT("Werkstatt"), SCHMIEDE("Schmiede"), BAECKEREI("Bäckerei"),
    GASTHAUS("Gasthaus"), LAGER("Lagerhaus"), HAFENHAUS("Hafenhaus"), TURMHAUS("Turmhaus"), RATHAUS("Rathaus"),
    KAPELLE("Kapelle");

    public final String title;

    Purpose(String title) {
        this.title = title;
    }

    /** Große Säle, breiter gebaut und von Anfang an stattlicher. */
    boolean isHall() {
        return this == GASTHAUS || this == RATHAUS || this == KAPELLE;
    }

    /** Feuer oder schwere Lasten, da mauert man das Erdgeschoss. */
    boolean isSolid() {
        return this == SCHMIEDE || this == LAGER || this == KAPELLE;
    }

    /** Lager und Kapelle stehen mit dem Giebel zur Straße. */
    boolean showsGable() {
        return this == LAGER || this == KAPELLE || this == HAFENHAUS;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Optional<Purpose> byId(String id) {
        return Stream.of(values()).filter(purpose -> purpose.id().equalsIgnoreCase(id) || purpose.title.equalsIgnoreCase(id)).findFirst();
    }
}
