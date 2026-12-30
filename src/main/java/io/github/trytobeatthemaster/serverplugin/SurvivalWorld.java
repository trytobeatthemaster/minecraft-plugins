package io.github.trytobeatthemaster.serverplugin;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

/**
 * Die Welt, in der Geschichte, Dorfleben und alles spielt, was Fortschritt bringt.
 *
 * @param name aus der Einstellung survival-welt, leer für die Hauptwelt des Servers
 */
public record SurvivalWorld(String name) {

    public static SurvivalWorld load(ConfigurationSection config) {
        return new SurvivalWorld(config.getString("survival-welt", "").strip());
    }

    /** Nether und Ende sind eigene Welten und zählen nicht dazu. */
    public boolean is(World world) {
        return name.isEmpty() ? world.equals(Bukkit.getWorlds().getFirst()) : world.getName().equals(name);
    }

    /** Spielt wirklich und probiert nicht nur aus. Nur das darf Geschichte, Belohnungen und Ruf verändern. */
    public boolean isRealPlay(Player player) {
        return is(player.getWorld())
            && (player.getGameMode() == GameMode.SURVIVAL || player.getGameMode() == GameMode.ADVENTURE);
    }
}
