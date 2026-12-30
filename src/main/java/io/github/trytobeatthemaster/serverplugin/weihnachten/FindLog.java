package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Merkt sich, wo Strukturen stehen, für /weihnacht finde. Schreibt sofort, damit nichts verloren geht. */
final class FindLog {

    record Find(String id, String world, int x, int y, int z) {
    }

    private final Path file;
    private final Logger logger;
    private final Set<Find> finds = new LinkedHashSet<>();

    FindLog(Path file, Logger logger) {
        this.file = file;
        this.logger = logger;
        if (!Files.exists(file)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file)) {
                String[] parts = line.split(";");
                if (parts.length == 5) {
                    finds.add(new Find(parts[0], parts[1], Integer.parseInt(parts[2]), Integer.parseInt(parts[3]),
                        Integer.parseInt(parts[4])));
                }
            }
        } catch (IOException | NumberFormatException e) {
            logger.log(Level.WARNING, "Fundorte nicht vollständig lesbar: " + file, e);
        }
    }

    synchronized void add(Find find) {
        if (!finds.add(find)) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, String.join(";", find.id(), find.world(), "" + find.x(), "" + find.y(), "" + find.z())
                + System.lineSeparator(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            logger.log(Level.WARNING, "Fundort nicht gespeichert", e);
        }
    }

    synchronized List<Find> all() {
        return List.copyOf(finds);
    }
}
