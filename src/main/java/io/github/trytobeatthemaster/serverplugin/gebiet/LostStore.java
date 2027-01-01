package io.github.trytobeatthemaster.serverplugin.gebiet;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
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
 * Sachen, die an der Grenze auf ihren Besitzer warten. Je Bündel eine Datei, eine defekte bleibt liegen und stört die
 * anderen nicht.
 */
final class LostStore {

    private static final String SUFFIX = ".fund";

    /** items sind die gespeicherten Gegenstände. */
    record Bundle(UUID owner, int x, int z, int experience, byte[] items) {
    }

    private final Path folder;
    private final Logger logger;
    /** Älteste zuerst, weil der Dateiname mit der Zeit beginnt. */
    private final Map<Path, Bundle> bundles = new TreeMap<>();

    LostStore(Path folder, Logger logger) {
        this.folder = folder;
        this.logger = logger;
        if (!Files.isDirectory(folder)) {
            return;
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> all = Files.list(folder)) {
            all.filter(file -> file.toString().endsWith(SUFFIX)).forEach(files::add);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Fundsachen nicht lesbar: " + folder, e);
        }
        for (Path file : files) {
            try {
                String[] lines = Files.readString(file).split("\n");
                bundles.put(file, new Bundle(UUID.fromString(lines[0]), Integer.parseInt(lines[1]), Integer.parseInt(lines[2]),
                    Integer.parseInt(lines[3]), lines.length > 4 ? Base64.getDecoder().decode(lines[4]) : new byte[0]));
            } catch (IOException | RuntimeException e) {
                logger.log(Level.SEVERE, "Fundsache nicht lesbar, sie bleibt liegen: " + file, e);
            }
        }
    }

    boolean isEmpty() {
        return bundles.isEmpty();
    }

    Map<Path, Bundle> of(UUID owner) {
        Map<Path, Bundle> mine = new TreeMap<>(bundles);
        mine.values().removeIf(bundle -> !bundle.owner().equals(owner));
        return mine;
    }

    /** false: Es ließ sich nicht speichern, dann muss der Aufrufer die Sachen anders loswerden. */
    boolean add(Bundle bundle) {
        return write(folder.resolve(System.currentTimeMillis() + "-" + UUID.randomUUID() + SUFFIX), bundle);
    }

    /** Ersetzt ein Bündel durch den Rest, der nicht ins Inventar gepasst hat. */
    boolean replace(Path file, Bundle rest) {
        return write(file, rest);
    }

    private boolean write(Path file, Bundle bundle) {
        try {
            Files.createDirectories(folder);
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(temp, String.join("\n", bundle.owner().toString(), "" + bundle.x(), "" + bundle.z(), "" + bundle.experience(),
                Base64.getEncoder().encodeToString(bundle.items())), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE, StandardOpenOption.SYNC);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Fundsache nicht gespeichert", e);
            return false;
        }
        bundles.put(file, bundle);
        return true;
    }

    /** false: Die Datei ist noch da, dann dürfen die Sachen nicht ausgegeben werden, sonst gäbe es sie zweimal. */
    boolean remove(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Fundsache nicht löschbar: " + file, e);
            return false;
        }
        bundles.remove(file);
        return true;
    }
}
