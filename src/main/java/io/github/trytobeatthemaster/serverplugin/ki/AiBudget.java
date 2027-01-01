package io.github.trytobeatthemaster.serverplugin.ki;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Was das Sprachmodell heute im Spiel gekostet hat und wie viel noch geht. Übersteht einen Neustart, gespeichert werden nur
 * Zahlen. Aus jedem Thread benutzbar.
 */
final class AiBudget {

    /** Grenzen für einen Tag, dollars ist ein Betrag in US-Dollar. */
    record Limits(int perPlayer, int perServer, double dollars) {
    }

    /** Verbrauch eines Tages. Feldnamen stehen in der Datei. */
    static final class Day {
        String date = "";
        int answers;
        double dollars;
        Map<UUID, Integer> players = new HashMap<>();
        /** Verworfene Antworten, gezählt nach dem Grund */
        Map<String, Integer> refused = new HashMap<>();
    }

    private final Path file;
    private final Limits limits;
    private final Supplier<LocalDate> today;
    private final Logger logger;
    private Day day;

    AiBudget(Path file, Limits limits, Supplier<LocalDate> today, Logger logger) {
        this.file = file;
        this.limits = limits;
        this.today = today;
        this.logger = logger;
        day = load();
    }

    private Day load() {
        try {
            Day saved = Files.exists(file) ? new Gson().fromJson(Files.readString(file), Day.class) : null;
            if (saved != null && saved.date != null && saved.players != null && saved.refused != null) {
                return saved;
            }
        } catch (IOException | JsonParseException e) {
            logger.log(Level.WARNING, "Verbrauch des Sprachmodells nicht lesbar, er zählt ab jetzt neu", e);
        }
        return new Day();
    }

    private Day now() {
        String date = today.get().toString();
        if (!day.date.equals(date)) {
            day = new Day();
            day.date = date;
        }
        return day;
    }

    synchronized boolean allows(UUID player) {
        Day now = now();
        return now.answers < limits.perServer() && now.dollars < limits.dollars() && of(player) < limits.perPlayer();
    }

    /** Verbucht eine Anfrage und speichert. Nicht im Haupt-Thread aufrufen. */
    synchronized void spend(UUID player, double dollars) {
        Day now = now();
        now.answers++;
        now.dollars += dollars;
        now.players.merge(player, 1, Integer::sum);
        try {
            Path temporary = file.resolveSibling(file.getFileName() + ".neu");
            Files.createDirectories(file.getParent());
            Files.writeString(temporary, new Gson().toJson(now));
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            logger.log(Level.WARNING, "Verbrauch des Sprachmodells nicht gespeichert", e);
        }
    }

    /** Eine bezahlte Antwort war nicht zu gebrauchen. Gespeichert wird das erst mit der nächsten Anfrage. */
    synchronized void refuse(String reason) {
        now().refused.merge(reason, 1, Integer::sum);
    }

    synchronized Map<String, Integer> refused() {
        return Map.copyOf(now().refused);
    }

    synchronized int of(UUID player) {
        return now().players.getOrDefault(player, 0);
    }

    synchronized int answers() {
        return now().answers;
    }

    synchronized double dollars() {
        return now().dollars;
    }

    synchronized Map<UUID, Integer> players() {
        return Map.copyOf(now().players);
    }

    Limits limits() {
        return limits;
    }
}
