package io.github.trytobeatthemaster.serverplugin.auftrag;

import java.util.UUID;

/** Worauf sich ein Schritt oder eine Bedingung bezieht. */
public sealed interface Target {

    /** Die Figur selbst */
    Target SELF = new Self();
    /** Wer die Figur in diesem Auftrag zuletzt angesprochen hat, sonst der nächste Spieler, der wirklich spielt */
    Target PLAYER = new AnyPlayer();
    /** Bett, Posten oder die Stelle, an der die Figur aufgetaucht ist */
    Target HOME = new Home();

    /** So steht das Ziel in Meldungen. */
    String label();

    record Self() implements Target {
        @Override
        public String label() {
            return "ich";
        }
    }

    record AnyPlayer() implements Target {
        @Override
        public String label() {
            return "spieler";
        }
    }

    record Home() implements Target {
        @Override
        public String label() {
            return "zuhause";
        }
    }

    /** Fester Ort. */
    record Place(String label, Spot spot) implements Target {
    }

    /** Ein bestimmter Spieler oder eine Figur, bewegt sich also. */
    record Being(String label, UUID id) implements Target {
    }

    /** Wer in der Gruppe gerade diese Rolle hat. Körper bekommen das nie zu sehen, {@link Run} setzt die Figur ein. */
    record InRole(String role) implements Target {
        @Override
        public String label() {
            return "rolle:" + role;
        }
    }
}
