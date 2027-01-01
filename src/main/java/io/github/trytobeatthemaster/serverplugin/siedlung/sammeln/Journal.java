package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import com.google.gson.Gson;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Nur der sichtbare Stand. Die Rechnung des Orts weiß davon nichts. */
final class Journal {

    private static final Gson GSON = new Gson();

    record Page(UUID world, Pit pit, Area grove, Quota quota, Map<String, SheepSlot> flock) {
        Page {
            flock = Map.copyOf(flock);
            if (world == null || quota == null || grove != null && (Math.max(grove.width(), grove.depth()) != 19 || Math.min(grove.width(), grove.depth()) != 13
                || pit != null && grove.meets(pit.area()))) {
                throw new IllegalArgumentException("Ungültige Sammelplätze");
            }
        }

        static Page read(Path file, UUID world) throws IOException {
            try {
                Page page = GSON.fromJson(Files.readString(file), Page.class);
                if (page == null || !world.equals(page.world)) {
                    throw new IOException("Fehlende oder fremde Karte");
                }
                return page;
            } catch (NoSuchFileException e) {
                return new Page(world, null, null, new Quota(-1, 0, 0), Map.of());
            } catch (RuntimeException e) {
                throw new IOException("Sammelplätze nicht lesbar", e);
            }
        }

        void write(Path file) throws IOException {
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temp, GSON.toJson(this));
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private final Path file;
    private final UUID world;
    private final Executor writer;
    private final Logger logger;
    private volatile boolean broken;
    Pit pit;
    Area grove;
    Quota quota;
    final Map<String, SheepSlot> flock = new HashMap<>();

    Journal(Path folder, UUID world, Executor writer, Logger logger) {
        file = folder.resolve("sammeln.json");
        this.world = world;
        this.writer = writer;
        this.logger = logger;
        try {
            Page page = Page.read(file, world);
            pit = page.pit;
            grove = page.grove;
            quota = page.quota;
            flock.putAll(page.flock);
        } catch (IOException e) {
            fail(e);
        }
    }

    boolean ready() {
        return !broken;
    }

    private void fail(Exception e) {
        broken = true;
        logger.log(Level.WARNING, "Das Sammeln bleibt vorerst gespielt: " + file, e);
    }

    /** Der Schreiber bekommt nur unveränderliche Werte und ruft nie in die Welt zurück. */
    CompletableFuture<Boolean> save() {
        if (broken) {
            return CompletableFuture.completedFuture(false);
        }
        Page page = new Page(world, pit, grove, quota, flock);
        return CompletableFuture.supplyAsync(() -> {
            if (!broken) {
                try {
                    page.write(file);
                    return true;
                } catch (IOException | RuntimeException e) {
                    fail(e);
                }
            }
            return false;
        }, writer);
    }
}
