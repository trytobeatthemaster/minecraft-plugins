package io.github.trytobeatthemaster.serverplugin.bewohner.sprache;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Wer keine freien Antworten möchte, mit /bewohner ki aus. Steht am Spieler und übersteht so Neustart und Update. */
public final class OptOut {

    private final NamespacedKey key;

    public OptOut(JavaPlugin plugin) {
        key = new NamespacedKey(plugin, "ki_reden_aus");
    }

    public boolean has(Player player) {
        return player.getPersistentDataContainer().has(key, PersistentDataType.BOOLEAN);
    }

    public void set(Player player, boolean out) {
        if (out) {
            player.getPersistentDataContainer().set(key, PersistentDataType.BOOLEAN, true);
        } else {
            player.getPersistentDataContainer().remove(key);
        }
    }
}
