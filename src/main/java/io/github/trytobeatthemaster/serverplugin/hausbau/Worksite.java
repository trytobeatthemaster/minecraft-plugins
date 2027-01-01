package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Backup;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Builder;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Figure;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Ground;
import io.github.trytobeatthemaster.serverplugin.hausbau.House.Step;
import io.github.trytobeatthemaster.serverplugin.wald.PlacedLogs;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Area;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.BlockInventoryHolder;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;

/**
 * Ein Haus, an dem gerade gearbeitet wird: führt den Bautrupp, baut selbst in kleinen Etappen oder stellt die
 * Landschaft wieder her. Läuft im Haupt-Thread, nur {@link #design} nicht.
 */
final class Worksite implements Ground {

    /** So lange darf ein Bau je Tick rechnen. */
    private static final long TICK_NANOS = 3_000_000;
    private static final int SOFT_LANDING = 15 * 20;
    /** So viele Stellen nennt eine Absage. */
    private static final int SPOTS = 3;
    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.DOWN};

    /** Verwandelt sich ohne Zutun ineinander: Unter Mauern stirbt Gras ab, auf Erde breitet es sich aus. */
    private static final Set<Material> SOIL = EnumSet.of(Material.GRASS_BLOCK, Material.DIRT, Material.PODZOL, Material.MYCELIUM,
        Material.DIRT_PATH, Material.FARMLAND);
    /** Gilt in der Landschaft als gewachsen, an einem Haus hat es jemand hingestellt. */
    private static final Set<Material> HARVEST = EnumSet.of(Material.PUMPKIN, Material.MELON, Material.BEE_NEST);

    /**
     * Fertig durchgerechneter Auftrag.
     *
     * @param before    wie es dort vor dem Haus aussah
     * @param house     das Haus, wenn alles fertig ist, null beim Zurücknehmen
     * @param plan      was zu tun ist. Seine Spalten dürfen geräumt und aufgefüllt werden
     * @param removed   beim Umbau das, was zuerst wegkommt
     * @param placed    was neu dazukommt
     * @param materials Bausteine aller Blöcke, die vorkommen. Sie einzeln nachzuschlagen kostet im Haupt-Thread zu viel
     * @param settled   Chunks, in denen schon alles fertig ist, nach {@link Backup#chunkKey}
     */
    record Design(Lot lot, Backup before, House house, BuildPlan plan, List<Step> removed, List<Step> placed,
                  Map<String, Material> materials, Set<Long> settled) {
    }

    /**
     * Rechnet einige Millisekunden. Wirft {@link Terrain.Unfit}, wenn auf dem Platz kein Haus geht.
     *
     * @param marks welchen Zustand jeder Chunk zeigt. Nach einem Absturz können das verschiedene sein
     */
    static Design design(Lot lot, Backup before, Map<Long, Integer> marks) {
        Site site = Terrain.site(before, lot.place());
        House house = House.plan(lot.commission(site, lot.now()))
            .orElseThrow(() -> new Terrain.Unfit("Auf diesem Grundstück hat kein Haus Platz, es ist zu klein oder zu uneben"));
        Set<Pos> cleared = new HashSet<>();
        List<Step> removed = new ArrayList<>();
        Set<Pos> open = new HashSet<>();
        Set<Integer> shown = new HashSet<>(marks.values());
        shown.remove(lot.stand());
        for (int number : shown) {
            Predicate<Pos> own = pos -> marks.get(chunkKey(lot, pos)) == number;
            Optional<Lot.State> state = lot.shown(number);
            if (state.isEmpty()) {
                house.columns().stream().filter(own).forEach(cleared::add);
                house.blocks().keySet().stream().filter(own).forEach(open::add);
                continue;
            }
            Extension extension = Extension.between(House.plan(lot.commission(site, state.get())).orElseThrow(), house);
            house.freshColumns(extension.before()).stream().filter(own).forEach(cleared::add);
            extension.removed().stream().filter(step -> own.test(step.pos())).forEach(removed::add);
            extension.placed().stream().map(Step::pos).filter(own).forEach(open::add);
        }
        removed.sort((a, b) -> Integer.compare(b.pos().y(), a.pos().y()));
        List<Step> placed = house.steps().stream().filter(step -> open.contains(step.pos())).toList();
        Map<String, Material> materials = new HashMap<>();
        Stream.concat(house.steps().stream(), removed.stream()).forEach(step ->
            materials.computeIfAbsent(step.block(), block -> Bukkit.createBlockData(block).getMaterial()));
        return new Design(lot, before, house, new HousePlan(house, placed, cleared), removed, placed, materials, settled(lot, marks));
    }

    /** Auftrag zum Zurücknehmen. Braucht keinen Plan, geht also auch, wenn ein Update den Generator geändert hat. */
    static Design undo(Lot lot, Backup before, Map<Long, Integer> marks) {
        Set<Long> settled = settled(lot, marks);
        Set<Pos> used = lot.columns().stream().filter(column -> !settled.contains(chunkKey(lot, column))).collect(Collectors.toSet());
        return new Design(lot, before, null, new Clearance(lot.place().extent(), used), List.of(), List.of(), Map.of(), settled);
    }

    private static Set<Long> settled(Lot lot, Map<Long, Integer> marks) {
        return marks.entrySet().stream().filter(mark -> mark.getValue() == lot.stand()).map(Map.Entry::getKey).collect(Collectors.toSet());
    }

    private static long chunkKey(Lot lot, Pos pos) {
        return Backup.chunkKey(lot.place().x() + pos.x(), lot.place().z() + pos.z());
    }

    private final Plugin plugin;
    private final PlacedLogs logs;
    private final World world;
    private final Design design;
    private final Deque<Step> removing;
    private final Map<Pos, Material> old = new HashMap<>();
    private final Set<Pos> building = new HashSet<>();
    private Lot lot;
    private Builder builder;
    private boolean cleared;

    Worksite(Plugin plugin, PlacedLogs logs, World world, Design design) {
        this.plugin = plugin;
        this.logs = logs;
        this.world = world;
        this.design = design;
        lot = design.lot;
        removing = new ArrayDeque<>(design.removed);
        design.removed.forEach(step -> old.put(step.pos(), material(step)));
        design.placed.forEach(step -> building.add(step.pos()));
        keepLoaded(true);
    }

    Lot lot() {
        return lot;
    }

    void change(Lot next) {
        lot = next;
    }

    // -------------------------------------------------------------------- Ablauf

    /** Liefert true, sobald der Auftrag erledigt ist. */
    boolean tick() {
        if (!isReady()) {
            return false;
        }
        if (lot.work() == Lot.Work.WEG) {
            return restore();
        }
        if (!strip()) {
            return false;
        }
        if (builder == null) {
            logs.forget(design.removed.stream().map(step -> block(step.pos())).toList());
            rememberLogs();
            builder = new Builder(this, design.plan, TICK_NANOS);
        }
        if (!(lot.quick() ? builder.rush(TICK_NANOS) : builder.tick())) {
            return false;
        }
        // Wer beim Bauen einen Stamm wegschlägt, bringt das Gedächtnis durcheinander
        rememberLogs();
        return true;
    }

    /** Stämme des Hauses sind keine Bäume, sonst räumt sie der Förster. Gilt schon, bevor sie stehen, auch nach einem Neustart. */
    private void rememberLogs() {
        logs.remember(design.house.blocks().entrySet().stream()
            .filter(entry -> Tag.LOGS.isTagged(design.materials.get(entry.getValue())))
            .map(entry -> block(entry.getKey())).toList());
    }

    /** Alle gemerkten Stämme in den Spalten eines Bauplans. Die Chunks müssen geladen sein. */
    static List<Block> rememberedLogs(PlacedLogs logs, World world, Lot.Place place, BuildPlan plan) {
        List<Block> found = new ArrayList<>();
        int reach = place.extent();
        for (int x = place.x() - reach >> 4; x <= place.x() + reach >> 4; x++) {
            for (int z = place.z() - reach >> 4; z <= place.z() + reach >> 4; z++) {
                logs.all(world.getChunkAt(x, z)).stream().filter(log -> Math.abs(log.getX() - place.x()) <= reach
                    && Math.abs(log.getZ() - place.z()) <= reach && plan.usesColumn(log.getX() - place.x(), log.getZ() - place.z())).forEach(found::add);
            }
        }
        return found;
    }

    /** Beim Umbau zuerst alles weg, was sich ändert: Der Bautrupp erkennt nur die Art eines Blocks, nicht seine Lage. */
    private boolean strip() {
        long start = System.nanoTime();
        for (Step step = removing.peek(); step != null; step = removing.peek()) {
            if (System.nanoTime() - start > TICK_NANOS) {
                return false;
            }
            removing.poll();
            Block block = block(step.pos());
            if (block.getType() == material(step)) {
                rescue(block);
                BlockData natural = design.before.at(step.pos().x(), step.pos().y(), step.pos().z());
                // Über dem Fußboden kommt der Hang nicht zurück, dort ist jetzt ein Zimmer
                boolean open = natural == null || Area.isRemovable(natural.getMaterial())
                    || step.pos().y() > design.plan.level(step.pos().x(), step.pos().z());
                block.setBlockData(open ? Material.AIR.createBlockData() : natural, false);
                // Schnee, der auf das alte Dach gefallen ist, hinge sonst in der Luft
                Pos above = new Pos(step.pos().x(), step.pos().y() + 1, step.pos().z());
                if (block(above).getType() == Material.SNOW && design.plan.blockAt(above) == null) {
                    block(above).setType(Material.AIR, false);
                }
            }
        }
        return true;
    }

    /** Was in einem Fass liegt, das gleich wegkommt, wandert in die übrigen Behälter des Hauses, notfalls fällt es heraus. */
    private void rescue(Block block) {
        if (!(block.getState(false) instanceof BlockInventoryHolder holder) || holder.getInventory().isEmpty()) {
            return;
        }
        List<ItemStack> left = items(holder.getInventory());
        for (Inventory store : stores()) {
            left = List.copyOf(store.addItem(left.toArray(ItemStack[]::new)).values());
        }
        holder.getInventory().clear();
        left.forEach(item -> world.dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), item));
    }

    private static List<ItemStack> items(Inventory inventory) {
        return Arrays.stream(inventory.getContents()).filter(item -> item != null && !item.isEmpty()).map(ItemStack::clone).toList();
    }

    /** Fässer und Truhen, die beim Umbau stehen bleiben. */
    private List<Inventory> stores() {
        Set<Pos> going = new HashSet<>();
        design.removed.forEach(step -> going.add(step.pos()));
        List<Inventory> stores = new ArrayList<>();
        design.house.blocks().forEach((pos, state) -> {
            if ((state.startsWith("barrel") || state.startsWith("chest")) && !going.contains(pos)
                && block(pos).getState(false) instanceof BlockInventoryHolder holder) {
                stores.add(holder.getInventory());
            }
        });
        return stores;
    }

    /** Passt der Inhalt der Behälter, die wegkommen, in die übrigen? Liefert die Stelle, an der es klemmt, oder null. */
    private String overflow() {
        List<Inventory> room = stores().stream().map(store -> {
            Inventory copy = Bukkit.createInventory(null, InventoryType.CHEST);
            for (int slot = 0; slot < store.getSize(); slot++) {
                ItemStack item = store.getItem(slot);
                copy.setItem(slot, item == null ? null : item.clone());
            }
            return copy;
        }).toList();
        for (Step step : design.removed) {
            Block block = block(step.pos());
            if (block.getType() == material(step) && block.getState(false) instanceof BlockInventoryHolder holder) {
                List<ItemStack> left = items(holder.getInventory());
                for (Inventory store : room) {
                    left = List.copyOf(store.addItem(left.toArray(ItemStack[]::new)).values());
                }
                if (!left.isEmpty()) {
                    return spot(step.pos());
                }
            }
        }
        return null;
    }

    private boolean restore() {
        if (!cleared) {
            cleared = true;
            dismissCrew();
            containers().forEach(this::empty);
            // Unter ihnen verschwindet gleich das Haus
            world.getPlayers().stream().filter(player -> distance(player.getLocation()) == 0).forEach(player ->
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, SOFT_LANDING, 0, true, false)));
        }
        if (!design.before.restore(this, design.plan, TICK_NANOS)) {
            return false;
        }
        logs.forget(rememberedLogs(logs, world, lot.place(), design.plan));
        return true;
    }

    /** Was noch in den Behältern lag, liegt danach auf der Straße vor dem Grundstück. */
    private void empty(BlockInventoryHolder holder) {
        List<ItemStack> items = items(holder.getInventory());
        holder.getInventory().clear();
        Lot.Place place = lot.place();
        int x = place.x() + place.street().dx * (place.back() + 1);
        int z = place.z() + place.street().dz * (place.back() + 1);
        Location street = new Location(world, x + 0.5, world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1.2, z + 0.5);
        items.forEach(item -> world.dropItem(street, item));
    }

    /** Warum hier nicht umgebaut werden kann, oder null. Nur vor dem ersten Handgriff fragen. */
    String objection() {
        Set<Pos> foreign = new LinkedHashSet<>();
        Stream.concat(old.keySet().stream(), building.stream()).filter(pos -> isForeign(pos, block(pos))).forEach(foreign::add);
        Lot.Place place = lot.place();
        for (Pos column : design.plan.columns()) {
            int highest = world.getHighestBlockYAt(place.x() + column.x(), place.z() + column.z(), HeightMap.WORLD_SURFACE) - place.floor();
            for (int y = highest; y > column.y(); y--) {
                Pos pos = new Pos(column.x(), y, column.z());
                if (isForeign(pos, block(pos))) {
                    foreign.add(pos);
                }
            }
        }
        if (!foreign.isEmpty()) {
            int more = foreign.size() - SPOTS;
            return "Wo umgebaut wird, steht etwas, das nicht zum Haus gehört" + foreign.stream().limit(SPOTS).map(this::spot).collect(Collectors.joining(","))
                + (more > 0 ? " und an " + more + (more == 1 ? " weiteren Stelle" : " weiteren Stellen") : "");
        }
        String full = overflow();
        return full == null ? null : "Beim Umbau kommt ein Behälter weg, dessen Inhalt nirgends mehr hineinpasst" + full;
    }

    /** Weder vom Haus noch gewachsen, das hat also jemand hingestellt. */
    private boolean isForeign(Pos pos, Block block) {
        Material now = block.getType();
        String planned = design.plan.blockAt(pos);
        Material own = planned == null ? null : design.materials.get(planned);
        BlockData natural = design.before.at(pos.x(), pos.y(), pos.z());
        if (now.isAir() || now == own || now == old.get(pos) || natural != null && now == natural.getMaterial() || Area.isWater(now)) {
            return false;
        }
        if (Area.isRemovable(now)) {
            return HARVEST.contains(now) || Tag.LOGS.isTagged(now) && logs.contains(block);
        }
        return !(SOIL.contains(now) && (SOIL.contains(own) || SOIL.contains(old.get(pos)) || natural != null && SOIL.contains(natural.getMaterial())));
    }

    /** Fremdes bleibt auch dann stehen, wenn es erst während der Arbeit oder vor einem Neustart dazukam. */
    @Override
    public boolean spares(Pos pos, BlockData next) {
        if (lot.work() == Lot.Work.WEG) {
            return design.settled.contains(chunkKey(lot, pos));
        }
        Block block = block(pos);
        boolean fills = !next.getMaterial().isAir() && design.plan.blockAt(pos) == null;
        if (fills) {
            // Wo Fels war und jetzt ein Hohlraum ist, hat jemand einen Keller gegraben
            BlockData natural = design.before.at(pos.x(), pos.y(), pos.z());
            return natural != null && natural.getMaterial().isSolid() && !block.isSolid() || isForeign(pos, block);
        }
        return isForeign(pos, block) && !(block.getType() == Builder.FILLING && pos.y() <= design.plan.level(pos.x(), pos.z()));
    }

    private Material material(Step step) {
        return design.materials.get(step.block());
    }

    /** Bild oder Rüstungsständer, wo gebaut werden soll, oder null. */
    Location decoration() {
        Lot.Place place = lot.place();
        int reach = place.extent();
        BoundingBox box = new BoundingBox(place.x() - reach, place.floor() - Site.MAX_SLOPE, place.z() - reach, place.x() + reach + 1,
            place.floor() + 40, place.z() + reach + 1);
        return world.getNearbyEntities(box, other -> (other instanceof Hanging || other instanceof ArmorStand) && isInTheWay(other)).stream()
            .map(Entity::getLocation).findFirst().orElse(null);
    }

    /** Steht dort, wo geräumt oder etwas gesetzt wird. */
    private boolean isInTheWay(Entity entity) {
        Location spot = entity.getLocation();
        Pos pos = new Pos(spot.getBlockX() - lot.place().x(), spot.getBlockY() - lot.place().floor(), spot.getBlockZ() - lot.place().z());
        return building.contains(pos) || design.plan.usesColumn(pos.x(), pos.z())
            && (lot.work() == Lot.Work.BAU || pos.y() > design.plan.level(pos.x(), pos.z()));
    }

    /** Wer beim Umbau nicht im Weg ist, muss nicht hinaus. */
    @Override
    public boolean isAtHome(Entity entity) {
        return lot.work() == Lot.Work.UMBAU && !isInTheWay(entity);
    }

    /** Truhen, Öfen und Ähnliches, in denen noch etwas liegt und die beim Zurücknehmen verschwinden. */
    private List<BlockInventoryHolder> containers() {
        List<BlockInventoryHolder> found = new ArrayList<>();
        Lot.Place place = lot.place();
        int reach = place.extent();
        for (int x = place.x() - reach >> 4; x <= place.x() + reach >> 4; x++) {
            for (int z = place.z() - reach >> 4; z <= place.z() + reach >> 4; z++) {
                for (BlockState state : world.getChunkAt(x, z).getTileEntities(block ->
                    design.plan.usesColumn(block.getX() - place.x(), block.getZ() - place.z()), false)) {
                    BlockData natural = design.before.at(state.getX() - place.x(), state.getY() - place.floor(), state.getZ() - place.z());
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

    /** Eine Truhe oder ein Ofen, in dem noch etwas liegt, oder null. */
    String belongings() {
        return containers().stream().findFirst().map(holder -> {
            Block block = holder.getBlock();
            return " (" + block.getX() + " " + block.getY() + " " + block.getZ() + ")";
        }).orElse(null);
    }

    // ------------------------------------------------------------- Stand der Chunks

    /** Welchen Zustand die Chunks des Hauses zeigen, 0 heißt keinen. Lädt sie. Im Haupt-Thread aufrufen. */
    static CompletableFuture<Map<Long, Integer>> marks(Plugin plugin, World world, Lot lot) {
        Map<Long, Integer> marks = new HashMap<>();
        return CompletableFuture.allOf(chunks(lot).map(chunk -> world.getChunkAtAsync(chunk[0], chunk[1]).thenAccept(loaded ->
            marks.put(Backup.chunkKey(chunk[0] << 4, chunk[1] << 4),
                loaded.getPersistentDataContainer().getOrDefault(markKey(plugin, lot), PersistentDataType.INTEGER, 0))))
            .toArray(CompletableFuture[]::new)).thenApply(nothing -> marks);
    }

    /** Alles steht. Die Notiz liegt im Chunk, kommt also zugleich mit den Blöcken auf die Platte. */
    void mark() {
        chunks(lot).forEach(chunk -> world.getChunkAt(chunk[0], chunk[1]).getPersistentDataContainer()
            .set(markKey(plugin, lot), PersistentDataType.INTEGER, lot.stand()));
    }

    /** Meldet den Pokerraum oder dass es ihn nicht mehr gibt. */
    void report(Dens dens) {
        Lot.Place place = lot.place();
        dens.forget(world, table -> place.owns(table.x() - place.x(), table.z() - place.z()));
        if (lot.work() != Lot.Work.WEG) {
            design.house.den().ifPresent(den -> dens.remember(world, den.moved(place.x(), place.floor(), place.z())));
        }
    }

    /** Das Haus ist endgültig vergessen. Die Chunks waren gerade geladen. */
    static void unmark(Plugin plugin, World world, Lot lot) {
        chunks(lot).forEach(chunk -> world.getChunkAt(chunk[0], chunk[1]).getPersistentDataContainer().remove(markKey(plugin, lot)));
    }

    private static NamespacedKey markKey(Plugin plugin, Lot lot) {
        return new NamespacedKey(plugin, "haus_" + lot.id());
    }

    private static Stream<int[]> chunks(Lot lot) {
        Lot.Place place = lot.place();
        int reach = place.extent();
        return IntStream.rangeClosed(place.x() - reach >> 4, place.x() + reach >> 4).boxed().flatMap(x ->
            IntStream.rangeClosed(place.z() - reach >> 4, place.z() + reach >> 4).mapToObj(z -> new int[] {x, z}));
    }

    private String spot(Pos pos) {
        Lot.Place place = lot.place();
        return " (" + (place.x() + pos.x()) + " " + (place.floor() + pos.y()) + " " + (place.z() + pos.z()) + ")";
    }

    /** Nimmt Trupp und Anzeigen weg, was steht bleibt stehen. */
    void dismissCrew() {
        if (builder != null) {
            builder.release().forEach(Figure::remove);
            builder = null;
        }
    }

    double progress() {
        return builder == null ? 0 : builder.progress();
    }

    String activity() {
        return lot.work() == Lot.Work.WEG ? "Die Landschaft kommt zurück" : builder == null ? "Der Platz wird vorbereitet" : builder.activity();
    }

    boolean employs(Entity entity) {
        return builder != null && builder.employs(entity);
    }

    private boolean isReady() {
        Lot.Place place = lot.place();
        int reach = place.extent() + 1;
        for (int x = place.x() - reach >> 4; x <= place.x() + reach >> 4; x++) {
            for (int z = place.z() - reach >> 4; z <= place.z() + reach >> 4; z++) {
                if (!world.isChunkLoaded(x, z) || !world.getChunkAt(x, z).isEntitiesLoaded()) {
                    return false;
                }
            }
        }
        return true;
    }

    void keepLoaded(boolean loaded) {
        Lot.Place place = lot.place();
        int reach = place.extent() + 1;
        for (int x = place.x() - reach >> 4; x <= place.x() + reach >> 4; x++) {
            for (int z = place.z() - reach >> 4; z <= place.z() + reach >> 4; z++) {
                if (loaded) {
                    world.addPluginChunkTicket(x, z, plugin);
                } else {
                    world.removePluginChunkTicket(x, z, plugin);
                }
            }
        }
    }

    // ---------------------------------------------------------------------- Platz

    double distance(Location location) {
        return distance(lot, location);
    }

    /** Abstand zum Grundstück, 0 darauf, unendlich in einer anderen Welt. */
    static double distance(Lot lot, Location location) {
        Lot.Place place = lot.place();
        return location.getWorld().getUID().equals(place.world())
            ? Math.max(0, Math.hypot(location.getX() - place.x(), location.getZ() - place.z()) - place.extent())
            : Double.POSITIVE_INFINITY;
    }

    @Override
    public World world() {
        return world;
    }

    @Override
    public int floor() {
        return lot.place().floor();
    }

    @Override
    public Block block(Pos pos) {
        Lot.Place place = lot.place();
        return world.getBlockAt(place.x() + pos.x(), place.floor() + pos.y(), place.z() + pos.z());
    }

    @Override
    public Location at(double x, double y, double z, float yaw) {
        Lot.Place place = lot.place();
        return new Location(world, place.x() + 0.5 + x, place.floor() + y, place.z() + 0.5 + z, yaw, 0);
    }

    @Override
    public double standingHeight(double x, double z) {
        int blockX = (int) Math.round(x);
        int blockZ = (int) Math.round(z);
        for (int y = Site.MAX_SLOPE; y >= -Site.MAX_SLOPE; y--) {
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
