package io.github.trytobeatthemaster.serverplugin.kreaturen;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** Laufender Baustein eines Ereignisses, siehe {@link io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Feature}. */
abstract class EventPart {

    protected final Stage stage;
    protected final GroupEvent event;

    EventPart(Stage stage, GroupEvent event) {
        this.stage = stage;
        this.event = event;
    }

    /** Jede Sekunde, seconds zählt ab dem Start des Bausteins. */
    void second(int seconds) {
    }

    /** Alle paar Ticks. */
    void step() {
    }

    /** Etwas fehlt, das nur ein Befehl wie /kill entfernt haben kann. */
    boolean broken() {
        return false;
    }

    /** Ein Spieler klickt eine Entität an. true, wenn sie zu diesem Baustein gehört. */
    boolean click(Entity entity, Player player) {
        return false;
    }

    /** finished: Das Ereignis ging bis hierher, sonst wurde es abgebrochen. */
    void stop(boolean finished) {
    }
}
