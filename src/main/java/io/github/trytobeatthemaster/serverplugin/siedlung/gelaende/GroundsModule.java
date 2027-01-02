package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import com.google.gson.JsonParseException;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Backup;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.siedlung.Draftsman;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Survey;
import io.github.trytobeatthemaster.serverplugin.siedlung.Town;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Spot;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.TownPlan;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Gelände, Bauplätze, Wege und Spielerland der Orte. Gemessen wird jeder Chunk nur einmal, beim ersten Laden, gerechnet im Hintergrund.
 * Alles hier gehört in den Haupt-Thread, außer dem {@link #draftsman}.
 */
public final class GroundsModule implements Survey, Footprints.Watch {

    /** So viele Chunks lädt eine Gründung gleichzeitig */
    private static final int AT_ONCE = 6;
    /** So lange muss Ruhe sein, bis die Karte neu gezeichnet wird, und so lange wartet sie höchstens, in Sekunden */
    private static final int QUIET = 4;
    private static final int LONGEST = 20;
    private static final int SAVE_EVERY = 120;

    /** Ein Ort und was mit ihm gerade zu tun ist. */
    private static final class Place {

        private final Territory territory;
        private Drafts.Plan plan;
        /** Sekunden seit der ersten und seit der letzten Änderung, -1 wenn die Karte stimmt */
        private int waiting = -1;
        private int quiet;
        private boolean drawing;
        private boolean unsaved;
        private int savedChanges;
        private final List<CompletableFuture<Void>> preparing = new ArrayList<>();
        private int loading;

        private Place(Territory territory, Drafts.Plan plan) {
            this.territory = territory;
            this.plan = plan;
            savedChanges = territory.plots.changes();
        }

        private void redraw() {
            waiting = Math.max(waiting, 0);
            quiet = 0;
        }
    }

    private final JavaPlugin plugin;
    private final Supplier<Catalog> catalog;
    private final Soil soil = new Soil();
    private final Footprints footprints;
    private final RoadDraftsman draftsman = new RoadDraftsman(soil);
    private final Map<String, Place> places = new LinkedHashMap<>();
    /** Orte, deren Bauplätze nicht lesbar sind. Sie ruhen, bis jemand die Datei in Ordnung bringt */
    private final Map<String, String> broken = new LinkedHashMap<>();
    /** Eins nach dem anderen, damit nie eine alte Datei eine neue ersetzt */
    private final ExecutorService background = Executors.newSingleThreadExecutor(work -> {
        Thread thread = new Thread(work, "Siedlung-Gelaende");
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.setDaemon(true);
        return thread;
    });
    private int second;

    public GroundsModule(JavaPlugin plugin, Supplier<Catalog> catalog) {
        this.plugin = plugin;
        this.catalog = catalog;
        footprints = new Footprints(plugin, soil, this);
        Bukkit.getScheduler().runTaskTimer(plugin, this::measure, 1, 1);
        Bukkit.getScheduler().runTaskTimer(plugin, this::everySecond, 20, 20);
    }

    @Override
    public boolean isRoad(Block ground) {
        return RoadPlan.isFloor(ground.getType());
    }

    // ---------------------------------------------------------------------- Orte

    /**
     * Meldet einen Ort an, auch schon vor seiner Gründung: Ab jetzt wird gemerkt, wo Spieler bauen. Nach einem Nachtrag noch einmal mit dem
     * neuen Plan aufrufen.
     *
     * @param plan null für einen Ort, der sich seine Plätze selbst sucht
     */
    @Override
    public void open(Town town, Drafts.Plan plan) {
        Place current = places.get(town.id());
        // Ein Nachtrag lässt die Vermessung, Baustellen, Schonungen und Wege unverändert.
        if (current != null && plan != null && current.plan != null && current.plan.base() == plan.base()) {
            current.plan = plan;
            current.territory.plots.plan = plan.town().plan();
            return;
        }
        Place old = places.remove(town.id());
        broken.remove(town.id());
        TownLayout layout = plan == null ? TownLayout.bare(town.x(), town.z()) : plan.layout();
        TownPlan intents = plan == null ? TownPlan.NONE : plan.town().plan();
        Territory territory;
        if (old == null) {
            Allotment allotment = allotment(town);
            if (allotment == null) {
                return;
            }
            territory = new Territory(town, layout, new Plots(town.x(), town.z(), catalog.get(), intents, allotment), saved(town));
            draftsman.remember(town, territory);
        } else {
            territory = new Territory(town, layout, new Plots(town.x(), town.z(), catalog.get(), intents, old.territory.plots.allotment()),
                new Territory.Saved(old.territory.field, old.territory.prints));
        }
        Place place = new Place(territory, plan);
        if (old != null) {
            place.preparing.addAll(old.preparing);
        }
        places.put(town.id(), place);
        World world = Bukkit.getWorld(town.world());
        if (world != null) {
            for (Chunk chunk : world.getLoadedChunks()) {
                if (territory.has(chunk.getX() << 4, chunk.getZ() << 4)) {
                    footprints.take(territory, chunk);
                }
            }
        }
        place.redraw();
    }

    private Allotment allotment(Town town) {
        Path file = town.folder().resolve(Territory.PLOTS_FILE);
        try {
            return Allotment.read(Files.readString(file));
        } catch (NoSuchFileException e) {
            return new Allotment();
        } catch (IOException | JsonParseException e) {
            // Neu zu verteilen hieße, Häuser ein zweites Mal woanders zu bauen
            broken.put(town.id(), "Die Bauplätze sind nicht lesbar, der Ort ruht: " + file);
            plugin.getLogger().log(Level.SEVERE, broken.get(town.id()), e);
            return null;
        }
    }

    private Territory.Saved saved(Town town) {
        try {
            return Territory.read(town.folder());
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Das Gelände von " + town.name() + " ist nicht lesbar und wird neu vermessen", e);
            return new Territory.Saved(null, new HashMap<>());
        }
    }

    /**
     * Vermisst alles, was noch fehlt, und lädt dafür die Chunks in kleinen Portionen. Vor der Gründung nötig, danach nur nach einem Nachtrag.
     *
     * @return fertig, wenn Bauplätze vergeben werden können. Scheitert, wenn der Ort nicht bekannt ist
     */
    @Override
    public CompletableFuture<Void> prepare(Town town) {
        Place place = places.get(town.id());
        if (place == null) {
            return CompletableFuture.failedFuture(new IllegalStateException(broken.getOrDefault(town.id(), "Ort nicht angemeldet: " + town.id())));
        }
        CompletableFuture<Void> done = new CompletableFuture<>();
        place.preparing.add(done);
        return done;
    }

    /** Ist alles vermessen und verteilt? */
    @Override
    public boolean isReady(Town town) {
        Place place = places.get(town.id());
        return place != null && isReady(place);
    }

    private static boolean isReady(Place place) {
        return place.territory.plots.chart().isPresent() && place.waiting < 0 && !place.drawing && place.territory.field.share() == 1;
    }

    /** Was gerade nicht geht und warum, fürs Log und für {@code /siedlung stand}. */
    @Override
    public List<String> problems(Town town) {
        if (broken.containsKey(town.id())) {
            return List.of(broken.get(town.id()));
        }
        Place place = places.get(town.id());
        if (place == null) {
            return List.of("Der Ort ist nicht angemeldet");
        }
        List<String> problems = new ArrayList<>();
        double share = place.territory.field.share();
        if (share < 1) {
            problems.add("Vermessen sind erst " + (int) (100 * share) + " % des Geländes");
        }
        place.territory.plots.why().forEach((building, why) -> problems.add("Bau " + building + " ruht: " + why));
        place.territory.plots.chart().ifPresent(chart -> {
            chart.fits().stream().filter(fit -> !fit.works()).forEach(fit -> problems.add("Bauplatz " + fit.lot() + ": " + fit.why()));
            chart.gaps().forEach(street -> problems.add("Kein Weg mehr für " + street));
        });
        return problems;
    }

    // ---------------------------------------------------------- Für Bau und Rechnung

    @Override
    public boolean free(Town town, int x, int z, int margin) {
        Place place = places.get(town.id());
        return place != null && place.territory.free(x, z, margin)
            && !footprints.any(place.territory, new Area(x, z, x, z).grown(margin));
    }

    @Override
    public void keep(Town town, List<Area> sites) {
        Place place = places.get(town.id());
        if (place != null && place.territory.keep(sites)) {
            place.redraw();
        }
    }

    @Override
    public Land land(Town town) {
        Territory territory = places.get(town.id()).territory;
        return new Land(territory.terrain(), territory.plots);
    }

    @Override
    public Terrain terrain(Town town) {
        Place place = places.get(town.id());
        return place == null ? Territory.UNKNOWN : place.territory.terrain();
    }

    @Override
    public Optional<Parcel> parcel(Town town, Goal goal) {
        Place place = places.get(town.id());
        if (place == null) {
            return Optional.empty();
        }
        Plots plots = place.territory.plots;
        int before = plots.changes();
        Optional<Parcel> parcel = plots.parcel(goal);
        if (plots.changes() != before) {
            place.redraw();
            draftsman.remember(town, place.territory);
        }
        return parcel;
    }

    /**
     * Die Ziele des Regelwerks und dazu die Wege, die es im Ort einfach gibt. Sie tragen Nummern ab einer Million und kosten nichts. Damit
     * sie entstehen, gehört jede Liste vor {@code Works.aim} hier hindurch.
     */
    @Override
    public List<Goal> withPaths(Town town, List<Goal> goals) {
        Place place = places.get(town.id());
        return place == null ? goals : place.territory.plots.withPaths(goals);
    }

    @Override
    public boolean isTaken(Town town, int building) {
        Place place = places.get(town.id());
        if (place == null) {
            return true;
        }
        Plots plots = place.territory.plots;
        Parcel parcel = plots.allotment().parcels.get(building);
        return plots.isTaken(building) || parcel != null && !plots.isWay(building) && footprints.any(place.territory, Plots.area(parcel));
    }

    @Override
    public void giveUp(Town town, int building) {
        Place place = places.get(town.id());
        if (place != null) {
            place.territory.plots.giveUp(building);
            place.redraw();
            draftsman.remember(town, place.territory);
        }
    }

    /** Aussehen, das der Entwurf für diesen Bauplatz nennt, sonst leer. */
    public String look(Town town, Goal goal) {
        Place place = places.get(town.id());
        return place == null || place.plan == null ? "" : place.plan.layout().place(goal.lot())
            .flatMap(lot -> place.plan.look(lot.intent())).orElse("");
    }

    /** Zeichnet Wege und Laternen. Darf im Hintergrund laufen. */
    public Draftsman draftsman() {
        return draftsman;
    }

    /** @param help Gehört dieser Block zu einer Baustelle des Orts? Wer dort hilft, bekommt kein Zuhause daraus */
    public void setHelp(Predicate<Block> help) {
        footprints.setHelp(help);
    }

    // ----------------------------------------------------------------- Vermessen

    @Override
    public Collection<Territory> at(World world, int x, int z) {
        List<Territory> found = new ArrayList<>(1);
        for (Place place : places.values()) {
            if (place.territory.town.world().equals(world.getName()) && place.territory.has(x, z)) {
                found.add(place.territory);
            }
        }
        return found;
    }

    @Override
    public void touched(Territory territory) {
        Place place = places.get(territory.town.id());
        if (place != null) {
            place.redraw();
            place.unsaved = true;
        }
    }

    @Override
    public void loaded(Territory territory, Chunk chunk) {
        long key = Field.key(chunk.getX(), chunk.getZ());
        if (territory.field.lacks(chunk.getX(), chunk.getZ()) && territory.queued.add(key)) {
            territory.unmeasured.add(key);
        }
    }

    /** Jeden Tick höchstens ein Chunk je Ort. */
    private void measure() {
        for (Place place : places.values()) {
            Territory territory = place.territory;
            World world = Bukkit.getWorld(territory.town.world());
            if (world == null) {
                continue;
            }
            Long key = territory.unmeasured.poll();
            if (key != null) {
                int x = (int) (key >> 32);
                int z = key.intValue();
                if (world.isChunkLoaded(x, z)) {
                    measure(place, world.getChunkAt(x, z), key);
                } else {
                    territory.queued.remove(key);
                }
            } else if (!place.preparing.isEmpty() && place.loading < AT_ONCE) {
                loadNext(place, world);
            }
        }
    }

    private void measure(Place place, Chunk chunk, long key) {
        ChunkSnapshot snapshot = chunk.getChunkSnapshot(true, false, false);
        int bottom = chunk.getWorld().getMinHeight();
        int height = chunk.getWorld().getMaxHeight();
        place.loading++;
        CompletableFuture.supplyAsync(() -> soil.measure(snapshot, bottom, height), background).whenComplete((patch, failure) -> onMain(() -> {
            place.loading--;
            place.territory.queued.remove(key);
            if (failure != null) {
                plugin.getLogger().log(Level.WARNING, "Chunk nicht vermessen: " + snapshot.getX() + " " + snapshot.getZ(), failure);
                return;
            }
            place.territory.field = place.territory.field.with(Map.of(key, patch));
            place.unsaved = true;
            place.redraw();
        }));
    }

    private void loadNext(Place place, World world) {
        Area area = place.territory.field.area();
        for (int x = area.minX() >> 4; x <= area.maxX() >> 4; x++) {
            for (int z = area.minZ() >> 4; z <= area.maxZ() >> 4; z++) {
                long key = Field.key(x, z);
                if (place.territory.field.lacks(x, z) && place.territory.queued.add(key)) {
                    place.loading++;
                    world.getChunkAtAsync(x, z).whenComplete((chunk, failure) -> onMain(() -> {
                        place.loading--;
                        if (chunk == null) {
                            place.territory.queued.remove(key);
                        } else {
                            // Gleich hier, sonst ist er bis zum nächsten Tick vielleicht wieder weg
                            footprints.take(place.territory, chunk);
                            measure(place, chunk, key);
                        }
                    }));
                    return;
                }
            }
        }
    }

    // -------------------------------------------------------- Zeichnen und Speichern

    private void everySecond() {
        second++;
        footprints.flush();
        for (Place place : places.values()) {
            if (place.waiting >= 0) {
                place.waiting++;
                place.quiet++;
                boolean preparing = !place.preparing.isEmpty();
                boolean due = preparing ? place.territory.field.share() == 1 : place.quiet >= QUIET || place.waiting >= LONGEST;
                if (due && !place.drawing) {
                    draw(place);
                }
            }
            if (isReady(place) && !place.preparing.isEmpty()) {
                List<CompletableFuture<Void>> done = List.copyOf(place.preparing);
                place.preparing.clear();
                place.unsaved = false;
                // Erst auf die Platte, dann bauen: Später ließe sich der gewachsene Boden unter den Häusern nicht mehr vermessen
                write(place.territory.saving()).thenRun(() -> onMain(() -> done.forEach(future -> future.complete(null))));
            }
            save(place, second % SAVE_EVERY == 0);
        }
    }

    private void draw(Place place) {
        place.drawing = true;
        place.waiting = -1;
        Supplier<Territory.Drawn> drawing = place.territory.drawing();
        int changes = place.territory.plots.changes();
        CompletableFuture.supplyAsync(drawing, background).whenComplete((drawn, failure) -> onMain(() -> {
            place.drawing = false;
            if (places.get(place.territory.town.id()) != place) {
                // Inzwischen gilt ein neuer Plan
                return;
            }
            if (failure != null) {
                plugin.getLogger().log(Level.SEVERE, "Die Karte von " + place.territory.town.name() + " ließ sich nicht zeichnen", failure);
            } else if (changes != place.territory.plots.changes()) {
                place.redraw();
            } else {
                if (place.territory.use(drawn)) {
                    place.redraw();
                }
                // Auch ohne neue Wege: Vielleicht ist das Gelände erst jetzt vermessen
                draftsman.remember(place.territory.town, place.territory);
            }
        }));
    }

    private void save(Place place, boolean field) {
        if (place.savedChanges != place.territory.plots.changes()) {
            place.savedChanges = place.territory.plots.changes();
            write(place.territory.savingPlots());
        }
        if (field && place.unsaved) {
            place.unsaved = false;
            write(place.territory.saving());
        }
    }

    private CompletableFuture<Void> write(Territory.Writing writing) {
        return CompletableFuture.runAsync(() -> {
            try {
                writing.run();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Der Ort ließ sich nicht speichern", e);
            }
        }, background);
    }

    private void onMain(Runnable task) {
        if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    /** Schreibt alles auf die Platte. */
    public void disable() {
        footprints.flush();
        places.values().forEach(place -> save(place, true));
        background.shutdown();
        try {
            if (!background.awaitTermination(10, TimeUnit.SECONDS)) {
                plugin.getLogger().warning("Das Gelände der Orte ist nicht fertig gespeichert");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // -------------------------------------------------------------------- Zeichner

    /** Kennt jedes vergebene Wegstück. Liest und schreibt aus verschiedenen Threads. */
    private static final class RoadDraftsman implements Draftsman {

        /** @param stakes hier stehen Tore und andere Anlagen, unter denen ein Weg hindurchführt */
        private record Known(Map<Integer, Piece> pieces, Map<Integer, List<Piece.Tile>> lamps, Field field, List<Area> stakes) {
        }

        /** So hoch ist ein Tordurchgang mindestens */
        private static final int HEADROOM = 3;

        /** So viele Felder dürfen in einem Stück Weg frei bleiben, etwa um eine Fackel. Steht dort mehr, ist es kein Weg mehr */
        private static final int MOST_BLOCKED = 3;

        private final Map<String, Known> towns = new ConcurrentHashMap<>();
        private final Soil soil;

        private RoadDraftsman(Soil soil) {
            this.soil = soil;
        }

        void remember(Town town, Territory territory) {
            Allotment allotment = territory.plots.allotment();
            Map<Integer, Piece> pieces = new HashMap<>();
            allotment.paths.forEach(piece -> pieces.put(piece.number(), piece));
            allotment.paved.forEach((path, building) -> pieces.put(building, allotment.path(path)));
            towns.put(town.id(), new Known(pieces, Map.copyOf(allotment.lamps), territory.field, territory.layout.places().stream()
                .filter(place -> place.spot() == Spot.ANLAGE).map(TownLayout.Place::area).toList()));
        }

        @Override
        public boolean draws(String work) {
            return work.equals(Plots.PATH) || work.equals(Plots.ROAD) || work.equals(Plots.LAMPS);
        }

        @Override
        public Optional<BuildPlan> draw(Order order, Backup before) {
            Known known = towns.get(order.town().id());
            if (known == null) {
                return Optional.empty();
            }
            Parcel parcel = order.parcel();
            Predicate<Piece.Tile> standing = tile -> isStanding(before, parcel, tile, known);
            if (order.work().equals(Plots.LAMPS)) {
                return Optional.ofNullable(known.lamps.get(parcel.building())).map(posts -> posts.stream().filter(standing.negate()).toList())
                    .filter(posts -> !posts.isEmpty()).map(posts -> RoadPlan.lamps(parcel, posts));
            }
            Piece whole = known.pieces.get(parcel.building());
            Piece piece = whole == null ? null : whole.without(standing);
            if (piece == null || whole.cells().size() - piece.cells().size() > MOST_BLOCKED) {
                return Optional.empty();
            }
            if (!order.work().equals(Plots.ROAD)) {
                // Hat der Ort hier inzwischen gepflastert, träte der Weg das Pflaster wieder kaputt
                piece = piece.without(tile -> isPaved(before, parcel, tile));
            }
            RoadPlan plan = order.work().equals(Plots.PATH) ? RoadPlan.path(parcel, piece, known.field)
                : RoadPlan.paved(parcel, piece, known.field, order.town().style());
            return plan.isEmpty() ? Optional.empty() : Optional.of(plan);
        }

        private boolean isPaved(Backup before, Parcel parcel, Piece.Tile tile) {
            BlockData data = before.at(tile.x() - parcel.x(), tile.y() - parcel.floor(), tile.z() - parcel.z());
            Patch.Stuff ground = data == null ? Patch.Stuff.LUFT : soil.of(data.getMaterial());
            return ground == Patch.Stuff.BELAG || ground == Patch.Stuff.KIES;
        }

        /** Steht auf oder über diesem Feld etwas Gebautes? Das war noch nicht da, als der Ort den Weg geplant hat. Der eigene Steg zählt nicht. */
        private boolean isStanding(Backup before, Parcel parcel, Piece.Tile tile, Known known) {
            int first = tile.y() - parcel.floor() + (known.field.wet(tile.x(), tile.z()) ? 1 : 0);
            boolean under = known.stakes.stream().anyMatch(stake -> stake.has(tile.x(), tile.z()));
            int last = under ? Math.min(before.top(), tile.y() - parcel.floor() + HEADROOM) : before.top();
            for (int y = Math.max(first, before.bottom()); y <= last; y++) {
                BlockData data = before.at(tile.x() - parcel.x(), y, tile.z() - parcel.z());
                if (data != null && soil.of(data.getMaterial()) == Patch.Stuff.GEBAUT) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public Map<Pos, String> replaces(Order order) {
            Known known = towns.get(order.town().id());
            Piece piece = known == null || !order.work().equals(Plots.ROAD) ? null : known.pieces.get(order.parcel().building());
            return piece == null ? Map.of() : RoadPlan.trodden(order.parcel(), piece, known.field);
        }
    }
}
