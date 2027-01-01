package io.github.trytobeatthemaster.serverplugin.bewohner;

import io.github.trytobeatthemaster.serverplugin.bewohner.handel.TradeBook;
import io.github.trytobeatthemaster.serverplugin.bewohner.miteinander.FavorBook;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Ablage der Bewohner, eine Datei je Person. Alle Zugriffe laufen der Reihe nach in einem eigenen Thread, deshalb sieht
 * Laden immer, was vorher gespeichert wurde.
 */
final class MindStore implements Minds.Shelf {

    private static final Duration KEEP = Duration.ofDays(30);
    private static final int CLOSE_SECONDS = 3;

    /** Was das ganze Dorfleben teilt. keys: vergebene lesbare Kennungen, dead: Tote und wann sie starben */
    static final class World {
        long time;
        long nextIncident = 1;
        List<String> runs = List.of();
        Map<String, UUID> keys = new HashMap<>();
        Map<UUID, Long> dead = new HashMap<>();
        FavorBook favors = new FavorBook();
        TradeBook trade = new TradeBook();

        /** Mit dem Archiv verschwindet auch die Kennung. */
        private void tidy(long before) {
            dead.entrySet().removeIf(entry -> {
                boolean old = entry.getValue() < before;
                if (old) {
                    keys.values().remove(entry.getKey());
                }
                return old;
            });
        }
    }

    /**
     * Toter Bewohner, den man zurückholen kann.
     *
     * @param tried nur beim Ausprobieren gestorben
     */
    record Lost(UUID id, String snapshot, boolean tried) {
    }

    private static final String SNAPSHOT = ".snbt";
    private static final String REAL = ".echt" + SNAPSHOT;

    private final Path folder;
    private final Path archive;
    private final Logger logger;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(
        Thread.ofPlatform().daemon().name("bewohner-ablage").factory());

    MindStore(Path folder, Logger logger) {
        this.folder = folder;
        this.archive = folder.resolve("archiv");
        this.logger = logger;
        worker.execute(this::tidy);
    }

    /** Beim Start im Haupt-Thread, die Datei ist klein. */
    World world() {
        Path file = folder.resolve("dorf.json");
        try {
            Optional<World> world = Files.exists(file) ? MindFile.read(Files.readString(file), World.class) : Optional.empty();
            if (world.isPresent()) {
                World found = world.get();
                found.runs = found.runs == null ? List.of() : found.runs;
                found.keys = found.keys == null ? new HashMap<>() : found.keys;
                found.favors = found.favors == null ? new FavorBook() : found.favors;
                found.favors.repair();
                found.trade = found.trade == null ? new TradeBook() : found.trade;
                found.trade.repair((int) (found.time / VillageClock.DAY));
                found.dead = found.dead == null ? new HashMap<>() : found.dead;
                found.tidy(Instant.now().minus(KEEP).toEpochMilli());
                return found;
            }
            if (Files.exists(file)) {
                setAside(file);
            }
        } catch (IOException e) {
            logger.log(Level.WARNING, "Dorfzeit nicht lesbar: " + file, e);
        }
        World fresh = new World();
        // Nummern dürfen sich nie wiederholen, auch wenn die Datei verloren ging
        fresh.nextIncident = System.currentTimeMillis();
        return fresh;
    }

    void save(World world) {
        write("dorf", MindFile.write(world));
    }

    @Override
    public void save(Mind mind) {
        // Hier entsteht die Kopie, geschrieben wird später
        write(mind.id().toString(), MindFile.write(mind));
    }

    private void write(String name, String json) {
        worker.execute(() -> {
            try {
                MindFile.save(folder.resolve(name + ".json"), json);
            } catch (IOException e) {
                logger.log(Level.WARNING, "Bewohner nicht gespeichert: " + name, e);
            }
        });
    }

    /** Leer, wenn es noch keine Datei gibt oder sie defekt ist. Das Ergebnis kommt in einem fremden Thread an. */
    @Override
    public CompletableFuture<Optional<Mind>> load(UUID id) {
        return CompletableFuture.supplyAsync(() -> {
            Path file = file(id);
            try {
                if (!Files.exists(file)) {
                    // Nach einem Absturz steht ein Toter wieder in der Welt, sein Gedächtnis liegt aber schon im Archiv
                    unearth(id);
                }
                Optional<Mind> mind = MindFile.mind(Files.readString(file));
                if (mind.isEmpty()) {
                    setAside(file);
                }
                return mind;
            } catch (NoSuchFileException e) {
                return Optional.<Mind>empty();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, worker);
    }

    private void setAside(Path file) throws IOException {
        logger.warning("Datei ist defekt und wird beiseitegelegt: " + file);
        Files.move(file, file.resolveSibling(file.getFileName() + ".defekt"), StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * @param snapshot zum Zurückholen, null wenn es keinen gibt
     * @param tried    nur beim Ausprobieren gestorben
     */
    void bury(Mind mind, String snapshot, boolean tried) {
        save(mind);
        worker.execute(() -> {
            try {
                Files.createDirectories(archive);
                Files.move(file(mind.id()), archive.resolve(mind.id() + ".json"), StandardCopyOption.REPLACE_EXISTING);
                if (snapshot != null) {
                    MindFile.save(archive.resolve(mind.id() + (tried ? SNAPSHOT : REAL)), snapshot);
                }
            } catch (IOException e) {
                logger.log(Level.WARNING, "Bewohner nicht archiviert: " + mind.id(), e);
            }
        });
    }

    /** Alle im Archiv, die man zurückholen kann. */
    CompletableFuture<List<Lost>> graves() {
        return CompletableFuture.supplyAsync(() -> {
            try (Stream<Path> files = Files.exists(archive) ? Files.list(archive) : Stream.empty()) {
                List<Lost> lost = new ArrayList<>();
                for (Path file : files.filter(path -> path.toString().endsWith(SNAPSHOT)).toList()) {
                    String name = file.getFileName().toString();
                    boolean tried = !name.endsWith(REAL);
                    lost.add(new Lost(UUID.fromString(name.replace(tried ? SNAPSHOT : REAL, "")), Files.readString(file), tried));
                }
                return lost;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, worker);
    }

    /** Er steht wieder in der Welt. */
    void recall(UUID id) {
        worker.execute(() -> {
            try {
                unearth(id);
            } catch (IOException e) {
                logger.log(Level.WARNING, "Bewohner nicht aus dem Archiv geholt: " + id, e);
            }
        });
    }

    /** Überschreibt nie das Gedächtnis eines Lebenden. */
    private void unearth(UUID id) throws IOException {
        Path old = archive.resolve(id + ".json");
        if (Files.exists(old) && !Files.exists(file(id))) {
            Files.move(old, file(id));
        }
        for (String name : List.of(id + ".json", id + SNAPSHOT, id + REAL)) {
            Files.deleteIfExists(archive.resolve(name));
        }
    }

    private void tidy() {
        try (Stream<Path> files = Files.exists(archive) ? Files.list(archive) : Stream.empty()) {
            Instant limit = Instant.now().minus(KEEP);
            for (Path file : files.toList()) {
                if (Files.getLastModifiedTime(file).toInstant().isBefore(limit)) {
                    Files.delete(file);
                }
            }
        } catch (IOException e) {
            logger.log(Level.WARNING, "Archiv der Bewohner nicht aufgeräumt", e);
        }
    }

    /** Wartet, bis alles geschrieben ist, aber nicht ewig. */
    void close() {
        worker.shutdown();
        try {
            if (!worker.awaitTermination(CLOSE_SECONDS, TimeUnit.SECONDS)) {
                logger.warning("Nicht alle Bewohner wurden rechtzeitig gespeichert");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private Path file(UUID id) {
        return folder.resolve(id + ".json");
    }
}
