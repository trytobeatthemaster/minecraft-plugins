package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

/** Was alle Teile dieses Pakets gemeinsam brauchen. */
public final class Stage {

    private static final float MAX_VOLUME = 0.6f;

    final JavaPlugin plugin;
    final Settings settings;
    /** Art eines eigenen Mobs */
    final NamespacedKey kindKey;
    /** Mob gehört zu einem Ereignis und darf es nicht überleben */
    final NamespacedKey eventKey;
    /** Anzeige, Interaktionsfläche oder Ähnliches */
    final NamespacedKey helperKey;
    final NamespacedKey iceBallKey;
    /** Schneeball aus Spaß: trifft niemanden wirklich und macht nichts kaputt */
    final NamespacedKey funBallKey;
    private final Predicate<Player> playing;
    Dwellers dwellers = Dwellers.UNKNOWN;

    Stage(JavaPlugin plugin, Settings settings, Predicate<Player> playing) {
        this.plugin = plugin;
        this.settings = settings;
        this.playing = playing;
        kindKey = new NamespacedKey(plugin, "kreatur");
        eventKey = new NamespacedKey(plugin, "ereignis");
        helperKey = new NamespacedKey(plugin, "kreatur_hilfe");
        iceBallKey = new NamespacedKey(plugin, "eisball");
        funBallKey = new NamespacedKey(plugin, "spassball");
    }

    /** Hier passiert auch ohne Admin-Befehl etwas. */
    boolean home(World world) {
        return SurvivalWorld.is(world);
    }

    static int now() {
        return Bukkit.getCurrentTick();
    }

    /** Lebt, schaut nicht nur zu und ist in keinem Minispiel. */
    boolean present(Player player) {
        return player.isValid() && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR && !playing.test(player);
    }

    /** Anwesend und angreifbar. */
    boolean vulnerable(Player player) {
        return present(player) && player.getGameMode() != GameMode.CREATIVE;
    }

    /** Anwesend und im echten Spiel, also weder im Kreativmodus noch in einer Welt zum Ausprobieren. */
    boolean plays(Player player) {
        return present(player) && SurvivalWorld.isRealPlay(player);
    }

    /** Alle sind im echten Spiel, es darf etwas beginnen. */
    boolean open() {
        return SurvivalWorld.isOpen();
    }

    boolean gameRunning() {
        return Bukkit.getOnlinePlayers().stream().anyMatch(playing);
    }

    Collection<Player> playersNear(Location spot, double radius) {
        return spot.getWorld().getNearbyPlayers(spot, radius, this::present);
    }

    /**
     * Lebt wirklich. Geführte Figuren von Weihnachtsmarkt und Bautrupp haben keine KI und gehen uns nichts an:
     * Sie zählen nicht als Dorf, werden nicht angegriffen und antworten auf Klicks selbst.
     */
    static boolean real(Mob mob) {
        return mob.hasAI();
    }

    static List<Villager> villagers(Location spot, double radius) {
        return List.copyOf(spot.getWorld().getNearbyEntitiesByType(Villager.class, spot, radius, Stage::real));
    }

    static List<IronGolem> golems(Location spot, double radius) {
        return List.copyOf(spot.getWorld().getNearbyEntitiesByType(IronGolem.class, spot, radius, Stage::real));
    }

    /** Hilfsentität: wird nie gespeichert und ist markiert, damit sie sicher wieder verschwindet. */
    <T extends Entity> T helper(Location spot, Class<T> type, Consumer<T> setup) {
        return spot.getWorld().spawn(spot, type, entity -> {
            entity.setPersistent(false);
            entity.getPersistentDataContainer().set(helperKey, PersistentDataType.BOOLEAN, true);
            setup.accept(entity);
        });
    }

    boolean isHelper(Entity entity) {
        return entity.getPersistentDataContainer().has(helperKey);
    }

    static void sound(Location spot, Sound sound, float volume, float pitch) {
        spot.getWorld().playSound(spot, sound, SoundCategory.NEUTRAL, Math.min(MAX_VOLUME, volume), pitch);
    }

    static void particles(Location spot, Particle particle, int count, double spread) {
        spot.getWorld().spawnParticle(particle, spot, count, spread, spread, spread, 0.02);
    }

    /** Erste freie Stelle nahe der Höhe des Ausgangspunkts, null wenn dort nichts steht oder nichts geladen ist. */
    public static Location ground(Location near, double x, double z, int maxDifference) {
        World world = near.getWorld();
        int blockX = (int) Math.floor(x);
        int blockZ = (int) Math.floor(z);
        if (!world.isChunkLoaded(blockX >> 4, blockZ >> 4)) {
            return null;
        }
        int base = near.getBlockY();
        for (int i = 0; i <= 2 * maxDifference; i++) {
            int y = base + (i % 2 == 0 ? -i / 2 : (i + 1) / 2);
            if (y > world.getMinHeight() && y < world.getMaxHeight() - 1
                && world.getBlockAt(blockX, y - 1, blockZ).isSolid()
                && free(world, blockX, y, blockZ) && free(world, blockX, y + 1, blockZ)) {
                return new Location(world, x, y, z);
            }
        }
        return null;
    }

    private static boolean free(World world, int x, int y, int z) {
        return world.getBlockAt(x, y, z).isPassable() && !world.getBlockAt(x, y, z).isLiquid();
    }
}
