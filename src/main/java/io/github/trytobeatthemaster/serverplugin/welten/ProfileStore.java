package io.github.trytobeatthemaster.serverplugin.welten;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.attribute.Attribute;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;

/** Merkt sich je Spieler und Modus Inventar, Endertruhe, Level, Zustand, Bett und Position. */
final class ProfileStore {

    static final String FOLDER = "modus-inventare";

    private final Path folder;

    /** data: Ordner des Plugins oder der beiseitegelegte Stand einer anderen Karte. */
    ProfileStore(Path data) {
        folder = data.resolve(FOLDER);
    }

    /** where: letzte Position in diesem Modus oder null, wenn sie nicht bekannt ist. */
    void save(Player player, Mode mode, Location where) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        write(yaml, "position", where);
        write(yaml, "bett", player.getRespawnLocation(false));
        yaml.set("items", encode(player.getInventory().getContents()));
        yaml.set("endertruhe", encode(player.getEnderChest().getContents()));
        yaml.set("slot", player.getInventory().getHeldItemSlot());
        yaml.set("level", player.getLevel());
        yaml.set("exp", (double) player.getExp());
        yaml.set("health", player.getHealth());
        yaml.set("absorption", player.getAbsorptionAmount());
        yaml.set("food", player.getFoodLevel());
        yaml.set("saturation", (double) player.getSaturation());
        yaml.set("exhaustion", (double) player.getExhaustion());
        yaml.set("fireTicks", player.getFireTicks());
        yaml.set("air", player.getRemainingAir());
        yaml.set("effects", new ArrayList<>(player.getActivePotionEffects()));
        yaml.set("fortschritte", progress(player));
        Files.createDirectories(folder);
        Path file = file(player, mode);
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, yaml.saveToString());
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Leer, wenn der Spieler in diesem Modus noch nie war. */
    YamlConfiguration load(Player player, Mode mode) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        Path file = file(player, mode);
        if (Files.exists(file)) {
            try {
                yaml.loadFromString(Files.readString(file));
            } catch (InvalidConfigurationException e) {
                throw new IOException("Nicht lesbar: " + file, e);
            }
        }
        return yaml;
    }

    static void apply(Player player, YamlConfiguration yaml) throws IOException {
        // Erst alles lesen, dann ändern: Bei einer kaputten Datei bleibt der Spieler, wie er ist
        ItemStack[] items = decode(yaml.getString("items"), player.getInventory().getSize());
        ItemStack[] enderChest = decode(yaml.getString("endertruhe"), player.getEnderChest().getSize());
        player.getInventory().setContents(items);
        player.getEnderChest().setContents(enderChest);
        player.getInventory().setHeldItemSlot(yaml.getInt("slot"));
        applyExperience(player, yaml);
        player.clearActivePotionEffects();
        for (Object effect : yaml.getList("effects", List.of())) {
            if (effect instanceof PotionEffect potion) {
                player.addPotionEffect(potion);
            }
        }
        var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        double limit = maxHealth == null ? 20 : maxHealth.getValue();
        player.setHealth(Math.clamp(yaml.getDouble("health", limit), 1, limit));
        var maxAbsorption = player.getAttribute(Attribute.MAX_ABSORPTION);
        player.setAbsorptionAmount(Math.clamp(yaml.getDouble("absorption"), 0,
            maxAbsorption == null ? 0 : maxAbsorption.getValue()));
        player.setFoodLevel(yaml.getInt("food", 20));
        player.setSaturation((float) yaml.getDouble("saturation", 5));
        player.setExhaustion((float) yaml.getDouble("exhaustion"));
        player.setFireTicks(yaml.getInt("fireTicks"));
        player.setRemainingAir(yaml.getInt("air", player.getMaximumAir()));
        player.setFreezeTicks(0);
        player.setFallDistance(0);
        player.setRespawnLocation(read(yaml, "bett"), true);
    }

    /** Nur beim Umzug auf eine andere Karte. Zwischen Survival und Kreativ sind die Fortschritte gemeinsam. */
    static void applyProgress(Player player, YamlConfiguration yaml) {
        Set<String> wanted = Set.copyOf(yaml.getStringList("fortschritte"));
        Bukkit.advancementIterator().forEachRemaining(advancement -> {
            AdvancementProgress progress = player.getAdvancementProgress(advancement);
            for (String criterion : advancement.getCriteria()) {
                boolean want = wanted.contains(advancement.getKey() + " " + criterion);
                boolean has = progress.getAwardedCriteria().contains(criterion);
                if (want && !has) {
                    progress.awardCriteria(criterion);
                } else if (!want && has) {
                    progress.revokeCriteria(criterion);
                }
            }
        });
        // Manche Fortschritte bringen Erfahrung, die steckt aber schon im gemerkten Stand
        applyExperience(player, yaml);
    }

    private static void applyExperience(Player player, YamlConfiguration yaml) {
        player.setLevel(yaml.getInt("level"));
        player.setExp((float) Math.clamp(yaml.getDouble("exp"), 0, 1));
    }

    private static List<String> progress(Player player) {
        List<String> result = new ArrayList<>();
        Bukkit.advancementIterator().forEachRemaining(advancement -> player.getAdvancementProgress(advancement).getAwardedCriteria()
            .forEach(criterion -> result.add(advancement.getKey() + " " + criterion)));
        return result;
    }

    static Location position(YamlConfiguration yaml) {
        Location place = read(yaml, "position");
        // Steht dort inzwischen ein Bauwerk, wäre man sonst mitten im Block
        if (place != null && place.getBlock().getType().isOccluding()) {
            while (place.getY() < place.getWorld().getMaxHeight()
                && !(place.getBlock().isPassable() && place.clone().add(0, 1, 0).getBlock().isPassable())) {
                place.add(0, 1, 0);
            }
        }
        return place;
    }

    private static void write(YamlConfiguration yaml, String path, Location location) {
        if (location != null && location.getWorld() != null) {
            yaml.set(path + ".world", location.getWorld().getUID().toString());
            yaml.set(path + ".x", location.getX());
            yaml.set(path + ".y", location.getY());
            yaml.set(path + ".z", location.getZ());
            yaml.set(path + ".yaw", (double) location.getYaw());
            yaml.set(path + ".pitch", (double) location.getPitch());
        }
    }

    private static Location read(YamlConfiguration yaml, String path) {
        ConfigurationSection section = yaml.getConfigurationSection(path);
        World world = section == null ? null : Bukkit.getWorld(UUID.fromString(section.getString("world", "")));
        return world == null ? null : new Location(world, section.getDouble("x"), section.getDouble("y"),
            section.getDouble("z"), (float) section.getDouble("yaw"), (float) section.getDouble("pitch"));
    }

    private static String encode(ItemStack[] items) {
        return Base64.getEncoder().encodeToString(ItemStack.serializeItemsAsBytes(items));
    }

    private static ItemStack[] decode(String data, int size) throws IOException {
        if (data == null) {
            return new ItemStack[size];
        }
        try {
            return ItemStack.deserializeItemsFromBytes(Base64.getDecoder().decode(data));
        } catch (RuntimeException e) {
            throw new IOException("Gegenstände nicht lesbar", e);
        }
    }

    private Path file(Player player, Mode mode) {
        return folder.resolve(player.getUniqueId() + "-" + mode.name().toLowerCase(Locale.ROOT) + ".yml");
    }
}
