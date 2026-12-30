package io.github.trytobeatthemaster.serverplugin.rennen;

import java.io.File;
import java.io.IOException;
import java.util.logging.Level;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

/** Bestzeit je Strecke, gespeichert in rennrekorde.yml. */
final class Records {

    private final Plugin plugin;
    private final File file;
    private final YamlConfiguration yaml;

    Records(Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "rennrekorde.yml");
        this.yaml = YamlConfiguration.loadConfiguration(file);
    }

    /** Trägt die Zeit ein, wenn sie besser ist als der bisherige Rekord. */
    boolean submit(Track track, String name, int ticks) {
        if (yaml.contains(track.id) && yaml.getInt(track.id + ".ticks") <= ticks) {
            return false;
        }
        yaml.set(track.id + ".ticks", ticks);
        yaml.set(track.id + ".name", name);
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Streckenrekord nicht gespeichert", e);
        }
        return true;
    }

    String describe(Track track) {
        return yaml.contains(track.id)
            ? "Rekord: " + time(yaml.getInt(track.id + ".ticks")) + " von " + yaml.getString(track.id + ".name")
            : "Noch kein Rekord";
    }

    static String time(int ticks) {
        int hundredths = Math.max(0, ticks) * 5;
        return "%d:%02d,%02d".formatted(hundredths / 6000, hundredths / 100 % 60, hundredths % 100);
    }
}
