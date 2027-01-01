package io.github.trytobeatthemaster.serverplugin.schneeball;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.UUID;
import java.util.function.Function;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;

/**
 * Sichert Inventar, Position und Zustand vor der Runde auf die Festplatte.
 * Die Datei bleibt liegen, bis alles zurückgegeben ist. So übersteht das Inventar
 * auch einen Absturz oder Verbindungsabbruch mitten im Spiel.
 * Alle Minispiele teilen sich diese Sicherungen. Wer eine hat, steckt schon in einem Spiel.
 */
public final class SnapshotStore {

    /** Welt nur für Spiele. Dorthin wird niemand zurückgebracht. */
    public static final String GAME_WORLD = "winterrennen";

    private final Plugin plugin;
    private final Path folder;
    private Function<Player, Location> spawn = player -> SurvivalWorld.world().getSpawnLocation();

    public SnapshotStore(Plugin plugin) {
        this.plugin = plugin;
        this.folder = plugin.getDataFolder().toPath().resolve("schneeball-sicherungen");
    }

    /** Startpunkt für alle ohne Bett. Er hängt davon ab, ob jemand in Survival oder Kreativ spielt. */
    public void setSpawn(Function<Player, Location> spawn) {
        this.spawn = spawn;
    }

    public boolean exists(Player player) {
        return Files.exists(file(player));
    }

    public boolean save(Player player) {
        YamlConfiguration yaml = new YamlConfiguration();
        Location location = player.getLocation();
        yaml.set("world", location.getWorld().getUID().toString());
        yaml.set("x", location.getX());
        yaml.set("y", location.getY());
        yaml.set("z", location.getZ());
        yaml.set("yaw", (double) location.getYaw());
        yaml.set("pitch", (double) location.getPitch());
        yaml.set("items", Base64.getEncoder().encodeToString(
            ItemStack.serializeItemsAsBytes(player.getInventory().getContents())));
        yaml.set("slot", player.getInventory().getHeldItemSlot());
        yaml.set("gamemode", player.getGameMode().name());
        yaml.set("allowFlight", player.getAllowFlight());
        yaml.set("flying", player.isFlying());
        yaml.set("health", player.getHealth());
        yaml.set("food", player.getFoodLevel());
        yaml.set("saturation", (double) player.getSaturation());
        yaml.set("exhaustion", (double) player.getExhaustion());
        yaml.set("fireTicks", player.getFireTicks());
        yaml.set("glowing", player.isGlowing());
        yaml.set("effects", new java.util.ArrayList<>(player.getActivePotionEffects()));
        try {
            Files.createDirectories(folder);
            Path temp = folder.resolve(player.getUniqueId() + ".tmp");
            Files.writeString(temp, yaml.saveToString());
            Files.move(temp, file(player), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Sicherung für " + player.getName() + " fehlgeschlagen", e);
            return false;
        }
    }

    public void discard(Player player) {
        try {
            Files.deleteIfExists(file(player));
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Alte Sicherung nicht löschbar: " + file(player), e);
        }
    }

    /** Gibt alles zurück. Bei false bleibt die Sicherung für den nächsten Versuch liegen. */
    public boolean restore(Player player) {
        YamlConfiguration yaml = new YamlConfiguration();
        ItemStack[] items;
        try {
            yaml.loadFromString(Files.readString(file(player)));
            items = ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(yaml.getString("items", "")));
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Sicherung nicht lesbar: " + file(player), e);
            return false;
        }

        Location target = home(player, yaml);
        player.closeInventory();
        player.setFallDistance(0);
        if (!player.teleport(target)) {
            plugin.getLogger().warning("Rückteleport für " + player.getName() + " wurde verhindert");
            return false;
        }

        player.getInventory().setContents(items);
        player.getInventory().setHeldItemSlot(yaml.getInt("slot"));
        player.setGameMode(GameMode.valueOf(yaml.getString("gamemode", "SURVIVAL")));
        player.setAllowFlight(yaml.getBoolean("allowFlight"));
        player.setFlying(yaml.getBoolean("allowFlight") && yaml.getBoolean("flying"));
        player.clearActivePotionEffects();
        for (Object effect : yaml.getList("effects", java.util.List.of())) {
            if (effect instanceof PotionEffect potion) {
                player.addPotionEffect(potion);
            }
        }
        var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        double limit = maxHealth == null ? 20 : maxHealth.getValue();
        player.setHealth(Math.clamp(yaml.getDouble("health", 20), 1, limit));
        player.setFoodLevel(yaml.getInt("food", 20));
        player.setSaturation((float) yaml.getDouble("saturation"));
        player.setExhaustion((float) yaml.getDouble("exhaustion"));
        player.setFireTicks(yaml.getInt("fireTicks"));
        player.setFreezeTicks(0);
        player.setGlowing(yaml.getBoolean("glowing"));

        // Erst die Spielerdaten schreiben, dann die Sicherung löschen
        player.saveData();
        discard(player);
        return true;
    }

    /** Wohin die Sicherung führt, oder null, wenn sie fehlt oder nicht lesbar ist. */
    public Location home(Player player) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file(player)));
            return home(player, yaml);
        } catch (IOException | InvalidConfigurationException | RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Sicherung nicht lesbar: " + file(player), e);
            return null;
        }
    }

    private Location home(Player player, YamlConfiguration yaml) {
        World world = Bukkit.getWorld(UUID.fromString(yaml.getString("world", "")));
        return world == null || world.getName().equals(GAME_WORLD) ? fallback(player)
            : new Location(world, yaml.getDouble("x"), yaml.getDouble("y"), yaml.getDouble("z"),
                (float) yaml.getDouble("yaw"), (float) yaml.getDouble("pitch"));
    }

    /** Eigener Spawnpunkt oder, wenn es keinen gibt, der Startpunkt der eigenen Welt. */
    public Location fallback(Player player) {
        Location bed = player.getRespawnLocation();
        return bed != null && !bed.getWorld().getName().equals(GAME_WORLD) ? bed
            : spawn.apply(player);
    }

    private Path file(Player player) {
        return folder.resolve(player.getUniqueId() + ".yml");
    }
}
