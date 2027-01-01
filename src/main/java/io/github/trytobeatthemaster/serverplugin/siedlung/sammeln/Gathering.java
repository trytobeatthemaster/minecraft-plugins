package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import io.github.trytobeatthemaster.serverplugin.siedlung.Grounds;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.Works;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Building;
import io.github.trytobeatthemaster.serverplugin.wald.Woodland;
import io.github.trytobeatthemaster.serverplugin.welten.Maps;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Die sichtbare Arbeit der Orte. Alle Vormerkungen gehören zu dieser Karte und verfallen beim Abschalten. */
public final class Gathering implements Listener {

    private final JavaPlugin plugin;
    private final Grounds grounds;
    private final Works works;
    private final Woodland woodland;
    private final NamespacedKey mark;
    private final NamespacedKey shorn;
    private final Map<String, District> districts = new HashMap<>();
    private final Reservations<Work> busy = new Reservations<>();
    private final ExecutorService writer = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("Siedlung-Sammeln").factory());
    private int turn;
    /** Bis hierhin sieht man die Bewohner arbeiten, siehe {@link #near} */
    private static final double SEEN = 40;
    private static final double QUIET = 48;
    /** So viele kommen höchstens von weit her, wenn jemand nur im Wald oder an der Grube steht */
    private static final int CALLED = 2;
    /** So oft geschieht etwas von selbst, wenn niemand zusieht */
    private static final int QUIET_TICKS = 1200;

    public Gathering(JavaPlugin plugin, Grounds grounds, Works works, Woodland woodland) {
        this.plugin = plugin;
        this.grounds = grounds;
        this.works = works;
        this.woodland = woodland;
        mark = new NamespacedKey(plugin, "ortsschaf");
        shorn = new NamespacedKey(plugin, "geschoren");
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private final class District {
        final Township town;
        final Journal book;
        final Forestry forestry;
        final Quarry quarry;
        final Fishing fishing;
        final Fold fold;
        final Map<Parcel, Farm> farms = new HashMap<>();
        final Map<Integer, Parcel> pens = new HashMap<>();
        Parcel pier;
        int ticks;
        int quietAt = Bukkit.getCurrentTick() + QUIET_TICKS;

        District(Township town) {
            this.town = town;
            book = new Journal(town.town().folder(), town.world().getUID(), writer, plugin.getLogger());
            forestry = new Forestry(town, grounds, woodland, book, this::free);
            quarry = new Quarry(town, this::free, book, new NamespacedKey(plugin, "grube_" + town.id()));
            fishing = new Fishing(town);
            fold = new Fold(town, book, mark, shorn);
        }

        private boolean free(int x, int z, int margin) {
            if (!grounds.free(town.town(), x, z, margin)) {
                return false;
            }
            for (District other : districts.values()) {
                if (other != this && (other.book.grove != null && other.book.grove.grown(margin).has(x, z)
                    || other.book.pit != null && other.book.pit.area().grown(margin).has(x, z))) {
                    return false;
                }
            }
            return true;
        }

        void tick(int day, boolean working) {
            if (!book.ready()) {
                return;
            }
            book.quota = book.quota.today(day);
            if (ticks++ % 20 == 0) {
                update(day);
            }
            quarry.tick(day);
            forestry.tick();
            fishing.tick(pier);
            farms.values().forEach(Farm::tick);
            int now = Bukkit.getCurrentTick();
            if (working && now >= quietAt && !town.settlement().citizens().isEmpty()) {
                quietAt = now + QUIET_TICKS;
                forestry.quiet(busy, this::unseen);
                if (unseen(quarry.site())) {
                    quarry.quiet();
                }
            }
        }

        /** Weit genug weg und gerade nicht im Blick. Nie verschwindet etwas vor jemandem. */
        private boolean unseen(Point site) {
            return site != null && !near(town.world(), site.x(), site.z(), QUIET)
                && !Township.watched(new Location(town.world(), site.x(), town.world().getHighestBlockYAt(site.x(), site.z()), site.z()));
        }

        private void update(int day) {
            grounds.keep(town.town(), Stream.of(book.grove, book.pit == null || book.pit.abandoned() ? null : book.pit.area())
                .filter(Objects::nonNull).toList());
            pens.clear();
            pier = null;
            farms.keySet().removeIf(parcel -> town.settlement().building(parcel.building())
                .filter(building -> !building.ruin() && building.usable(day)).isEmpty()
                || works.finished(town.town(), parcel.building()).filter(parcel::equals).isEmpty());
            for (Building building : town.settlement().buildings()) {
                if (building.ruin() || !building.usable(day)) {
                    continue;
                }
                int id = building.number();
                switch (building.work()) {
                    case "feldhof" -> works.finished(town.town(), id).ifPresent(parcel ->
                        works.rooms(town.town(), id).flatMap(rooms -> rooms.workplaces().stream().findFirst())
                            .ifPresent(place -> farms.computeIfAbsent(parcel, p -> new Farm(town, grounds, works, p, place.getBlockY()))));
                    case "schaeferei" -> works.finished(town.town(), id).ifPresent(parcel -> {
                        pens.put(id, parcel);
                        fold.tick(parcel, day);
                    });
                    case "steg" -> pier = works.finished(town.town(), id).orElse(pier);
                    default -> { }
                }
            }
        }

        Work find(String good, Location from) {
            return switch (good) {
                case "holz" -> forestry.work(from, busy, this::seen);
                case "stein", "metall" -> quarry.work();
                case "nahrung" -> farms.values().stream().map(Farm::work).filter(this::available).findFirst().orElse(null);
                case "fisch" -> fishing.work();
                case "wolle" -> pens.values().stream().map(fold::work).filter(this::available).findFirst().orElse(null);
                default -> null;
            };
        }

        private boolean available(Work work) {
            return work != null && busy.free(work.site) && seen(work.site);
        }

        private boolean seen(Point site) {
            return near(town.world(), site.x(), site.z(), SEEN);
        }
    }

    /** Bewohner laufen nur, wo ein Spieler in der Nähe ist. Der Weg zu ferneren Plätzen wäre vergebens. */
    private static boolean near(World world, int x, int z, double range) {
        return world.getPlayers().stream().anyMatch(player -> Math.hypot(player.getX() - x, player.getZ() - z) < range);
    }

    /** Spielereingriffe auch dann merken, wenn die Bewohner ausgeschaltet sind. */
    public void open(Township town) {
        if (town.world() != null && !Maps.isResting(town.world())) {
            districts.computeIfAbsent(town.id(), key -> new District(town));
        }
    }

    /** Jede Suche hat nur wenige Spalten. Die Orte wechseln sich ab. */
    public void tick(Collection<Township> towns, Residents residents, int day, Predicate<Township> working) {
        if (towns.isEmpty()) {
            return;
        }
        if (turn % 20 == 0) {
            for (UUID id : busy.workers()) {
                Location stand = busy.get(id).stand;
                if (residents.of(id).filter(Resident::alive).isEmpty()
                    || !near(stand.getWorld(), stand.getBlockX(), stand.getBlockZ(), QUIET + 16)) {
                    release(id);
                }
            }
        }
        Township town = towns.stream().skip(Math.floorMod(turn++, towns.size())).findFirst().orElseThrow();
        if (town.world() != null && !Maps.isResting(town.world()) && town.page().raised) {
            try {
                districts.computeIfAbsent(town.id(), key -> new District(town)).tick(Math.max(0, day), working.test(town));
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Sammelplätze von " + town.town().name() + " nicht geprüft", e);
            }
        }
    }

    public Location choose(Township town, Resident resident, String good, Location fallback, long now, int day) {
        District district = districts.get(town.id());
        UUID id = resident.mind().id();
        if (district != null && district.book.ready() && !Maps.isResting(town.world())) {
            district.book.quota = district.book.quota.today(day);
            try {
                Work work = district.find(good, resident.villager().getLocation());
                if (work != null && district.seen(work.site) && busy.take(id, work.site, work)) {
                    work.onStop = () -> busy.release(id);
                    return work.stand;
                }
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Keine Arbeit für " + good + " in " + town.town().name(), e);
            }
        }
        if (!resident.near()) {
            return null;
        }
        if (fallback != null) {
            return fallback;
        }
        double angle = 2 * Math.PI * Dice.roll(id, "gang", now);
        Location place = town.outdoors(town.town().x() + 26 * Math.cos(angle), town.town().z() + 26 * Math.sin(angle));
        return place == null ? resident.villager().getLocation() : place;
    }

    /** Ein Spieler steht an einem Arbeitsplatz des Orts. Dann kommen Leute auch von weiter her. */
    public boolean calls(Township town) {
        District district = districts.get(town.id());
        if (district == null || !district.book.ready() || busy.workers().size() >= CALLED || Maps.isResting(town.world())) {
            return false;
        }
        Point pit = district.quarry.site();
        return pit != null && district.book.pit.open() && district.seen(pit) || district.forestry.trees().anyMatch(district::seen);
    }

    public Work reserved(UUID id, Location place) {
        Work work = busy.get(id);
        return work != null && work.stand.getWorld() == place.getWorld() && work.stand.distanceSquared(place) == 0 ? work : null;
    }

    public void release(UUID id) {
        Work work = busy.get(id);
        if (work != null) {
            work.stop();
        }
    }

    public void cancel() {
        busy.workers().forEach(this::release);
    }

    public String status(Township town) {
        District district = districts.get(town.id());
        if (district == null || !district.book.ready()) {
            return "Wald und Grube sind noch nicht erfasst.";
        }
        Pit pit = district.book.pit;
        return district.forestry.status() + " Grube: " + (pit == null ? "noch kein Platz." : pit.abandoned()
            ? "den Spielern überlassen." : pit.dug() + " von " + Pit.SIZE + " abgebaut.");
    }

    private void changed(Block block) {
        districts.values().forEach(district -> district.quarry.changed(block));
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onPlace(BlockPlaceEvent event) {
        if (event instanceof BlockMultiPlaceEvent many) {
            many.getReplacedBlockStates().stream().map(BlockState::getBlock).forEach(this::changed);
        } else {
            changed(event.getBlockPlaced());
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onBreak(BlockBreakEvent event) {
        changed(event.getBlock());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onFill(PlayerBucketFillEvent event) {
        changed(event.getBlock());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onEmpty(PlayerBucketEmptyEvent event) {
        changed(event.getBlock());
    }

    /** Wege, Äcker und entrindete Stämme entstehen ohne BlockPlaceEvent. */
    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onTool(PlayerInteractEvent event) {
        if (event.getClickedBlock() != null && event.getAction().isRightClick() && event.getItem() != null) {
            String tool = event.getItem().getType().name();
            if (tool.endsWith("_SHOVEL") || tool.endsWith("_HOE") || tool.endsWith("_AXE")) {
                changed(event.getClickedBlock());
            }
        }
    }

    public void close() {
        HandlerList.unregisterAll(this);
        cancel();
        districts.clear();
        writer.close();
    }
}
