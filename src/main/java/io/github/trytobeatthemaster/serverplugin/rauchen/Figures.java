package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Wer welche der vier Figuren aus sprueche.csv ist. Sie passt zum Beruf, im selben Dorf kommt jede möglichst gleich oft
 * vor, und sie bleibt, bis der Beruf nicht mehr passt.
 */
final class Figures {

    private static final int VILLAGE = 48;
    private static final int CRAFTSMAN = 1;
    private static final int GOSSIP = 2;
    private static final int ANGLER = 3;
    private static final int WATCHMAN = 4;

    static final String KEY = "raucherfigur";

    private final NamespacedKey key;

    Figures(Plugin plugin) {
        key = new NamespacedKey(plugin, KEY);
    }

    int of(Villager villager) {
        List<Integer> fitting = fitting(villager.getProfession().getKey().getKey());
        int known = stored(villager);
        if (fitting.contains(known)) {
            return known;
        }
        int figure = choose(fitting, villager.getWorld().getNearbyEntitiesByType(Villager.class, villager.getLocation(),
            VILLAGE, other -> !other.equals(villager)).stream().map(this::stored).toList());
        villager.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, figure);
        return figure;
    }

    private int stored(Villager villager) {
        return villager.getPersistentDataContainer().getOrDefault(key, PersistentDataType.INTEGER, 0);
    }

    /** Welche Figuren zu einem Beruf passen, die beste zuerst. */
    static List<Integer> fitting(String profession) {
        return switch (profession) {
            case "armorer", "weaponsmith", "toolsmith", "mason" -> List.of(CRAFTSMAN);
            case "leatherworker", "fletcher" -> List.of(CRAFTSMAN, GOSSIP);
            case "fisherman" -> List.of(ANGLER);
            case "librarian", "cartographer", "cleric" -> List.of(WATCHMAN);
            case "nitwit" -> List.of(ANGLER, CRAFTSMAN);
            case "none" -> List.of(CRAFTSMAN, GOSSIP, ANGLER, WATCHMAN);
            default -> List.of(GOSSIP, ANGLER, WATCHMAN);
        };
    }

    /** Die passende, die es in der Nachbarschaft am seltensten gibt. */
    static int choose(List<Integer> fitting, Collection<Integer> neighbours) {
        return fitting.stream().min(Comparator.comparingInt(figure -> Collections.frequency(neighbours, figure))).orElseThrow();
    }
}
