package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Bezahlte Baupläne, die noch nicht fertig verbaut sind. Es zählt nur diese Liste, nicht der Gegenstand:
 * Im Papier steht eine Nummer, und jede Nummer baut genau einmal. Kopien und verlorene Pläne schaden deshalb nicht.
 */
final class BoughtPlans {

    /** serial steht im Gegenstand, building sagt, was er baut. */
    record Permit(UUID serial, String building, UUID buyer) {
    }

    private final Path file;
    private final Logger logger;
    private final Map<UUID, Permit> permits = new LinkedHashMap<>();
    /** Zeilen, die nicht lesbar waren, bleiben in der Datei stehen. */
    private final List<String> broken = new ArrayList<>();
    private boolean readable = true;

    BoughtPlans(Path file, Logger logger) {
        this.file = file;
        this.logger = logger;
        if (!Files.exists(file)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(file)) {
                try {
                    String[] parts = line.split(";");
                    Permit permit = new Permit(UUID.fromString(parts[0]), parts[1], UUID.fromString(parts[2]));
                    permits.put(permit.serial(), permit);
                } catch (RuntimeException e) {
                    broken.add(line);
                    logger.warning("Gekaufter Bauplan nicht lesbar: " + line);
                }
            }
        } catch (IOException e) {
            readable = false;
            logger.log(Level.SEVERE, "Gekaufte Baupläne nicht lesbar, bis zum nächsten Laden gibt es keine neuen", e);
        }
    }

    Permit get(UUID serial) {
        return permits.get(serial);
    }

    List<Permit> of(UUID buyer) {
        return permits.values().stream().filter(permit -> permit.buyer().equals(buyer)).toList();
    }

    /** Liefert null, wenn sich der Kauf nicht speichern lässt. */
    Permit add(String building, UUID buyer) {
        Permit permit = new Permit(UUID.randomUUID(), building, buyer);
        permits.put(permit.serial(), permit);
        if (!write()) {
            permits.remove(permit.serial());
            return null;
        }
        return permit;
    }

    void remove(UUID serial) {
        if (permits.remove(serial) != null) {
            write();
        }
    }

    private boolean write() {
        if (!readable) {
            return false;
        }
        List<String> lines = new ArrayList<>(broken);
        permits.values().forEach(permit -> lines.add(permit.serial() + ";" + permit.building() + ";" + permit.buyer()));
        try {
            Files.createDirectories(file.getParent());
            Path temp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(temp, lines);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Gekaufte Baupläne nicht gespeichert", e);
            return false;
        }
    }
}
