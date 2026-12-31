package io.github.trytobeatthemaster.serverplugin.geld;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Käufe, von denen alle etwas haben: Schneefall und die Durchsage des Marktschreiers. */
final class Fun {

    static final long SNOW_PRICE = 80;
    static final long CRIER_PRICE = 60;
    static final int SNOW_MINUTES = 10;

    private static final long CRIER_PAUSE = 3 * 60_000;
    private static final int SNOW_TICKS = 3;
    private static final int FLAKES = 12;
    private static final double SNOW_RADIUS = 14;

    private final Purse purse;
    private final Predicate<Player> playing;
    /** Bis wann es schneit, steht in der Welt. So schneit es nach dem Neuladen weiter. */
    private final NamespacedKey snowKey;
    private long crierFrom;

    Fun(JavaPlugin plugin, Purse purse, Predicate<Player> playing) {
        this.purse = purse;
        this.playing = playing;
        snowKey = new NamespacedKey(plugin, "schneefall_bis");
        Bukkit.getScheduler().runTaskTimer(plugin, this::snow, SNOW_TICKS, SNOW_TICKS);
    }

    // ------------------------------------------------------------------ Schneefall

    private long snowLeft(World world) {
        return world.getPersistentDataContainer().getOrDefault(snowKey, PersistentDataType.LONG, 0L) - System.currentTimeMillis();
    }

    String snowProblem(Player player) {
        if (!player.getWorld().hasSkyLight()) {
            return "Ohne Himmel kein Schnee.";
        }
        long left = snowLeft(player.getWorld());
        return left > 0 ? "Es schneit doch schon, noch " + ShopRules.minutes(left) + "." : null;
    }

    void buySnow(Player player) {
        String problem = snowProblem(player);
        if (problem != null) {
            Purse.tell(player, problem);
            return;
        }
        if (!purse.pay(player, SNOW_PRICE, "Schneefall")) {
            return;
        }
        World world = player.getWorld();
        world.getPersistentDataContainer().set(snowKey, PersistentDataType.LONG,
            System.currentTimeMillis() + SNOW_MINUTES * 60_000L);
        world.getPlayers().forEach(other -> Purse.tell(other, player.getName() + " lässt es schneien, " + SNOW_MINUTES + " Minuten lang."));
    }

    private static int sky(Location spot) {
        return spot.getWorld().getHighestBlockYAt(spot, HeightMap.MOTION_BLOCKING);
    }

    /** Nur Flocken, kein Wetter: Das wäre in warmen Gegenden Regen und würde Felder und Lagerfeuer stören. */
    private void snow() {
        var random = ThreadLocalRandom.current();
        for (World world : Bukkit.getWorlds()) {
            if (world.getPlayers().isEmpty() || snowLeft(world) <= 0) {
                continue;
            }
            for (Player player : world.getPlayers()) {
                for (int i = 0; i < FLAKES; i++) {
                    Location spot = player.getLocation().add(random.nextDouble(-SNOW_RADIUS, SNOW_RADIUS), random.nextDouble(3, 10),
                        random.nextDouble(-SNOW_RADIUS, SNOW_RADIUS));
                    if (spot.isChunkLoaded() && spot.getY() > sky(spot) + 1) {
                        // Anzahl 0: Die Zahlen danach sind die Richtung, also sachte nach unten
                        player.spawnParticle(Particle.SNOWFLAKE, spot, 0, random.nextDouble(-0.3, 0.3), -1, random.nextDouble(-0.3, 0.3), 0.08);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------- Durchsage

    String crierProblem() {
        long wait = crierFrom - System.currentTimeMillis();
        return wait > 0 ? "Der Marktschreier braucht erst einen Tee. Wieder bereit in " + ShopRules.minutes(wait) + "." : null;
    }

    void buyAnnouncement(Player player, String text) {
        String problem = text.isEmpty() ? "Der Marktschreier braucht schon einen Text." : crierProblem();
        if (problem != null) {
            Purse.tell(player, problem);
            return;
        }
        if (!purse.pay(player, CRIER_PRICE, "Durchsage")) {
            return;
        }
        crierFrom = System.currentTimeMillis() + CRIER_PAUSE;
        Bukkit.broadcast(Component.text("Marktschreier: ", NamedTextColor.GOLD, TextDecoration.BOLD)
            .append(Component.text("Hört, hört! ", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, false))
            .append(Component.text(text, NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
            .append(Component.text(" (bezahlt von " + player.getName() + ")", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false)));
        for (Player listener : Bukkit.getOnlinePlayers()) {
            if (!playing.test(listener)) {
                listener.playSound(listener, Sound.BLOCK_BELL_USE, SoundCategory.PLAYERS, 1, 1);
            }
        }
    }
}
