package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.geld.Purse;
import io.github.trytobeatthemaster.serverplugin.geld.Source;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Taler für jede Sorte Bauwerk und Fundstück, die ein Spieler zum ersten Mal entdeckt. */
public final class Discoveries {

    private static final int INTERVAL = 40;
    private static final long PER_TREASURE = 10;
    private static final long PER_BUILDING = 15;
    private static final int DEPTH = 6;
    private static final int HEIGHT = 50;

    private record Discovery(String title, long taler) {
    }

    private final ChristmasModule module;
    private final Purse purse;
    private final Predicate<Player> playing;
    private final SurvivalWorld survival;
    private final NamespacedKey key;

    public Discoveries(JavaPlugin plugin, ChristmasModule module, Purse purse, Predicate<Player> playing) {
        this.module = module;
        this.purse = purse;
        this.playing = playing;
        survival = SurvivalWorld.load(plugin.getConfig());
        key = new NamespacedKey(plugin, "entdeckt");
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::look), INTERVAL, INTERVAL);
    }

    private void look(Player player) {
        if (playing.test(player) || !survival.is(player.getWorld()) || player.isDead()
            || player.getGameMode() != GameMode.SURVIVAL && player.getGameMode() != GameMode.ADVENTURE) {
            return;
        }
        var data = player.getPersistentDataContainer();
        List<String> known = new ArrayList<>(data.getOrDefault(key, PersistentDataType.LIST.strings(), List.of()));
        Map<String, Discovery> fresh = around(player);
        fresh.keySet().removeAll(known);
        long left = purse.leftToday(player, Source.FINDS);
        long sum = 0;
        List<String> titles = new ArrayList<>();
        for (var entry : fresh.entrySet()) {
            // Was heute nicht mehr bezahlt wird, bleibt unentdeckt und zählt morgen
            if (sum + entry.getValue().taler() <= left) {
                sum += entry.getValue().taler();
                known.add(entry.getKey());
                titles.add(entry.getValue().title());
            }
        }
        if (titles.isEmpty()) {
            return;
        }
        // Erst als entdeckt speichern, dann auszahlen, damit ein Absturz nichts verdoppelt
        data.set(key, PersistentDataType.LIST.strings(), known);
        player.saveData();
        ChristmasCommand.tell(player, "Zum ersten Mal entdeckt: " + String.join(", ", titles) + ".");
        purse.earn(player, Source.FINDS, sum, "Entdeckt");
    }

    private Map<String, Discovery> around(Player player) {
        Map<String, Discovery> found = new LinkedHashMap<>();
        for (ItemStack item : player.getInventory().getContents()) {
            Treasure treasure = Treasure.of(item);
            if (treasure != null) {
                found.put("fund:" + treasure.id(), new Discovery(treasure.title(), PER_TREASURE));
            }
        }
        Location here = player.getLocation();
        for (FindLog.Find find : module.finds().all()) {
            double above = here.getY() - find.y();
            if (Math.abs(here.getX() - find.x()) <= Plan.EXTENT && Math.abs(here.getZ() - find.z()) <= Plan.EXTENT
                && above >= -DEPTH && above <= HEIGHT && find.world().equals(player.getWorld().getName())) {
                Building building = module.building(find.id());
                if (building != null) {
                    found.put("bau:" + find.id(), new Discovery(building.title(), PER_BUILDING));
                }
            }
        }
        return found;
    }
}
