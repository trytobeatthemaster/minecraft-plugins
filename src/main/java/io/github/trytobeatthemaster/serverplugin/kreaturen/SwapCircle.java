package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Swap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Wichteln: Was Spieler in die Mitte werfen, bleibt bis zum Tausch liegen, und nur der Werfer kann es zurücknehmen.
 * Getauscht wird nur im Inventar dieser Welt, wer gerade woanders ist, dessen Gegenstand bleibt liegen.
 * Die Gegenstände sind ganz normale, gespeicherte Entitäten. Selbst nach einem Absturz liegen sie noch da.
 */
final class SwapCircle extends EventPart {

    /** Nur was hier landet, ist ein Einsatz. Was sich Freunde zuwerfen, geht uns nichts an. */
    private static final double RADIUS = 3;

    private final Map<UUID, Item> offers = new HashMap<>();
    /** Noch in der Luft: Gegenstand und wer ihn geworfen hat */
    private final Map<Item, Player> thrown = new HashMap<>();

    SwapCircle(Stage stage, GroupEvent event) {
        super(stage, event);
    }

    void offer(Player player, Item item) {
        if (!holds(player)) {
            thrown.put(item, player);
            item.setCanMobPickup(false);
        }
    }

    private void land(Item item, Player player) {
        if (!item.isValid() || Director.flatDistance(item.getLocation(), event.center()) > RADIUS || holds(player)
            || !event.admits(player)) {
            item.setCanMobPickup(true);
            return;
        }
        item.setOwner(player.getUniqueId());
        item.setPickupDelay(40);
        offers.put(player.getUniqueId(), item);
        player.sendMessage(Layer.EVENT.line("Dein Wichtelgeschenk liegt bereit und wird am Ende getauscht. "
            + "Doch nicht? Heb es einfach wieder auf."));
        Stage.sound(player.getLocation(), Sound.ENTITY_VILLAGER_CELEBRATE, 0.5f, 1.2f);
    }

    private boolean holds(Player player) {
        Item item = offers.get(player.getUniqueId());
        return item != null && item.isValid();
    }

    /** Ein zweiter gleicher Gegenstand daneben darf nicht mit dem Geschenk verschmelzen. */
    boolean contains(Item item) {
        return offers.containsValue(item) || thrown.containsKey(item);
    }

    @Override
    void step() {
        for (Item item : List.copyOf(thrown.keySet())) {
            if (!item.isValid() || item.isOnGround()) {
                land(item, thrown.remove(item));
            }
        }
        for (Item item : offers.values()) {
            if (item.isValid()) {
                Stage.particles(item.getLocation().add(0, 0.3, 0), Particle.END_ROD, 1, 0.15);
            }
        }
    }

    @Override
    void stop(boolean finished) {
        thrown.keySet().forEach(item -> item.setCanMobPickup(true));
        thrown.clear();
        List<UUID> players = new ArrayList<>();
        Map<UUID, ItemStack> gifts = new HashMap<>();
        offers.forEach((id, item) -> {
            if (!item.isValid()) {
                return;
            }
            Player player = Bukkit.getPlayer(id);
            boolean here = player != null && player.getWorld() == item.getWorld() && !player.isDead();
            if (finished && here && event.admits(player)) {
                players.add(id);
                gifts.put(id, item.getItemStack());
                item.remove();
            } else if (here) {
                // Abgebrochen: zurück an den Besitzer
                item.remove();
                Presents.give(player, item.getItemStack());
            } else {
                // Nur er kann ihn aufheben, und er findet ihn auch später noch
                item.setWillAge(false);
            }
        });
        offers.clear();
        if (players.size() == 1) {
            // Allein gibt es nichts zu tauschen: Das eigene kommt zurück, und das Dorf legt etwas dazu
            Player player = Bukkit.getPlayer(players.getFirst());
            Presents.give(player, gifts.get(players.getFirst()));
            if (!event.probe()) {
                Presents.give(player, Presents.gift());
            }
            received(player, "das Dorf");
            return;
        }
        Swap.draw(players, new Random()).forEach((to, from) -> {
            Player player = Bukkit.getPlayer(to);
            Presents.give(player, gifts.get(from));
            received(player, Bukkit.getPlayer(from).getName());
        });
    }

    private static void received(Player player, String from) {
        player.sendActionBar(Layer.EVENT.text("Gewichtelt! Dein Geschenk kommt von: " + from));
        Location spot = player.getLocation();
        Stage.sound(spot, Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.4f);
        Stage.particles(spot.add(0, 1, 0), Particle.HAPPY_VILLAGER, 12, 0.5);
    }
}
