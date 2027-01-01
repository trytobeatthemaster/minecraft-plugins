package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.Items;
import io.github.trytobeatthemaster.serverplugin.Menu;
import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Building.Column;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
    static final String BUSY = "Alle Bautrupps sind beschäftigt. Warte kurz.";
    private static final String ONLY_REAL_PLAY = "Gekaufte Pläne gelten nur in der Survival-Welt und nicht im Kreativmodus";
    static final String USED = "Mit diesem Plan wurde schon gebaut.";

    /** Baut die Struktur, sobald alle Chunks geladen sind. */
    interface Order {
        void build(Player player, Building building, Building.Shape shape, Location mark, UUID permit);
    }

    /** Was ein Spieler gerade anvisiert. permit gehört zu gekauften Plänen, problem ist null, wenn der Platz passt. */
    private record Preview(Building building, UUID permit, int facing, Location mark, Building.Shape shape, int floor,
                           String problem) {

        boolean isFor(Building building, UUID permit, int facing) {
            return this.building == building && Objects.equals(this.permit, permit) && this.facing == facing;
        }
    }

    private final ChristmasModule module;
    private final Order order;
    private final NamespacedKey key;
    private final NamespacedKey permitKey;
    private final Map<UUID, Preview> previews = new HashMap<>();

    BuildingMarker(JavaPlugin plugin, ChristmasModule module, Order order) {
        this.module = module;
        this.order = order;
        key = new NamespacedKey(plugin, "weihnacht_bauplan");
        permitKey = new NamespacedKey(plugin, "weihnacht_bauplan_gekauft");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::preview),
            PREVIEW_INTERVAL, PREVIEW_INTERVAL);
    }

    /** Liefert false, wenn das Inventar voll ist. */
    boolean give(Player player, Building building) {
        return give(player, building.title(), key, building.id(), "Platz anvisieren, dann Rechtsklick");
    }

    /** Gekaufter Plan. Im Papier steht nur die Nummer, was er baut, steht in {@link BoughtPlans}. */
    boolean give(Player player, BoughtPlans.Permit permit) {
        Building building = module.building(permit.building());
        return give(player, building == null ? permit.building() : building.title(), permitKey, permit.serial().toString(),
            "Platz anvisieren, dann Rechtsklick", "Baut genau einmal, der Trupp kommt sofort");
    }

    private static boolean give(Player player, String title, NamespacedKey key, String value, String... lore) {
        ItemStack marker = Items.named(new ItemStack(Material.PAPER), "Bauplan: " + title, lore);
        marker.editMeta(meta -> {
            meta.setEnchantmentGlintOverride(true);
            meta.setMaxStackSize(1);
            meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, value);
        });
        return player.getInventory().addItem(marker).isEmpty();
    }

    boolean carries(Player player, UUID permit) {
        return Stream.of(player.getInventory().getContents()).anyMatch(item -> permit.equals(permitOf(item)));
    }

    /** Nimmt den verbrauchten Plan allen weg, die ihn gerade bei sich haben. */
    void take(UUID permit) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            ItemStack[] items = player.getInventory().getContents();
            for (int slot = 0; slot < items.length; slot++) {
                if (permit.equals(permitOf(items[slot]))) {
                    player.getInventory().setItem(slot, null);
                }
            }
            previews.remove(player.getUniqueId());
        }
    }

    private String idOf(ItemStack item) {
        return item == null ? null : item.getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    private UUID permitOf(ItemStack item) {
        String serial = item == null ? null : item.getPersistentDataContainer().get(permitKey, PersistentDataType.STRING);
        try {
            return serial == null ? null : UUID.fromString(serial);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void preview(Player player) {
        Preview preview = module.isQuiet(player) ? null : aim(player, false);
        if (preview == null) {
            return;
        }
        player.sendActionBar(preview.problem() == null
            ? Component.text("Rechtsklick: " + preview.building().title() + " hier bauen", NamedTextColor.GREEN)
            : Component.text(preview.problem(), NamedTextColor.RED));
        outline(player, preview);
    }

    /** Prüft nur neu, wenn sich Ziel oder Blickrichtung geändert haben oder jemand wirklich bauen will (sure). */
    private Preview aim(Player player, boolean sure) {
        ItemStack item = player.getInventory().getItemInMainHand();
        UUID permit = permitOf(item);
        String id = idOf(item);
        if (permit != null) {
            if (!module.isUnused(permit)) {
                previews.remove(player.getUniqueId());
                player.sendActionBar(Component.text(USED, NamedTextColor.RED));
                return null;
            }
            id = module.plans().get(permit).building();
        } else if (!player.hasPermission(ChristmasCommand.BUILD_PERMISSION)) {
            id = null;
        }
        Building building = id == null ? null : module.building(id);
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
        boolean same = shown != null && shown.isFor(building, permit, facing);
        boolean trying = permit != null && !SurvivalWorld.isRealPlay(player);
        if (same && !sure && shown.mark().equals(mark) && !LOADING.equals(shown.problem())
            && trying == ONLY_REAL_PLAY.equals(shown.problem())) {
            return shown;
        }
        // Beim Zielen dieselbe Ausführung behalten, sonst springt der Umriss
        Building.Shape shape = same ? shown.shape() : building.shape(ThreadLocalRandom.current().nextLong(), facing + 2);
        Preview fresh;
        if (load(mark)) {
            Site site = new Site(module.area(mark.getWorld()), shape, mark.getBlockX(), mark.getBlockZ(), true);
            int floor = site.findFloor();
            String land = module.landProblem(player, mark.getWorld(), shape, mark.getBlockX(), mark.getBlockZ());
            String problem = trying ? ONLY_REAL_PLAY
                : land != null ? land
                : floor == Area.NO_GROUND || permit == null ? site.problem()
                : Consideration.objection(mark.getWorld(), site, shape, mark.getBlockX(), floor, mark.getBlockZ());
            fresh = new Preview(building, permit, facing, mark, shape, floor == Area.NO_GROUND ? mark.getBlockY() : floor, problem);
        } else {
            fresh = new Preview(building, permit, facing, mark, shape, mark.getBlockY(), LOADING);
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
        if (!event.getAction().isRightClick() || idOf(event.getItem()) == null && permitOf(event.getItem()) == null) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Preview preview = aim(player, true);
        if (preview == null) {
            return;
        }
        if (preview.problem() != null) {
            ChristmasCommand.tell(player, preview.problem() + ".");
        } else {
            if (module.worksites().isFull()) {
                ChristmasCommand.tell(player, BUSY);
                return;
            }
            if (preview.permit() != null) {
                confirm(player, preview);
                return;
            }
            player.getInventory().setItemInMainHand(null);
            previews.remove(player.getUniqueId());
            order.build(player, preview.building(), preview.shape(), preview.mark(), null);
        }
    }

    private void confirm(Player player, Preview preview) {
        Location mark = preview.mark();
        Menu menu = new Menu(Component.text("Hier bauen?", NamedTextColor.DARK_RED), 3);
        menu.button(4, new ItemStack(Material.PAPER), Component.text(preview.building().title(), NamedTextColor.GOLD),
            List.of(Component.text("Bei " + mark.getBlockX() + " " + (preview.floor() + 1) + " " + mark.getBlockZ(), NamedTextColor.GRAY),
                Component.text("Bäume und Hügel auf dem Platz kommen weg", NamedTextColor.GRAY)), false, clicker -> { });
        menu.button(11, new ItemStack(Material.LIME_CONCRETE), Component.text("Ja, hier bauen", NamedTextColor.GREEN),
            List.of(Component.text("Der Plan ist dann verbraucht", NamedTextColor.GRAY)), true, clicker -> {
                clicker.closeInventory();
                // Der Plan kann inzwischen in einer anderen Hand liegen
                if (preview.permit().equals(permitOf(clicker.getInventory().getItemInMainHand()))) {
                    order.build(clicker, preview.building(), preview.shape(), mark, preview.permit());
                }
            });
        menu.button(15, new ItemStack(Material.RED_CONCRETE), Component.text("Nein, anderer Platz", NamedTextColor.RED),
            List.of(), false, Player::closeInventory);
        menu.open(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        previews.remove(event.getPlayer().getUniqueId());
    }
}
