package io.github.trytobeatthemaster.serverplugin;

import com.destroystokyo.paper.event.player.PlayerStartSpectatingEntityEvent;
import io.github.trytobeatthemaster.serverplugin.schneeball.SnapshotStore;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

/**
 * Das Ende jedes Spiels: hoch in die Luft und von oben zurück an den alten Platz.
 * Geflogen wird im Zuschauermodus, also durch Decken hindurch und ohne Schaden. Die Sicherung
 * bleibt bis zur Landung liegen. Holt außerdem jeden zurück, der nach einem Spiel hängen blieb.
 */
public final class HomeFlight implements Listener {

    private static final int RISE_TICKS = 30;
    private static final int MAX_FALL_TICKS = 100;
    private static final int DROP_HEIGHT = 60;
    private static final int MIN_DROP = 20;
    /** Wer weiter weg ist, wird oben über seinen alten Platz versetzt. */
    private static final double MAX_DRIFT = 60;
    private static final int RESCUE_INTERVAL = 40;

    private static final class Flight {
        final Player player;
        final Location home;
        int tick;

        Flight(Player player, Location home) {
            this.player = player;
            this.home = home;
        }
    }

    private final Plugin plugin;
    private final SnapshotStore snapshots;
    private final Map<UUID, Flight> flights = new HashMap<>();
    /** Bei ihnen ließ sich die Sicherung nicht zurückgeben. Nicht endlos weiter versuchen. */
    private final Set<UUID> failed = new HashSet<>();

    HomeFlight(Plugin plugin, SnapshotStore snapshots) {
        this.plugin = plugin;
        this.snapshots = snapshots;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> List.copyOf(flights.values()).forEach(this::tick), 1, 1);
    }

    /** Bringt jemanden mit Sicherung nach Hause. Beim Abschalten des Plugins sofort, ohne Flug. */
    public void start(Player player) {
        Location home = plugin.isEnabled() && !player.isDead() ? snapshots.home(player) : null;
        if (home == null) {
            land(player);
            return;
        }
        player.closeInventory();
        player.leaveVehicle();
        player.getInventory().clear();
        player.clearActivePotionEffects();
        player.setFreezeTicks(0);
        player.setGlowing(false);
        player.setGameMode(GameMode.SPECTATOR);
        flights.put(player.getUniqueId(), new Flight(player, home));
        player.showTitle(Title.title(Component.text("Ab nach Hause!", NamedTextColor.AQUA, TextDecoration.BOLD),
            Component.text("Festhalten", NamedTextColor.WHITE),
            Title.Times.times(Duration.ZERO, Duration.ofMillis(1500), Duration.ofMillis(300))));
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 60, 0.6, 0.2, 0.6, 0.15);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.2f, 0.8f);
    }

    boolean isFlying(Player player) {
        return flights.containsKey(player.getUniqueId());
    }

    void landAll() {
        List.copyOf(flights.values()).forEach(flight -> land(flight.player));
    }

    private void tick(Flight flight) {
        Player player = flight.player;
        flight.tick++;
        player.setFallDistance(0);
        Location now = player.getLocation();
        if (flight.tick < RISE_TICKS) {
            player.setVelocity(new Vector(0, Math.min(0.4 + flight.tick * 0.12, 2.2), 0));
            trail(player, now);
            return;
        }
        if (flight.tick == RISE_TICKS) {
            if (!isAbove(now, flight.home)) {
                Location top = flight.home.clone();
                top.setY(Math.min(top.getY() + DROP_HEIGHT, Math.max(top.getY() + 5, top.getWorld().getMaxHeight() + 10)));
                top.setYaw(now.getYaw());
                top.setPitch(now.getPitch());
                if (!player.teleport(top)) {
                    land(player);
                    return;
                }
            }
            player.playSound(player, Sound.ITEM_ELYTRA_FLYING, 0.4f, 1.2f);
            return;
        }
        int time = flight.tick - RISE_TICKS;
        double distance = now.getWorld().equals(flight.home.getWorld()) ? now.distance(flight.home) : 0;
        if (distance < 1.8 || time > MAX_FALL_TICKS) {
            land(player);
            return;
        }
        // Immer schneller fallen, kurz vor dem Boden abfangen
        double speed = Math.min(Math.min(0.2 + time * 0.12, 3), 0.5 + distance * 0.25);
        player.setVelocity(flight.home.toVector().subtract(now.toVector()).normalize().multiply(speed));
        trail(player, now);
    }

    private static boolean isAbove(Location now, Location home) {
        return now.getWorld().equals(home.getWorld()) && now.getY() >= home.getY() + MIN_DROP
            && Math.hypot(now.getX() - home.getX(), now.getZ() - home.getZ()) <= MAX_DRIFT;
    }

    private static void trail(Player player, Location now) {
        player.spawnParticle(Particle.SNOWFLAKE, now, 10, 0.4, 0.4, 0.4, 0.05);
    }

    private void land(Player player) {
        flights.remove(player.getUniqueId());
        player.setVelocity(new Vector());
        if (!snapshots.restore(player)) {
            failed.add(player.getUniqueId());
            player.sendMessage(info("Rückkehr hat nicht geklappt. Verbinde dich neu, dein Inventar ist gesichert."));
            return;
        }
        player.setVelocity(new Vector());
        Location feet = player.getLocation();
        feet.getWorld().spawnParticle(Particle.CLOUD, feet, 50, 0.8, 0.1, 0.8, 0.12);
        feet.getWorld().playSound(feet, Sound.BLOCK_SNOW_BREAK, 2f, 0.5f);
    }

    // ---------------------------------------------------------------- Rettung

    /** Sucht regelmäßig nach Spielern, die in keinem Spiel mehr sind, aber noch festhängen. */
    void rescueStranded(Predicate<Player> playing) {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : List.copyOf(Bukkit.getOnlinePlayers())) {
                if (!player.isDead() && !playing.test(player)) {
                    rescue(player);
                }
            }
        }, RESCUE_INTERVAL, RESCUE_INTERVAL);
    }

    private void rescue(Player player) {
        if (snapshots.exists(player) && !failed.contains(player.getUniqueId())) {
            player.sendMessage(info("Du hingst noch in einem Spiel fest. Es geht nach Hause."));
            start(player);
            return;
        }
        // Admins dürfen sich die Strecken im Kreativ- oder Zuschauermodus ansehen
        boolean visiting = player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR;
        if (player.getWorld().getName().equals(SnapshotStore.GAME_WORLD)
            && (!visiting || failed.contains(player.getUniqueId()))) {
            player.leaveVehicle();
            player.setFallDistance(0);
            if (player.teleport(SnapshotStore.fallback(player))) {
                player.sendMessage(info("Du hingst in der Spielwelt fest und bist jetzt wieder draußen."));
            }
        }
    }

    // ------------------------------------------------------------- Ereignisse

    /** Das Inventar kommt beim nächsten Beitritt aus der Sicherung zurück. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        flights.remove(event.getPlayer().getUniqueId());
        failed.remove(event.getPlayer().getUniqueId());
    }

    /** Im Flug nicht per Zuschauermenü zu anderen springen. */
    @EventHandler
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE && isFlying(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onSpectate(PlayerStartSpectatingEntityEvent event) {
        if (isFlying(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    private static Component info(String text) {
        return Component.text("❄ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE));
    }
}
