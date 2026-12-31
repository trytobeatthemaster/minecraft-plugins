package io.github.trytobeatthemaster.serverplugin.bautrupp;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.wald.PlacedLogs;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Area;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;

/**
 * Ein Bauplatz mit Gedächtnis: Er weiß, wie es vorher aussah, und erkennt daran, was jemand anders hingestellt hat. Das bleibt immer
 * stehen. Läuft im Haupt-Thread.
 */
public abstract class Premises implements Ground {

    /** So weit nach oben und unten wird nach festem Boden gesucht, solange der Platz uneben ist. */
    private static final int UNEVEN = 10;
    /** Höher ragt kein Bauwerk. */
    private static final int TOP = 40;
    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.DOWN};

    /** Verwandelt sich ohne Zutun ineinander: Unter Mauern stirbt Gras ab, auf Erde breitet es sich aus. */
    private static final Set<Material> SOIL = EnumSet.of(Material.GRASS_BLOCK, Material.DIRT, Material.PODZOL, Material.MYCELIUM,
        Material.DIRT_PATH, Material.FARMLAND);
    /** Gilt in der Landschaft als gewachsen, an einem Bauwerk hat es jemand hingestellt. */
    private static final Set<Material> HARVEST = EnumSet.of(Material.PUMPKIN, Material.MELON, Material.BEE_NEST);

    /** Mitte und Höhe des Platzes. Alles liegt innerhalb von extent. */
    public record Spot(World world, int x, int floor, int z, int extent) {
    }

    /**
     * @param before    wie es dort vorher aussah
     * @param plan      was entsteht. Seine Spalten dürfen geräumt und aufgefüllt werden
     * @param old       was beim Umbau wegkommt
     * @param materials Bausteine aller Blöcke, die vorkommen. Sie einzeln nachzuschlagen kostet im Haupt-Thread zu viel
     */
    public record Task(Backup before, BuildPlan plan, Map<Pos, Material> old, Map<String, Material> materials) {
    }

    protected final Plugin plugin;
    protected final PlacedLogs logs;
    protected final World world;
    protected final Task task;
    private final Spot spot;

    protected Premises(Plugin plugin, PlacedLogs logs, Spot spot, Task task) {
        this.plugin = plugin;
        this.logs = logs;
        this.spot = spot;
        this.task = task;
        world = spot.world;
    }

    // -------------------------------------------------------------------- Fremdes

    public static boolean isSoil(Material material) {
        return SOIL.contains(material);
    }

    /** Weder vom Bauwerk noch gewachsen, das hat also jemand hingestellt. */
    protected boolean isForeign(Pos pos, Block block) {
        Material now = block.getType();
        String planned = task.plan.blockAt(pos);
        Material own = planned == null ? null : task.materials.get(planned);
        Material old = task.old.get(pos);
        BlockData natural = task.before.at(pos.x(), pos.y(), pos.z());
        if (now.isAir() || now == own || now == old || natural != null && now == natural.getMaterial() || Area.isWater(now)) {
            return false;
        }
        if (Area.isRemovable(now)) {
            return HARVEST.contains(now) || Tag.LOGS.isTagged(now) && logs.contains(block);
        }
        return !(SOIL.contains(now) && (SOIL.contains(own) || SOIL.contains(old) || natural != null && SOIL.contains(natural.getMaterial())));
    }

    /** Fremdes bleibt auch dann stehen, wenn es erst während der Arbeit oder vor einem Neustart dazukam. */
    @Override
    public boolean spares(Pos pos, BlockData next) {
        Block block = block(pos);
        boolean fills = !next.getMaterial().isAir() && task.plan.blockAt(pos) == null;
        if (fills) {
            // Wo Fels war und jetzt ein Hohlraum ist, hat jemand einen Keller gegraben
            BlockData natural = task.before.at(pos.x(), pos.y(), pos.z());
            return natural != null && natural.getMaterial().isSolid() && !block.isSolid() || isForeign(pos, block);
        }
        return isForeign(pos, block) && !(block.getType() == Builder.FILLING && pos.y() <= task.plan.level(pos.x(), pos.z()));
    }

    /** Was beim Abtragen zurückbleibt. Über dem Fußboden kommt der Hang nicht zurück, dort ist jetzt ein Zimmer. */
    @Override
    public BlockData beneath(Pos pos) {
        BlockData natural = task.before.at(pos.x(), pos.y(), pos.z());
        boolean open = natural == null || Area.isRemovable(natural.getMaterial()) || pos.y() > task.plan.level(pos.x(), pos.z());
        return open ? Material.AIR.createBlockData() : natural;
    }

    /** Schnee, der auf das alte Dach gefallen ist, hinge sonst in der Luft. */
    protected void dropSnow(Pos removed) {
        Pos above = new Pos(removed.x(), removed.y() + 1, removed.z());
        if (block(above).getType() == Material.SNOW && task.plan.blockAt(above) == null) {
            block(above).setType(Material.AIR, false);
        }
    }

    /** Bild oder Rüstungsständer, wo gebaut werden soll, oder null. Die hat immer jemand hingehängt. */
    public Location decoration() {
        int reach = spot.extent;
        BoundingBox box = new BoundingBox(spot.x - reach, spot.floor - UNEVEN, spot.z - reach, spot.x + reach + 1, spot.floor + TOP,
            spot.z + reach + 1);
        return world.getNearbyEntities(box, other -> (other instanceof Hanging || other instanceof ArmorStand) && isInTheWay(other)).stream()
            .map(Entity::getLocation).findFirst().orElse(null);
    }

    /** Steht dort, wo geräumt oder etwas gesetzt wird. */
    protected abstract boolean isInTheWay(Entity entity);

    protected Pos pos(Location location) {
        return new Pos(location.getBlockX() - spot.x, location.getBlockY() - spot.floor, location.getBlockZ() - spot.z);
    }

    // -------------------------------------------------------------------- Behälter

    /** Was in einem Fass liegt, das gleich wegkommt, wandert in die übrigen Behälter, notfalls fällt es heraus. */
    protected void rescue(Block block, Supplier<List<Inventory>> stores) {
        if (!(block.getState(false) instanceof BlockInventoryHolder holder) || holder.getInventory().isEmpty()) {
            return;
        }
        List<ItemStack> left = items(holder.getInventory());
        for (Inventory store : stores.get()) {
            left = List.copyOf(store.addItem(left.toArray(ItemStack[]::new)).values());
        }
        holder.getInventory().clear();
        left.forEach(item -> world.dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), item));
    }

    protected static List<ItemStack> items(Inventory inventory) {
        return Arrays.stream(inventory.getContents()).filter(item -> item != null && !item.isEmpty()).map(ItemStack::clone).toList();
    }

    /** Fässer und Truhen aus dieser Liste, die beim Umbau stehen bleiben. */
    protected List<Inventory> stores(Map<Pos, String> blocks) {
        List<Inventory> stores = new ArrayList<>();
        blocks.forEach((pos, state) -> {
            if ((state.startsWith("barrel") || state.startsWith("chest")) && !task.old.containsKey(pos)
                && block(pos).getState(false) instanceof BlockInventoryHolder holder) {
                stores.add(holder.getInventory());
            }
        });
        return stores;
    }

    /** Truhen, Öfen und Ähnliches, in denen noch etwas liegt und die beim Zurücknehmen verschwinden. */
    protected List<BlockInventoryHolder> containers() {
        List<BlockInventoryHolder> found = new ArrayList<>();
        int reach = spot.extent;
        for (int x = spot.x - reach >> 4; x <= spot.x + reach >> 4; x++) {
            for (int z = spot.z - reach >> 4; z <= spot.z + reach >> 4; z++) {
                for (BlockState state : world.getChunkAt(x, z).getTileEntities(block ->
                    task.plan.usesColumn(block.getX() - spot.x, block.getZ() - spot.z), false)) {
                    BlockData natural = task.before.at(state.getX() - spot.x, state.getY() - spot.floor, state.getZ() - spot.z);
                    // Truhen, die schon vorher da waren, etwa in einem Stollen darunter, bleiben ja stehen
                    if (natural != null && natural.getMaterial() != state.getType()
                        && state instanceof BlockInventoryHolder holder && !holder.getInventory().isEmpty()) {
                        found.add(holder);
                    }
                }
            }
        }
        return found;
    }

    // --------------------------------------------------------------------- Stämme

    /** Stämme des Bauwerks sind keine Bäume, sonst räumt sie der Förster. Gilt schon, bevor sie stehen, auch nach einem Neustart. */
    protected void rememberLogs(Map<Pos, String> blocks) {
        logs.remember(blocks.entrySet().stream().filter(entry -> Tag.LOGS.isTagged(task.materials.get(entry.getValue())))
            .map(entry -> block(entry.getKey())).toList());
    }

    protected void forgetLogs(Collection<Pos> removed) {
        logs.forget(removed.stream().map(this::block).toList());
    }

    /** Alle gemerkten Stämme in den Spalten eines Bauplans. Die Chunks müssen geladen sein. */
    public static List<Block> rememberedLogs(PlacedLogs logs, Spot spot, BuildPlan plan) {
        List<Block> found = new ArrayList<>();
        int reach = spot.extent;
        for (int x = spot.x - reach >> 4; x <= spot.x + reach >> 4; x++) {
            for (int z = spot.z - reach >> 4; z <= spot.z + reach >> 4; z++) {
                logs.all(spot.world.getChunkAt(x, z)).stream().filter(log -> Math.abs(log.getX() - spot.x) <= reach
                    && Math.abs(log.getZ() - spot.z) <= reach && plan.usesColumn(log.getX() - spot.x, log.getZ() - spot.z)).forEach(found::add);
            }
        }
        return found;
    }

    // ---------------------------------------------------------------------- Platz

    protected Spot spot() {
        return spot;
    }

    protected boolean isLoaded(int margin) {
        int reach = spot.extent + margin;
        for (int x = spot.x - reach >> 4; x <= spot.x + reach >> 4; x++) {
            for (int z = spot.z - reach >> 4; z <= spot.z + reach >> 4; z++) {
                if (!world.isChunkLoaded(x, z) || !world.getChunkAt(x, z).isEntitiesLoaded()) {
                    return false;
                }
            }
        }
        return true;
    }

    public void keepLoaded(boolean loaded) {
        int reach = spot.extent + 1;
        for (int x = spot.x - reach >> 4; x <= spot.x + reach >> 4; x++) {
            for (int z = spot.z - reach >> 4; z <= spot.z + reach >> 4; z++) {
                if (loaded) {
                    world.addPluginChunkTicket(x, z, plugin);
                } else {
                    world.removePluginChunkTicket(x, z, plugin);
                }
            }
        }
    }

    @Override
    public World world() {
        return world;
    }

    @Override
    public int floor() {
        return spot.floor;
    }

    @Override
    public Block block(Pos pos) {
        return world.getBlockAt(spot.x + pos.x(), spot.floor + pos.y(), spot.z + pos.z());
    }

    @Override
    public Location at(double x, double y, double z, float yaw) {
        return new Location(world, spot.x + 0.5 + x, spot.floor + y, spot.z + 0.5 + z, yaw, 0);
    }

    @Override
    public double standingHeight(double x, double z) {
        int blockX = (int) Math.round(x);
        int blockZ = (int) Math.round(z);
        for (int y = UNEVEN; y >= -UNEVEN; y--) {
            Block block = block(new Pos(blockX, y, blockZ));
            if (block.isSolid() && !Area.isRemovable(block.getType())) {
                return y + 1;
            }
        }
        return 1;
    }

    /** Gefällte Bäume: Das restliche Laub soll wie sonst auch zerfallen. */
    @Override
    public void placed(Pos pos, BlockData data) {
        if (!data.getMaterial().isAir()) {
            return;
        }
        Block block = block(pos);
        for (BlockFace side : SIDES) {
            Block beside = block.getRelative(side);
            if (Tag.LEAVES.isTagged(beside.getType())) {
                beside.tick();
            }
        }
    }
}
