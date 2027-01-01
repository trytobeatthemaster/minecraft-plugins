package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Builder;
import io.github.trytobeatthemaster.serverplugin.bautrupp.CrewWorkEvent;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Figure;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Ground;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Strukturen, die gerade von Villagern gebaut werden. Geht nach Neuladen und Neustart weiter. */
final class Worksites implements Listener {

    static final int MOST = 3;
    private static final int AUDIENCE = 100;
    /** Minecraft speichert jeden geänderten Chunk nach spätestens 6000 Ticks. */
    private static final int SAVED_TICKS = 7000;
    /** So hoch kann ein Hang über dem Boden liegen, den der Trupp noch abträgt. */
    private static final int MAX_HILL = 26;

    /** Alles, was nötig ist, um denselben Bau noch einmal zu beginnen. permit: gekaufter Bauplan oder null. */
    private record Order(String id, UUID world, int x, int floor, int z, long seed, int turns, UUID permit) {

        String line() {
            return id + ";" + world + ";" + x + ";" + floor + ";" + z + ";" + seed + ";" + turns
                + (permit == null ? "" : ";" + permit);
        }

        static Order parse(String line) {
            String[] part = line.split(";");
            return new Order(part[0], UUID.fromString(part[1]), Integer.parseInt(part[2]), Integer.parseInt(part[3]),
                Integer.parseInt(part[4]), Long.parseLong(part[5]), Integer.parseInt(part[6]),
                part.length > 7 ? UUID.fromString(part[7]) : null);
        }
    }

    private record Spot(World world, int x, int floor, int z) implements Ground {

        @Override
        public Block block(Pos pos) {
            return world.getBlockAt(x + pos.x(), floor + pos.y(), z + pos.z());
        }

        @Override
        public Location at(double dx, double dy, double dz, float yaw) {
            return new Location(world, x + 0.5 + dx, floor + dy, z + 0.5 + dz, yaw, 0);
        }

        @Override
        public double standingHeight(double dx, double dz) {
            for (int y = MAX_HILL; y >= -Builder.DEPTH; y--) {
                Block block = block(new Pos((int) Math.round(dx), y, (int) Math.round(dz)));
                if (block.isSolid() && !Area.isVegetation(block.getType())) {
                    return y + 1;
                }
            }
            return 1;
        }

        @Override
        public void placed(Pos pos, BlockData data) {
            if (!data.getMaterial().isAir()) {
                Bukkit.getPluginManager().callEvent(new CrewWorkEvent(block(pos), false));
            }
        }
    }

    private record Site(Order order, Spot spot, PlanBuilding.PlanShape shape, int extent, Builder builder) {
    }

    /** Fertig, aber erst ab until sicher auf der Platte. */
    private record Finished(Order order, int until) {
    }

    private final JavaPlugin plugin;
    private final ChristmasModule module;
    private final Path file;
    private final List<Site> sites = new ArrayList<>();
    /** Aufträge, die gerade nicht laufen können, etwa weil ihre Welt fehlt. */
    private final List<Order> waiting = new ArrayList<>();
    /** Bezahlte Bauten, die nach einem Absturz noch einmal ergänzt würden, statt mit dem Plan verloren zu sein. */
    private final List<Finished> finished = new ArrayList<>();

    Worksites(JavaPlugin plugin, ChristmasModule module, Path file) {
        this.plugin = plugin;
        this.module = module;
        this.file = file;
        resume();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    boolean isFull() {
        return sites.size() >= MOST;
    }

    /** Der Platz muss geprüft und sein Unterbau fertig sein. permit: gekaufter Bauplan oder null. */
    void start(PlanBuilding.PlanShape shape, World world, int x, int floor, int z, UUID permit) {
        open(new Order(shape.id(), world.getUID(), x, floor, z, shape.seed(), shape.quarterTurns(), permit), shape, world);
        write();
    }

    /** Ob mit diesem gekauften Bauplan gerade gebaut wird. */
    boolean uses(UUID permit) {
        return orders().anyMatch(order -> permit.equals(order.permit()));
    }

    private Stream<Order> orders() {
        return Stream.of(waiting.stream(), sites.stream().map(Site::order), finished.stream().map(Finished::order))
            .flatMap(orders -> orders);
    }

    boolean overlaps(World world, int x, int z, int reach) {
        return sites.stream().anyMatch(site -> site.spot().world().equals(world)
            && Math.abs(site.spot().x() - x) <= reach + site.extent() && Math.abs(site.spot().z() - z) <= reach + site.extent());
    }

    private void open(Order order, PlanBuilding.PlanShape shape, World world) {
        CrewPlan plan = new CrewPlan(shape.title(), shape.blocks(), shape.columns());
        Spot spot = new Spot(world, order.x(), order.floor(), order.z());
        keepLoaded(spot, plan.extent(), true);
        sites.add(new Site(order, spot, shape, plan.extent(), new Builder(spot, plan)));
    }

    private void tick() {
        settle(plugin.getServer().getCurrentTick());
        for (Site site : List.copyOf(sites)) {
            if (!hasEntities(site)) {
                continue;
            }
            boolean done;
            try {
                done = site.builder().tick();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.SEVERE, "Bau von " + site.order().id() + " abgebrochen", e);
                sites.remove(site);
                close(site);
                write();
                refund(site.order());
                continue;
            }
            if (done) {
                UUID permit = site.order().permit();
                sites.remove(site);
                if (permit != null) {
                    finished.add(new Finished(site.order(), plugin.getServer().getCurrentTick() + SAVED_TICKS));
                }
                // Erst austragen, damit nach einem Absturz nichts doppelt eingerichtet wird
                write();
                close(site);
                Spot spot = site.spot();
                // In gekauften Bauten sind die Kisten leer, sonst könnte man Schätze und Quest-Gegenstände kaufen
                site.shape().furnish(new Area(spot.world()), spot.x(), spot.floor(), spot.z(), permit == null);
                module.built(spot.center());
                for (Player player : spot.world().getPlayers()) {
                    if (player.getLocation().distance(spot.center()) < AUDIENCE) {
                        player.sendMessage(Component.text(site.shape().title() + " ist fertig!", NamedTextColor.GREEN));
                    }
                }
            }
        }
    }

    /** Streicht bezahlte Pläne, deren Bau inzwischen gespeichert ist. */
    private void settle(int now) {
        List<Finished> saved = finished.stream().filter(done -> done.until() <= now).toList();
        if (!saved.isEmpty()) {
            finished.removeAll(saved);
            saved.forEach(done -> module.plans().remove(done.order().permit()));
            write();
        }
    }

    /** Figuren kommen erst nach den Blöcken aus der Datei. Vorher wüsste niemand, ob sie schon da sind. */
    private static boolean hasEntities(Site site) {
        Spot spot = site.spot();
        for (int x = spot.x() - site.extent() >> 4; x <= spot.x() + site.extent() >> 4; x++) {
            for (int z = spot.z() - site.extent() >> 4; z <= spot.z() + site.extent() >> 4; z++) {
                if (!spot.world().getChunkAt(x, z).isEntitiesLoaded()) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Der Plan ist erst nach dem fertigen Bau verbraucht, hier muss es der Käufer nur erfahren. */
    private void refund(Order order) {
        BoughtPlans.Permit permit = order.permit() == null ? null : module.plans().get(order.permit());
        Player buyer = permit == null ? null : plugin.getServer().getPlayer(permit.buyer());
        if (buyer != null) {
            ChristmasCommand.tell(buyer, "Der Bautrupp musste abbrechen. Dein Bauplan liegt wieder im Laden bereit.");
        }
    }

    private void close(Site site) {
        site.builder().release().forEach(Figure::remove);
        keepLoaded(site.spot(), site.extent(), false);
    }

    /** Villager und Anzeigen wegnehmen, der Rohbau bleibt für das nächste Mal. */
    void disable() {
        sites.forEach(this::close);
        // Beim normalen Beenden speichert der Server gleich danach die Welt. Vor write() darf sites noch nicht leer sein
        settle(Integer.MAX_VALUE);
        sites.clear();
    }

    private void keepLoaded(Spot spot, int extent, boolean loaded) {
        for (int x = spot.x() - extent >> 4; x <= spot.x() + extent >> 4; x++) {
            for (int z = spot.z() - extent >> 4; z <= spot.z() + extent >> 4; z++) {
                if (loaded) {
                    spot.world().addPluginChunkTicket(x, z, plugin);
                } else if (!isNeeded(spot.world(), x, z)) {
                    spot.world().removePluginChunkTicket(x, z, plugin);
                }
            }
        }
    }

    private boolean isNeeded(World world, int chunkX, int chunkZ) {
        return sites.stream().anyMatch(site -> site.spot().world().equals(world)
            && chunkX >= site.spot().x() - site.extent() >> 4 && chunkX <= site.spot().x() + site.extent() >> 4
            && chunkZ >= site.spot().z() - site.extent() >> 4 && chunkZ <= site.spot().z() + site.extent() >> 4);
    }

    // ------------------------------------------------------------- Speichern

    private void resume() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file)) {
                try {
                    Order order = Order.parse(line);
                    World world = plugin.getServer().getWorld(order.world());
                    if (world != null && module.building(order.id()) instanceof PlanBuilding building) {
                        open(order, building.shape(order.seed(), order.turns()), world);
                    } else {
                        waiting.add(order);
                    }
                } catch (RuntimeException e) {
                    plugin.getLogger().log(Level.WARNING, "Baustelle nicht lesbar: " + line, e);
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Baustellen nicht lesbar", e);
        }
    }

    private void write() {
        List<String> lines = orders().map(Order::line).toList();
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(temp, lines);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Baustellen nicht gespeichert", e);
        }
    }

    // ------------------------------------------------------- Bauleute schützen

    private boolean isWorker(Entity entity) {
        return sites.stream().anyMatch(site -> site.builder().employs(entity));
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(PlayerInteractEntityEvent event) {
        if (isWorker(event.getRightClicked())) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(Component.text("Keine Zeit, hier wird gebaut!", NamedTextColor.GOLD));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (isWorker(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (event.getTarget() != null && isWorker(event.getTarget())) {
            event.setCancelled(true);
        }
    }
}
