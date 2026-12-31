package io.github.trytobeatthemaster.serverplugin.geld;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Geschenke, die noch unterwegs sind. Je Geschenk eine Datei, die erst nach der Übergabe gelöscht wird.
 * Eine defekte Datei bleibt liegen und stört die anderen nicht.
 */
final class GiftStore {

    /** item ist der gespeicherte Gegenstand, text darf leer sein. */
    record Parcel(UUID to, String from, String text, byte[] item) {
    }

    private final Path folder;
    private final Logger logger;
    /** Älteste zuerst, weil der Dateiname mit der Zeit beginnt. */
    private final Map<Path, Parcel> parcels = new TreeMap<>();

    GiftStore(Path folder, Logger logger) {
        this.folder = folder;
        this.logger = logger;
        if (!Files.isDirectory(folder)) {
            return;
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> all = Files.list(folder)) {
            all.filter(file -> file.toString().endsWith(".geschenk")).forEach(files::add);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Geschenke nicht lesbar: " + folder, e);
        }
        for (Path file : files) {
            try {
                String[] lines = Files.readString(file).split("\n", -1);
                parcels.put(file, new Parcel(UUID.fromString(lines[0]), lines[1], lines[2], Base64.getDecoder().decode(lines[3])));
            } catch (IOException | RuntimeException e) {
                logger.log(Level.SEVERE, "Geschenk nicht lesbar, es bleibt liegen: " + file, e);
            }
        }
    }

    /** Älteste zuerst, je mit der Datei, über die man es wieder löscht. */
    Map<Path, Parcel> of(UUID to) {
        Map<Path, Parcel> mine = new TreeMap<>(parcels);
        mine.values().removeIf(parcel -> !parcel.to().equals(to));
        return mine;
    }

    /** false: Es ließ sich nicht speichern, dann ist das Geschenk nicht unterwegs. */
    boolean add(Parcel parcel) {
        Path file = folder.resolve(System.currentTimeMillis() + "-" + UUID.randomUUID() + ".geschenk");
        try {
            BankFile.replace(file, String.join("\n", parcel.to().toString(), parcel.from(), parcel.text(),
                Base64.getEncoder().encodeToString(parcel.item())));
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Geschenk nicht gespeichert", e);
            return false;
        }
        parcels.put(file, parcel);
        return true;
    }

    /** Lässt die Datei liegen, versucht es aber erst nach dem nächsten Laden wieder. */
    void setAside(Path file) {
        parcels.remove(file);
    }

    void remove(Path file) {
        parcels.remove(file);
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Übergebenes Geschenk nicht löschbar, es käme nach dem Neuladen noch einmal: " + file, e);
        }
    }
}
