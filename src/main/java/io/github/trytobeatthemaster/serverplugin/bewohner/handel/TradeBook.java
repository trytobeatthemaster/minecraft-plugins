package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Geschätzte Vorräte und was jeder Spieler am Dorftag schon gehandelt hat. Wird mit dem Dorf gespeichert, Feldnamen nie
 * umbenennen. Ändern lässt sich hier nur etwas mit einem {@link Actor}, beim Ausprobieren also nie.
 */
public final class TradeBook {

    static final int DEALS_PER_DAY = 4;
    /** Danach weiß niemand mehr, was hier einmal lag */
    private static final int FORGOTTEN_DAYS = 60;

    /** Vorrat eines Dorfs. day: bis dahin ist er fortgeschrieben */
    static final class Shelf {
        int day;
        Map<Good, Integer> usual = new EnumMap<>(Good.class);
        Map<Good, Integer> loads = new EnumMap<>(Good.class);
    }

    /** Dorftag eines Spielers. asked: wen er heute um einen besseren Preis gebeten hat, soft: wer nachgab */
    private static final class Day {
        int day;
        Map<String, Integer> deals = new HashMap<>();
        Set<UUID> asked = new HashSet<>();
        Set<UUID> soft = new HashSet<>();
        Map<UUID, String> fetched = new HashMap<>();
    }

    private Map<String, Shelf> shelves = new HashMap<>();
    private Map<UUID, Day> days = new HashMap<>();

    Map<String, Shelf> shelves() {
        return shelves;
    }

    int left(UUID player, String village, int today) {
        Day day = days.get(player);
        return day == null || day.day != today ? DEALS_PER_DAY : Math.max(0, DEALS_PER_DAY - day.deals.getOrDefault(village, 0));
    }

    void dealt(Actor player, String village, int today) {
        day(player, today).deals.merge(village, 1, Integer::sum);
    }

    boolean asked(UUID player, UUID villager, int today) {
        Day day = days.get(player);
        return day != null && day.day == today && day.asked.contains(villager);
    }

    boolean soft(UUID player, UUID villager, int today) {
        Day day = days.get(player);
        return day != null && day.day == today && day.soft.contains(villager);
    }

    void ask(Actor player, UUID villager, boolean softened, int today) {
        Day day = day(player, today);
        day.asked.add(villager);
        if (softened) {
            day.soft.add(villager);
        }
    }

    String fetched(UUID player, UUID villager, int today) {
        Day day = days.get(player);
        return day != null && day.day == today ? day.fetched.get(villager) : null;
    }

    boolean fetch(Actor player, UUID villager, Wares.Ware ware, int today) {
        return day(player, today).fetched.putIfAbsent(villager, ware.item()) == null;
    }

    private Day day(Actor player, int today) {
        Day day = days.get(player.id());
        if (day == null || day.day != today) {
            day = new Day();
            day.day = today;
            days.put(player.id(), day);
        }
        return day;
    }

    /** Nach dem Laden: Fehlendes ergänzen, Uraltes vergessen. */
    public void repair(int today) {
        shelves = shelves == null ? new HashMap<>() : new HashMap<>(shelves);
        shelves.values().removeIf(shelf -> shelf == null || shelf.usual == null || shelf.loads == null
            || shelf.day < today - FORGOTTEN_DAYS);
        // Ein Gut, das es nicht mehr gibt, liest Gson als null
        shelves.values().forEach(shelf -> {
            shelf.usual = clean(shelf.usual);
            shelf.loads = clean(shelf.loads);
        });
        days = days == null ? new HashMap<>() : new HashMap<>(days);
        days.values().removeIf(day -> day == null || day.day != today || day.deals == null || day.asked == null || day.soft == null);
        days.values().forEach(day -> {
            if (day.fetched == null) {
                day.fetched = new HashMap<>();
            }
        });
    }

    private static Map<Good, Integer> clean(Map<Good, Integer> loads) {
        Map<Good, Integer> clean = new EnumMap<>(Good.class);
        loads.forEach((good, amount) -> {
            if (good != null && amount != null) {
                clean.put(good, Math.max(0, amount));
            }
        });
        return clean;
    }
}
