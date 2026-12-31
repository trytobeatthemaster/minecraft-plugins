package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Building.Column;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;

/** Bauplan in der Hand: Platz anvisieren, Umriss ansehen, mit Rechtsklick bauen. */
final class BuildingMarker implements Listener {

    private static final int RANGE = 80;
    private static final int PREVIEW_INTERVAL = 5;
    private static final int OUTLINE_HEIGHT = 12;
    private static final String LOADING = "Der Platz wird noch geladen";

    /** Baut die Struktur, sobald alle Chunks geladen sind. */
    interface Order {
        void build(Player player, Building building, Building.Shape shape, Location mark);
    }

    /** Was ein Spieler gerade anvisiert. problem ist null, wenn der Platz passt. */
    private record Preview(String id, int facing, Location mark, Building building, Building.Shape shape, int floor,
                           String problem) {
    }

    private final ChristmasModule module;
    private final Order order;
    private final NamespacedKey key;
    private final Map<UUID, Preview> previews = new HashMap<>();

    BuildingMarker(JavaPlugin plugin, ChristmasModule module, Order order) {
        this.module = module;
        this.order = order;
        key = new NamespacedKey(plugin, "weihnacht_bauplan");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::preview),
            PREVIEW_INTERVAL, PREVIEW_INTERVAL);
    }

    /** Liefert false, wenn das Inventar voll ist. */
    boolean give(Player player, Building building) {
        ItemStack marker = new ItemStack(Material.PAPER);
        marker.editMeta(meta -> {
            meta.displayName(Component.text("Bauplan: " + building.title(), NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(Component.text("Platz anvisieren, dann Rechtsklick", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)));
            meta.setEnchantmentGlintOverride(true);
            meta.setMaxStackSize(1);
            meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, building.id());
        });
        return player.getInventory().addItem(marker).isEmpty();
    }

    private String idOf(ItemStack item) {
        return item == null ? null : item.getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    private void preview(Player player) {
        Preview preview = aim(player);
        if (preview == null) {
            return;
        }
        player.sendActionBar(preview.problem() == null
            ? Component.text("Rechtsklick: " + preview.building().title() + " hier bauen", NamedTextColor.GREEN)
            : Component.text(preview.problem(), NamedTextColor.RED));
        outline(player, preview);
    }

    /** Prüft nur neu, wenn sich Ziel oder Blickrichtung geändert haben. */
    private Preview aim(Player player) {
        String id = idOf(player.getInventory().getItemInMainHand());
        Building building = id == null || !player.hasPermission(ChristmasCommand.BUILD_PERMISSION) ? null : module.building(id);
        if (building == null) {
            previews.remove(player.getUniqueId());
            return null;
        }
        RayTraceResult hit = player.rayTraceBlocks(RANGE, FluidCollisionMode.ALWAYS);
        if (hit == null || hit.getHitBlock() == null) {
            previews.remove(player.getUniqueId());
            player.sendActionBar(Component.text("Schau auf den Boden, wo der Bau hin soll.", NamedTextColor.YELLOW));
            return null;
        }
        Location mark = hit.getHitBlock().getLocation();
        int facing = ChristmasCommand.facing(player);
        Preview shown = previews.get(player.getUniqueId());
        if (shown != null && shown.id().equals(id) && shown.facing() == facing && shown.mark().equals(mark)
            && !LOADING.equals(shown.problem())) {
            return shown;
        }
        // Beim Zielen dieselbe Ausführung behalten, sonst springt der Umriss
        Building.Shape shape = shown != null && shown.id().equals(id) && shown.facing() == facing
            ? shown.shape() : building.shape(ThreadLocalRandom.current().nextLong(), facing + 2);
        Preview fresh;
        if (load(mark)) {
            Site site = new Site(module.area(mark.getWorld()), shape, mark.getBlockX(), mark.getBlockZ(), true);
            int floor = site.findFloor();
            fresh = new Preview(id, facing, mark, building, shape, floor == Area.NO_GROUND ? mark.getBlockY() : floor, site.problem());
        } else {
            fresh = new Preview(id, facing, mark, building, shape, mark.getBlockY(), LOADING);
        }
        previews.put(player.getUniqueId(), fresh);
        return fresh;
    }

    /** Liefert true, wenn alles geladen ist. Was fehlt, wird nebenbei geholt. */
    private static boolean load(Location mark) {
        boolean complete = true;
        World world = mark.getWorld();
        int reach = ChristmasCommand.REACH;
        for (int x = mark.getBlockX() - reach >> 4; x <= mark.getBlockX() + reach >> 4; x++) {
            for (int z = mark.getBlockZ() - reach >> 4; z <= mark.getBlockZ() + reach >> 4; z++) {
                if (!world.isChunkLoaded(x, z)) {
                    world.getChunkAtAsync(x, z);
                    complete = false;
                }
            }
        }
        return complete;
    }

    private static void outline(Player player, Preview preview) {
        var dust = new Particle.DustOptions(preview.problem() == null ? Color.LIME : Color.RED, 1.6f);
        double y = preview.floor() + 1.3;
        int x0 = preview.mark().getBlockX();
        int z0 = preview.mark().getBlockZ();
        var columns = preview.shape().columns();
        double west = x0 + columns.stream().mapToInt(Column::x).min().orElse(0);
        double east = x0 + columns.stream().mapToInt(Column::x).max().orElse(0) + 1;
        double north = z0 + columns.stream().mapToInt(Column::z).min().orElse(0);
        double south = z0 + columns.stream().mapToInt(Column::z).max().orElse(0) + 1;
        for (double x = west; x <= east; x++) {
            dot(player, x, y, north, dust);
            dot(player, x, y, south, dust);
        }
        for (double z = north; z <= south; z++) {
            dot(player, west, y, z, dust);
            dot(player, east, y, z, dust);
        }
        for (int height = 1; height <= Math.min(OUTLINE_HEIGHT, preview.shape().height()); height++) {
            dot(player, west, y + height, north, dust);
            dot(player, west, y + height, south, dust);
            dot(player, east, y + height, north, dust);
            dot(player, east, y + height, south, dust);
        }
    }

    private static void dot(Player player, double x, double y, double z, Particle.DustOptions dust) {
        player.spawnParticle(Particle.DUST, x, y, z, 1, 0, 0, 0, 0, dust, true);
    }

    /** Klicks in die Luft gelten immer als abgebrochen, deshalb ohne ignoreCancelled. */
    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        if (!event.getAction().isRightClick() || idOf(event.getItem()) == null) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Preview preview = aim(player);
        if (preview == null) {
            return;
        }
        if (preview.problem() != null) {
            ChristmasCommand.tell(player, preview.problem() + ".");
        } else {
            if (module.worksites().isFull()) {
                ChristmasCommand.tell(player, "Alle Bautrupps sind beschäftigt. Warte kurz.");
                return;
            }
            player.getInventory().setItemInMainHand(null);
            previews.remove(player.getUniqueId());
            order.build(player, preview.building(), preview.shape(), preview.mark());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        previews.remove(event.getPlayer().getUniqueId());
    }
}
