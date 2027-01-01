package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import io.github.trytobeatthemaster.serverplugin.siedlung.Town;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Place;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Chart.Survey;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Alles, was über den Boden eines Orts bekannt ist. Kennt kein Bukkit. Gehört dem Haupt-Thread, bis auf das, was
 * {@link #drawing} und die Dateien zurückgeben. */
final class Territory {

    static final String FIELD_FILE = "gelaende.gz";
    static final String PLOTS_FILE = "plaetze.json";
    /** So weit sucht ein Ort Plätze, siehe Growth */
    private static final int REACH = 104;
    private static final int MARGIN = 12;
    /** Der Platz um die Glocke bleibt frei, wie im Regelwerk */
    private static final int BELL = 7;
    private static final int MOST = 1_000_000;

    final Town town;
    final TownLayout layout;
    final Plots plots;
    /** Wird bei jeder neuen Vermessung ersetzt */
    volatile Field field;
    /** Was Spieler getan haben, nach {@link Field#key}. Bei geladenen Chunks gilt, was am Chunk steht */
    final Map<Long, Prints> prints;
    /** Chunks, die noch vermessen werden müssen */
    final Queue<Long> unmeasured = new ArrayDeque<>();
    final Set<Long> queued = new LinkedHashSet<>();
    /** Solange nichts vermessen ist, geht nichts */
    static final Terrain UNKNOWN = new Unknown();
    private Terrain terrain = UNKNOWN;
    private List<Area> sites = List.of();

    /** Gelesen von der Platte, leer beim ersten Mal. */
    record Saved(Field field, Map<Long, Prints> prints) {
    }

    Territory(Town town, TownLayout layout, Plots plots, Saved saved) {
        this.town = town;
        this.layout = layout;
        this.plots = plots;
        field = saved.field == null ? Field.around(area(layout)) : saved.field.resized(area(layout));
        prints = saved.prints;
    }

    /** Alles, wo der Ort je bauen könnte, und etwas Rand. */
    static Area area(TownLayout layout) {
        Area area = new Area(layout.bellX(), layout.bellZ(), layout.bellX(), layout.bellZ()).grown(REACH);
        for (Place place : layout.places()) {
            area = joined(area, place.area().grown(MARGIN));
        }
        for (TownLayout.Street street : layout.streets()) {
            for (Point point : street.points()) {
                area = joined(area, new Area(point.x(), point.z(), point.x(), point.z()).grown(MARGIN));
            }
        }
        return area;
    }

    private static Area joined(Area one, Area other) {
        return new Area(Math.min(one.minX(), other.minX()), Math.min(one.minZ(), other.minZ()), Math.max(one.maxX(), other.maxX()),
            Math.max(one.maxZ(), other.maxZ()));
    }

    boolean has(int x, int z) {
        return field.area().has(x, z);
    }

    // -------------------------------------------------------------------- Karte

    /** Die fertige Karte und was sie für die Rechnung bedeutet. */
    record Drawn(Chart chart, Terrain terrain) {
    }

    private record Columns(int x, int z, BitSet placed, BitSet dug, BitSet furnished) {
    }

    /** Hält den Stand fest. Gezeichnet wird erst, wenn jemand die Karte abholt, das gehört in den Hintergrund. */
    Supplier<Drawn> drawing() {
        Field now = field;
        List<Piece> laid = List.copyOf(plots.allotment().paths);
        List<Fit> given = List.copyOf(plots.allotment().fits.values());
        List<Area> gathering = sites;
        List<Area> spoilt = Stream.concat(plots.spoilt().stream(), gathering.stream()).toList();
        List<Columns> marks = prints.entrySet().stream().filter(entry -> !entry.getValue().isEmpty())
            .map(entry -> new Columns((int) (entry.getKey() >> 32) << 4, entry.getKey().intValue() << 4, entry.getValue().placedColumns(),
                entry.getValue().dugColumns(), entry.getValue().furnishedColumns())).toList();
        return () -> {
            Mask placed = new Mask(now.area());
            Mask dug = new Mask(now.area());
            Mask furnished = new Mask(now.area());
            for (Columns columns : marks) {
                fill(placed, columns.x, columns.z, columns.placed);
                fill(dug, columns.x, columns.z, columns.dug);
                fill(furnished, columns.x, columns.z, columns.furnished);
            }
            Chart chart = Chart.draw(new Survey(layout, now, Homes.find(placed, dug, furnished), laid, given, spoilt));
            return new Drawn(chart, new Known(town, chart, unfit(chart), kept(chart), protectedLand(chart, gathering), now.snowy(town.x(), town.z())));
        };
    }

    private static void fill(Mask mask, int x, int z, BitSet columns) {
        for (int column = columns.nextSetBit(0); column >= 0; column = columns.nextSetBit(column + 1)) {
            mask.set(x + (column & 15), z + (column >> 4));
        }
    }

    /** @return die Karte muss noch einmal gezeichnet werden, weil Wege dazugekommen sind */
    boolean use(Drawn drawn) {
        terrain = drawn.terrain;
        return plots.use(drawn.chart);
    }

    /** Die Karte kennt auch Umwege und verschobene Bauplätze. Der ursprüngliche Plan bleibt ebenfalls frei. */
    private Mask protectedLand(Chart chart, List<Area> gathering) {
        Mask land = chart.ways();
        land.set(chart.closed());
        layout.reserved().forEach(land::set);
        layout.places().forEach(place -> land.set(place.area()));
        layout.streets().forEach(street -> street.cells().forEach(cell -> land.set(cell.x(), cell.z())));
        chart.survey().spoilt().stream().filter(area -> !gathering.contains(area)).forEach(land::set);
        chart.fits().forEach(fit -> land.set(fit.area()));
        chart.survey().given().forEach(fit -> land.set(fit.area()));
        return land;
    }

    /** @return es hat sich etwas geändert, die Karte muss neu gezeichnet werden */
    boolean keep(List<Area> now) {
        boolean changed = !now.equals(sites);
        sites = List.copyOf(now);
        return changed;
    }

    boolean free(int x, int z, int margin) {
        Area around = new Area(x, z, x, z).grown(margin);
        if (!(terrain instanceof Known known) || !field.knows(x, z) || field.wet(x, z) || field.built(x, z)
            || field.paved(x, z) || known.protectedLand.any(around)) {
            return false;
        }
        Prints marks = prints.get(Field.key(x >> 4, z >> 4));
        if (marks != null && marks.dug(x, z)) {
            return false;
        }
        // Neu vergebene Plätze stehen erst nach dem nächsten Zeichnen auf der Karte.
        return !plots.isGiven(around);
    }

    Terrain terrain() {
        return terrain;
    }

    /** Bauplätze, auf denen es nicht geht, sind für die Rechnung gesperrt, sonst wählt der Rat sie und wartet dort für immer. */
    private Mask unfit(Chart chart) {
        Mask unfit = chart.closed().copy();
        chart.survey().spoilt().forEach(unfit::set);
        chart.fits().stream().filter(fit -> !fit.works())
            .forEach(fit -> layout.place(fit.lot()).ifPresent(place -> unfit.set(place.area())));
        return unfit;
    }

    private Mask kept(Chart chart) {
        Mask kept = new Mask(chart.field().area());
        kept.set(new Area(town.x(), town.z(), town.x(), town.z()).grown(BELL));
        layout.reserved().forEach(kept::set);
        Mask roads = chart.ways();
        for (int at = roads.bits().nextSetBit(0); at >= 0; at = roads.bits().nextSetBit(at + 1)) {
            kept.set(new Area(roads.x(at), roads.z(at), roads.x(at), roads.z(at)).grown(1));
        }
        return kept;
    }

    private static final class Unknown implements Terrain {

        @Override
        public int height(int x, int z) {
            return 64;
        }

        @Override
        public Ground ground(int x, int z) {
            return Ground.WIESE;
        }

        @Override
        public boolean closed(int x, int z) {
            return true;
        }

        @Override
        public boolean snowy() {
            return false;
        }

        @Override
        public boolean castle() {
            return false;
        }
    }

    private record Known(Town town, Chart chart, Mask shut, Mask free, Mask protectedLand, boolean snowy) implements Terrain {

        private boolean knows(int x, int z) {
            return chart.field().knows(town.worldX(x), town.worldZ(z));
        }

        @Override
        public int height(int x, int z) {
            // Der Rand der Karte fragt manchmal ein paar Blöcke weiter
            return knows(x, z) ? chart.field().walk(town.worldX(x), town.worldZ(z)) : knows(0, 0) ? chart.field().walk(town.x(), town.z()) : 64;
        }

        @Override
        public Ground ground(int x, int z) {
            return knows(x, z) ? chart.field().soil(town.worldX(x), town.worldZ(z)) : Ground.WIESE;
        }

        @Override
        public boolean closed(int x, int z) {
            return !knows(x, z) || shut.get(town.worldX(x), town.worldZ(z));
        }

        @Override
        public boolean kept(int x, int z) {
            return free.get(town.worldX(x), town.worldZ(z));
        }

        @Override
        public boolean castle() {
            return false;
        }
    }

    // ------------------------------------------------------------------- Platte

    static Saved read(Path folder) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(folder.resolve(FIELD_FILE)))))) {
            Field field = Field.read(in);
            Map<Long, Prints> prints = new HashMap<>();
            int count = in.readInt();
            for (int i = 0; i < count; i++) {
                long key = in.readLong();
                int length = in.readInt();
                if (length < 0 || length > MOST) {
                    throw new IOException("Unsinnige Länge");
                }
                prints.put(key, Prints.read(in.readNBytes(length)));
            }
            return new Saved(field, prints);
        } catch (NoSuchFileException e) {
            return new Saved(null, new HashMap<>());
        } catch (IllegalArgumentException e) {
            throw new IOException(e);
        }
    }

    /** Hält den Stand fest. Die zurückgegebene Arbeit gehört in den Hintergrund. */
    Writing saving() {
        Field now = field;
        Map<Long, byte[]> marks = new HashMap<>();
        prints.forEach((key, print) -> marks.put(key, print.write()));
        return () -> replace(town.folder().resolve(FIELD_FILE), temp -> {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(temp))))) {
                now.write(out);
                out.writeInt(marks.size());
                for (Map.Entry<Long, byte[]> entry : marks.entrySet()) {
                    out.writeLong(entry.getKey());
                    out.writeInt(entry.getValue().length);
                    out.write(entry.getValue());
                }
            }
        });
    }

    Writing savingPlots() {
        Allotment now = plots.allotment().copy();
        return () -> replace(town.folder().resolve(PLOTS_FILE), temp -> Files.writeString(temp, now.write()));
    }

    interface Writing {
        void run() throws IOException;
    }

    private interface Content {
        void write(Path file) throws IOException;
    }

    private static void replace(Path target, Content content) throws IOException {
        Files.createDirectories(target.getParent());
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        content.write(temp);
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
