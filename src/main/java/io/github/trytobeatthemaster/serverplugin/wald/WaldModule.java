package io.github.trytobeatthemaster.serverplugin.wald;

import io.github.trytobeatthemaster.serverplugin.gebiet.RegionModule;
import io.github.trytobeatthemaster.serverplugin.wald.Growth.Seedling;
import io.github.trytobeatthemaster.serverplugin.wald.TreePlan.Pos;
import io.github.trytobeatthemaster.serverplugin.welten.Mode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Aus Setzlingen wachsen eigene Bäume, siehe {@link TreeKind}. Gilt in Survival und Kreativ, nicht in der Spielwelt. */
public final class WaldModule implements Listener {

    /** Für alle wachsenden Bäume zusammen. */
    private static final int BLOCKS_PER_TICK = 300;
    private static final int WARM_UP = 5;
    /** So viel Rechenzeit je Tick dürfen Bäume beim Aussuchen ihrer Form brauchen, der letzte darf überziehen. */
    private static final long PLANNING = 10_000_000;

    private final JavaPlugin plugin;
    private final PlacedLogs placed;
    private final RegionModule regions;
    private final Path file;
    private final List<Growth> growing = new ArrayList<>();
    /** Beginnen im nächsten Tick, bis dahin stehen ihre Setzlinge noch. */
    private final List<Growth> waiting = new ArrayList<>();
    /** Aus der Datei gelesen, aber noch nicht fertig geladen. */
    private final List<Seedling> interrupted = new ArrayList<>();
    private BukkitTask task;
    private int planningTick;
    private long planned;

    public WaldModule(JavaPlugin plugin, PlacedLogs placed, RegionModule regions) {
        this.plugin = plugin;
        this.regions = regions;
        this.placed = placed;
        file = plugin.getDataFolder().toPath().resolve("wald").resolve("wachsend.txt");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        resume();
        // Ein paarmal vorab gerechnet, sonst ruckelt der erste große Baum nach dem Start
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            for (int seed = 0; seed < WARM_UP; seed++) {
                for (TreeKind kind : TreeKind.values()) {
                    kind.plan(seed);
                }
            }
        });
    }

    /** Was gerade wächst, steht danach ganz da. */
    public void disable() {
        growing.forEach(Growth::finish);
        growing.clear();
        save();
        // Was jetzt noch lädt, kommt beim nächsten Mal dran
        interrupted.clear();
    }

    // --------------------------------------------------------------- Setzlinge

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onGrow(StructureGrowEvent event) {
        Location at = event.getLocation();
        World world = at.getWorld();
        Wood wood = Wood.ofSapling(name(world, at.getBlockX(), at.getBlockY(), at.getBlockZ()));
        if (wood == null || Mode.of(world) == null) {
            return;
        }
        if (waiting.stream().anyMatch(growth -> isPartOf(growth.seedling, at))) {
            // Zweimal Knochenmehl im selben Augenblick
            event.getBlocks().clear();
            return;
        }
        int[] corner = square(world, wood, at.getBlockX(), at.getBlockY(), at.getBlockZ());
        TreeKind chosen = Choice.pick(wood, corner != null, ThreadLocalRandom.current());
        if (chosen == null) {
            return;
        }
        if (planningTick != Bukkit.getCurrentTick()) {
            planningTick = Bukkit.getCurrentTick();
            planned = 0;
        }
        if (planned > PLANNING) {
            // Zu viele auf einmal, etwa aus vielen Werfern: Setzling und Knochenmehl bleiben, er wächst beim nächsten Versuch
            event.setCancelled(true);
            return;
        }
        long start = System.nanoTime();
        Growth growth = place(chosen, at, corner);
        planned += System.nanoTime() - start;
        if (growth == null) {
            return;
        }
        // Nicht abbrechen, sonst bliebe das Knochenmehl. Gesetzt wird erst, wenn der Server hier fertig ist
        event.getBlocks().clear();
        waiting.add(growth);
        Bukkit.getScheduler().runTask(plugin, () -> begin(growth));
    }

    /** Die gewählte Form oder die nächstkleinere, die hier Platz hat. null, wenn nur der gewohnte Baum bleibt. */
    private Growth place(TreeKind chosen, Location at, int[] corner) {
        World world = at.getWorld();
        for (TreeKind kind : Choice.withSmaller(chosen)) {
            boolean square = corner != null && kind.isGiant();
            Seedling seedling = new Seedling(world, square ? corner[0] : at.getBlockX(), at.getBlockY(), square ? corner[1] : at.getBlockZ(),
                kind, ThreadLocalRandom.current().nextLong(), square);
            TreePlan plan = kind.plan(seedling.seed());
            Surroundings surroundings = new Surroundings(world, seedling.x(), seedling.y(), seedling.z(), kind.wood(), seedling.saplings(),
                placed.in(world));
            TreePlan fitted = surroundings.isTooClose(plan) ? null : plan.fitted(block ->
                regions.crosses(world, seedling.x(), seedling.z(), seedling.x() + block.x(), seedling.z() + block.z())
                    ? TreePlan.Room.TAKEN : surroundings.room(block));
            if (fitted == null) {
                continue;
            }
            Growth growth = new Growth(seedling, fitted);
            if (Stream.concat(growing.stream(), waiting.stream()).noneMatch(growth::crosses)) {
                return growth;
            }
        }
        return null;
    }

    private void begin(Growth growth) {
        waiting.remove(growth);
        if (!growth.seedling.isPlanted()) {
            // Jemand war schneller und hat ihn ausgegraben
            return;
        }
        growing.add(growth);
        save();
        growth.begin();
        if (task == null) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 0, 1);
        }
    }

    private void tick() {
        int budget = BLOCKS_PER_TICK;
        boolean finished = false;
        for (Iterator<Growth> all = growing.iterator(); all.hasNext(); ) {
            Growth growth = all.next();
            budget -= growth.grow(budget);
            if (growth.isDone()) {
                all.remove();
                finished = true;
            }
        }
        if (finished) {
            save();
        }
        if (growing.isEmpty()) {
            task.cancel();
            task = null;
        }
    }

    private static boolean isPartOf(Seedling seedling, Location at) {
        return seedling.world().equals(at.getWorld()) && seedling.saplings().contains(
            new Pos(at.getBlockX() - seedling.x(), at.getBlockY() - seedling.y(), at.getBlockZ() - seedling.z()));
    }

    /** Kleiner Blick auf den Platz am Stamm, ohne einen ganzen Baum zu entwerfen. */
    public static String outlook(Block block) {
        World world = block.getWorld();
        int x = block.getX();
        int y = block.getY();
        int z = block.getZ();
        Wood wood = Wood.ofSapling(name(world, x, y, z));
        if (wood == null) {
            return null;
        }
        for (int dx : new int[] {-1, 1}) {
            for (int dz : new int[] {-1, 1}) {
                if (!world.isChunkLoaded(x + dx >> 4, z + dz >> 4)) {
                    return null;
                }
            }
        }
        int[] corner = square(world, wood, x, y, z);
        if (corner == null && wood.needsFour()) {
            return wood.title() + " braucht ein Quadrat aus gleichen Setzlingen.";
        }
        int width = corner == null ? 1 : 2;
        for (int i = 0; i < width * width; i++) {
            for (int up = 1; up <= (corner == null ? 5 : 10); up++) {
                int bx = corner == null ? x : corner[0] + i % 2;
                int bz = corner == null ? z : corner[1] + i / 2;
                if (y + up >= world.getMaxHeight() || !Surroundings.isSoft(world, bx, y + up, bz)) {
                    return wood.title() + " braucht nach oben mehr Platz.";
                }
            }
        }
        return TreeKind.of(wood).stream().filter(kind -> kind.isGiant() == (corner != null))
            .findFirst().map(TreeKind::title).orElse(wood.title()) + " · Der Stamm hat hier Platz.";
    }

    /** Ecke mit dem kleinsten x und z, wenn der Setzling zu vieren im Quadrat gehört, sonst null. */
    private static int[] square(World world, Wood wood, int x, int y, int z) {
        for (int cornerX = x - 1; cornerX <= x; cornerX++) {
            for (int cornerZ = z - 1; cornerZ <= z; cornerZ++) {
                if (isSapling(world, wood, cornerX, y, cornerZ) && isSapling(world, wood, cornerX + 1, y, cornerZ)
                    && isSapling(world, wood, cornerX, y, cornerZ + 1) && isSapling(world, wood, cornerX + 1, y, cornerZ + 1)) {
                    return new int[] {cornerX, cornerZ};
                }
            }
        }
        return null;
    }

    private static boolean isSapling(World world, Wood wood, int x, int y, int z) {
        return name(world, x, y, z).equals(wood.sapling());
    }

    private static String name(World world, int x, int y, int z) {
        return world.getType(x, y, z).getKey().getKey();
    }

    // ---------------------------------------------------------------- Absturz

    private void save() {
        List<String> lines = new ArrayList<>();
        interrupted.forEach(seedling -> lines.add(line(seedling)));
        growing.forEach(growth -> lines.add(line(growth.seedling)));
        try {
            if (lines.isEmpty()) {
                Files.deleteIfExists(file);
                return;
            }
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling("wachsend.tmp");
            Files.write(temp, lines);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Wachsende Bäume nicht gespeichert", e);
        }
    }

    private static String line(Seedling seedling) {
        return String.join(";", seedling.world().getUID().toString(), "" + seedling.x(), "" + seedling.y(), "" + seedling.z(),
            seedling.kind().name(), "" + seedling.seed(), "" + seedling.square());
    }

    private void resume() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file)) {
                Seedling seedling = parse(line);
                if (seedling != null) {
                    interrupted.add(seedling);
                    resume(seedling);
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Wachsende Bäume nicht lesbar", e);
        }
    }

    private Seedling parse(String line) {
        try {
            String[] parts = line.split(";");
            World world = Bukkit.getWorld(UUID.fromString(parts[0]));
            TreeKind kind = TreeKind.byId(parts[4]);
            return world == null || kind == null ? null : new Seedling(world, Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                Integer.parseInt(parts[3]), kind, Long.parseLong(parts[5]), Boolean.parseBoolean(parts[6]));
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Wachsender Baum nicht lesbar: " + line);
            return null;
        }
    }

    /** Der Server ist mitten im Wachsen stehen geblieben. Je nachdem, was gespeichert wurde, fehlt alles oder nur ein Teil. */
    private void resume(Seedling seedling) {
        TreePlan plan = seedling.kind().plan(seedling.seed());
        int reach = plan.reach() + Surroundings.DISTANCE;
        List<CompletableFuture<?>> chunks = new ArrayList<>();
        for (int x = seedling.x() - reach >> 4; x <= seedling.x() + reach >> 4; x++) {
            for (int z = seedling.z() - reach >> 4; z <= seedling.z() + reach >> 4; z++) {
                chunks.add(seedling.world().getChunkAtAsync(x, z));
            }
        }
        CompletableFuture.allOf(chunks.toArray(CompletableFuture[]::new)).whenComplete((loaded, problem) -> {
            if (!plugin.isEnabled() || !interrupted.remove(seedling)) {
                return;
            }
            if (problem == null && isStillThere(seedling, plan)) {
                Growth growth = new Growth(seedling, rest(seedling, plan));
                growth.begin();
                growth.finish();
                plugin.getLogger().info("Baum bei " + seedling.x() + " " + seedling.y() + " " + seedling.z() + " ist fertig gewachsen");
            }
            save();
        });
    }

    /** Setzling oder Fuß des Stamms. Fehlt beides, hat die Welt den Setzling nie gespeichert und der Spieler hat ihn noch. */
    private static boolean isStillThere(Seedling seedling, TreePlan plan) {
        return seedling.isPlanted() || plan.blocks().stream().anyMatch(block -> block.y() == 0 && block.part().isWood()
            && seedling.saplings().contains(block.pos()) && isPlaced(seedling, block));
    }

    /** Was schon steht, bleibt stehen, der Rest wird wieder eingepasst. */
    private TreePlan rest(Seedling seedling, TreePlan plan) {
        Surroundings surroundings = new Surroundings(seedling.world(), seedling.x(), seedling.y(), seedling.z(), seedling.kind().wood(),
            seedling.saplings(), placed.in(seedling.world()));
        TreePlan fitted = plan.fitted(block -> isPlaced(seedling, block) ? TreePlan.Room.FREE : surroundings.room(block));
        return fitted == null ? new TreePlan(List.of()) : fitted;
    }

    private static boolean isPlaced(Seedling seedling, TreePlan.Block block) {
        return seedling.type(block.pos()).getKey().getKey().equals(block.name());
    }
}
