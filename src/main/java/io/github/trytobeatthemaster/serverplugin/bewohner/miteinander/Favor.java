package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import java.util.Locale;
import java.util.UUID;

/**
 * Bitte eines Bewohners an die Spieler. Wird gespeichert, Feldnamen nie umbenennen. Geändert wird sie nur vom
 * {@link FavorBook}.
 */
public final class Favor {

    /** Was er möchte. Kennungen stehen in der Datei, nie umbenennen. */
    public enum Kind {
        /** Bringt mir etwas */
        WARE(4, false),
        SCHOENES(4, false),
        BOTSCHAFT(4, false),
        BEGLEITEN(8, true),
        KIND(8, true),
        GOLEM(4, false),
        WACHE(8, true),
        FRIEDEN(8, true);

        private final int taler;
        private final boolean big;

        Kind(int taler, boolean big) {
            this.taler = taler;
            this.big = big;
        }

        int taler() {
            return taler;
        }

        /** Kostet Zeit und bringt deshalb etwas mehr. */
        boolean big() {
            return big;
        }

        /** Teil der Anlässe im Antwortbuch. */
        String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        boolean goods() {
            return this == WARE || this == SCHOENES;
        }
    }

    Kind kind;
    UUID resident;
    String residentName;
    /** Dorfzeit */
    long since;
    long until;
    /** Material in Minecraft-Schreibweise */
    String item;
    int amount;
    /** "8 Kohle", "zur Glocke" */
    String label;
    UUID other;
    String otherName;
    Point goal;
    /** null, solange niemand zugesagt hat */
    UUID player;
    /** Alles getan, es fehlt nur noch der Dank */
    boolean done;
    /** Bei Kindern: schon gefunden. Beim Wachehalten: Sekunden */
    int progress;

    // Für das Laden
    @SuppressWarnings("unused")
    private Favor() {
    }

    Favor(Kind kind, UUID resident, String residentName) {
        this.kind = kind;
        this.resident = resident;
        this.residentName = residentName;
    }

    public Kind kind() {
        return kind;
    }

    public UUID resident() {
        return resident;
    }

    public String residentName() {
        return residentName;
    }

    public boolean isAccepted() {
        return player != null;
    }

    public UUID player() {
        return player;
    }

    public boolean isDone() {
        return done;
    }

    /** In einem Satz, für die Liste. */
    public String summary() {
        return done ? "Erledigt. Sprich " + residentName + " an, dann bekommst du deinen Dank." : switch (kind) {
            case WARE, SCHOENES -> "Bring " + label + ".";
            case BOTSCHAFT -> "Richte " + otherName + " etwas aus.";
            case BEGLEITEN -> "Geh ein Stück mit. " + residentName + " kennt den Weg.";
            case KIND -> progress == 0 ? "Finde " + otherName + " in der Nähe des Dorfes. Es kichert." : "Bring " + otherName + " heim.";
            case GOLEM -> "Repariere den Golem mit einem Eisenbarren.";
            case WACHE -> "Bleib in der Nähe, wenn es dunkel wird.";
            case FRIEDEN -> "Rede mit " + otherName + " und stifte Frieden.";
        };
    }

    boolean valid() {
        return kind != null && resident != null && residentName != null && (!kind.goods() || item != null && amount > 0);
    }
}
