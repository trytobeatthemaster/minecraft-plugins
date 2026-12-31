package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.Hearing;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Need;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Topic;
import io.github.trytobeatthemaster.serverplugin.geld.Purse;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Dwellers;
import io.papermc.paper.event.player.PlayerTradeEvent;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Bewohner und Spieler: reden, Freundschaft, Bitten, Begleiten und kleine Späße. Alles mit Folgen verlangt einen
 * {@link Actor}, im Kreativmodus ist es nur Schauspiel.
 */
public final class Fellowship implements Listener, Dwellers.Manners {

    private static final double FUN = 20;

    private final Kit kit;
    private final Company company;
    private final FavorDesk favors;
    private final TalkDesk talks;
    private final Visits visits;
    private final BukkitTask task;
    private final boolean asks;

    /**
     * @param asks   Bitten mit Lohn
     * @param visits gehen von sich aus auf Spieler zu
     */
    public Fellowship(JavaPlugin plugin, Residents residents, Purse purse, boolean asks, boolean visits) {
        RandomGenerator random = ThreadLocalRandom.current();
        this.asks = asks;
        kit = new Kit(plugin, residents, residents.replies(), residents.favors(), random);
        company = new Company(kit);
        favors = new FavorDesk(kit, company, purse);
        talks = new TalkDesk(kit, favors, company, asks);
        this.visits = visits ? new Visits(kit, talks, favors, asks) : null;
        for (Listener listener : List.of(this, talks)) {
            plugin.getServer().getPluginManager().registerEvents(listener, plugin);
        }
        residents.setManners(this);
        residents.hearing().setWindow(talks);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::second, 20, 20);
    }

    /** null, wenn Bitten abgeschaltet sind. */
    FavorDesk favors() {
        return asks ? favors : null;
    }

    /** Der Spieler sieht ihn aus der Nähe an. */
    public void lookedAt(Resident resident, Player player) {
        talks.hint(player, resident);
    }

    private void second() {
        company.tick();
        if (asks) {
            favors.tick();
        }
        if (visits != null) {
            visits.tick();
        }
    }

    // ------------------------------------------------------------- Reaktionen

    @Override
    public String reply(Villager villager, Dwellers.Occasion occasion, Player player) {
        Resident resident = kit.residents().of(villager).orElseThrow();
        if (occasion == Dwellers.Occasion.SCHNEEBALL && kit.actor(player).isPresent()) {
            resident.mind().needs().add(Need.SPASS, FUN);
        }
        String topic = switch (occasion) {
            case SCHNEEBALL -> "schneeball";
            case DANK -> "danken";
            case ALARM -> "alarm";
        };
        return kit.words().say(topic, resident.mind()).to(player == null ? null : player.getUniqueId()).bubble().orElse(null);
    }

    /** Vor der Erinnerung in Happenings, damit "Wir waren doch Freunde" noch stimmt. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getFinalDamage() > 0 && event.getEntity() instanceof Villager villager
            && event.getDamager() instanceof Player player && villager.getHealth() > event.getFinalDamage()) {
            kit.residents().of(villager).filter(Resident::alive).ifPresent(resident -> kit.loud(resident, "schlag", player));
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onTrade(PlayerTradeEvent event) {
        if (event.getVillager() instanceof Villager villager) {
            Actor actor = kit.actor(event.getPlayer()).orElse(null);
            kit.residents().of(villager).filter(Resident::alive)
                .filter(resident -> actor != null && !talks.today(resident.mind(), actor.id(), Topic.HANDEL))
                .ifPresent(resident -> talks.remember(resident, actor, Topic.HANDEL));
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onRepair(PlayerInteractEntityEvent event) {
        if (asks && event.getRightClicked() instanceof IronGolem golem
            && event.getPlayer().getInventory().getItem(event.getHand()).getType() == Material.IRON_INGOT
            && kit.actor(event.getPlayer()).isPresent()) {
            double before = golem.getHealth();
            Player player = event.getPlayer();
            Bukkit.getScheduler().runTask(kit.plugin(), () -> {
                if (golem.isValid() && golem.getHealth() > before) {
                    favors.golemHealed(player, golem);
                }
            });
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onBuild(BlockPlaceEvent event) {
        builds(event.getPlayer());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onDig(BlockBreakEvent event) {
        builds(event.getPlayer());
    }

    private void builds(Player player) {
        if (visits != null) {
            visits.building(player);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (visits != null) {
            visits.forget(event.getPlayer());
        }
    }

    /** Vor den Bewohnern abschalten, sie geben danach alle an Vanilla zurück. */
    public void close() {
        task.cancel();
        HandlerList.unregisterAll(this);
        HandlerList.unregisterAll(talks);
        talks.close();
        kit.residents().setManners(Dwellers.Manners.NONE);
        kit.residents().hearing().setWindow(Hearing.Window.NONE);
    }
}
