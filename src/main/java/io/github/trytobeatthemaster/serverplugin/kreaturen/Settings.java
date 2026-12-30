package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.EnumMap;
import java.util.Map;
import org.bukkit.configuration.file.FileConfiguration;

/** Schalter aus config.yml, Abschnitt kreaturen. Fehlende Einträge kommen aus der mitgelieferten Datei. */
record Settings(boolean active, boolean bubbles, boolean villagers, boolean traders, boolean illagers, boolean golems,
                boolean festival, boolean raid, int raidChance, int limit, Map<Kind, Integer> frequency) {

    static Settings load(FileConfiguration config) {
        Map<Kind, Integer> frequency = new EnumMap<>(Kind.class);
        for (Kind kind : Kind.values()) {
            frequency.put(kind, Math.clamp(config.getInt("kreaturen.mobs." + kind.id()), 0, 100));
        }
        return new Settings(on(config, "aktiv"), on(config, "sprechblasen"), on(config, "dorfbewohner"),
            on(config, "haendler"), on(config, "illager"), on(config, "golems"), on(config, "fest"),
            on(config, "angriffswelle"), Math.clamp(config.getInt("kreaturen.angriffswelle-chance"), 0, 100),
            Math.clamp(config.getInt("kreaturen.obergrenze"), 0, 100), Map.copyOf(frequency));
    }

    private static boolean on(FileConfiguration config, String name) {
        return config.getBoolean("kreaturen." + name);
    }
}
