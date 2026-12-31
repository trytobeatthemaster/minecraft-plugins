package io.github.trytobeatthemaster.serverplugin.geld;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Käufe, von denen alle etwas haben: Feuerwerk, Schneefall und die Durchsage des Marktschreiers. */
final class Fun implements Listener {

    static final long FIREWORK_PRICE = 120;
    static final long SNOW_PRICE = 80;
    static final long CRIER_PRICE = 60;
    static final int SNOW_MINUTES = 10;

    private static final long FIREWORK_PAUSE = 2 * 60_000;
    private static final long CRIER_PAUSE = 3 * 60_000;
    private static final int ROCKETS = 30;
    private static final int ROCKET_TICKS = 8;
    /** Tiefer unter der Oberfläche sieht man vom Feuerwerk nichts mehr. */
    private static final int DEEP = 12;
    private static final int SNOW_TICKS = 3;
    private static final int FLAKES = 12;
    private static final double SNOW_RADIUS = 14;
    private static final List<Color> COLORS = List.of(Color.RED, Color.LIME, Color.YELLOW, Color.AQUA, Color.WHITE);

    private final JavaPlugin plugin;
    private final Purse purse;
    private final Predicate<Player> playing;
    private final NamespacedKey rocketKey;
    /** Bis wann es schneit, steht in der Welt. So schneit es nach dem Neuladen weiter. */
    private final NamespacedKey snowKey;
    private long fireworkFrom;
    private long crierFrom;

    Fun(JavaPlugin plugin, Purse purse, Predicate<Player> playing) {
        this.plugin = plugin;
        this.purse = purse;
        this.playing = playing;
        rocketKey = new NamespacedKey(plugin, "gekauftes_feuerwerk");
        snowKey = new NamespacedKey(plugin, "schneefall_bis");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::snow, SNOW_TICKS, SNOW_TICKS);
    }

    // ----------------------------------------------------------------- Feuerwerk

    /** Was gerade dagegen spricht, oder null. */
    String fireworkProblem(Player player) {
        long wait = fireworkFrom - System.currentTimeMillis();
        if (wait > 0) {
            return "Die Raketen werden noch gestopft. Weiter geht es in " + ShopRules.minutes(wait) + ".";
        }
        if (player.getWorld().getEnvironment() == World.Environment.NETHER) {
            return "Im Nether ist kein Himmel für ein Feuerwerk.";
        }
        return sky(player.getLocation()) - player.getY() > DEEP ? "Von hier unten sieht das niemand. Geh erst nach oben." : null;
    }

    void buyFirework(Player player) {
        String problem = fireworkProblem(player);
        if (problem != null) {
            Purse.tell(player, problem);
            return;
        }
        if (!purse.pay(player, FIREWORK_PRICE, "Feuerwerk")) {
            return;
        }
        fireworkFrom = System.currentTimeMillis() + FIREWORK_PAUSE;
        Location center = player.getLocation();
        for (int i = 0; i < ROCKETS; i++) {
            // Am Schluss alles auf einmal
            Bukkit.getScheduler().runTaskLater(plugin, () -> rocket(center), (long) Math.min(i, ROCKETS - 8) * ROCKET_TICKS);
        }
        player.getWorld().getPlayers().forEach(other -> Purse.tell(other, player.getName() + " spendiert ein Feuerwerk. Schaut nach oben!"));
    }

    private void rocket(Location center) {
        var random = ThreadLocalRandom.current();
        Location spot = center.clone().add(random.nextDouble(-12, 12), 0, random.nextDouble(-12, 12));
        if (!spot.isChunkLoaded()) {
            return;
        }
        spot.setY(sky(spot) + 2);
        spot.getWorld().spawn(spot, Firework.class, rocket -> {
            var meta = rocket.getFireworkMeta();
            meta.setPower(random.nextInt(1, 3));
            meta.addEffect(FireworkEffect.builder()
                .with(random.nextBoolean() ? FireworkEffect.Type.STAR : FireworkEffect.Type.BALL_LARGE)
                .withColor(COLORS.get(random.nextInt(COLORS.size()))).withFade(Color.WHITE).withFlicker().withTrail().build());
            rocket.setFireworkMeta(meta);
            rocket.setPersistent(false);
            rocket.getPersistentDataContainer().set(rocketKey, PersistentDataType.BOOLEAN, true);
        });
    }

    private static int sky(Location spot) {
        return spot.getWorld().getHighestBlockYAt(spot, HeightMap.MOTION_BLOCKING);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager().getPersistentDataContainer().has(rocketKey)) {
            event.setCancelled(true);
        }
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
