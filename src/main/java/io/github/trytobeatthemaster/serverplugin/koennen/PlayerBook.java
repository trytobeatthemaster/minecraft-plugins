package io.github.trytobeatthemaster.serverplugin.koennen;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Ein Schreiber für die Karte. Auch ein schneller Wiedereintritt liest erst nach dem letzten Schreiben. */
final class PlayerBook implements AutoCloseable {
    private final Path folder;
    private final Logger log;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ConcurrentLinkedQueue<Runnable> ready = new ConcurrentLinkedQueue<>();
    private final Map<UUID, Consumer<Progress>> waiting = new HashMap<>();
    // Nur im Schreiber. Einen neueren Stand bei einem Schreibfehler nicht durch den alten ersetzen.
    private final Map<UUID, String> failed = new HashMap<>();

    PlayerBook(Path folder, Logger log) {
        this.folder = folder;
        this.log = log;
    }

    private ProgressFile file(UUID id) {
        return new ProgressFile(folder.resolve(id + ".txt"));
    }

    void load(UUID id, Consumer<Progress> use) {
        if (waiting.containsKey(id)) {
            waiting.merge(id, use, Consumer::andThen);
            return;
        }
        waiting.put(id, use);
        worker.execute(() -> {
            try {
                Progress value = failed.containsKey(id) ? file(id).parse(failed.get(id)) : file(id).read();
                ready.add(() -> waiting.remove(id).accept(value));
            } catch (IOException e) {
                log.log(Level.SEVERE, "Können von " + id + " ruht, die Datei bleibt liegen", e);
                ready.add(() -> waiting.remove(id).accept(null));
            }
        });
    }

    void collect() {
        for (Runnable next; (next = ready.poll()) != null; ) {
            next.run();
        }
    }

    void save(UUID id, Progress progress) {
        String snapshot = ProgressFile.text(progress);
        worker.execute(() -> write(id, snapshot));
    }

    private void write(UUID id, String snapshot) {
        try {
            file(id).write(snapshot);
            failed.remove(id);
        } catch (IOException e) {
            failed.put(id, snapshot);
            log.log(Level.SEVERE, "Können von " + id + " nicht gespeichert", e);
        }
    }

    @Override
    public void close() {
        worker.execute(() -> Map.copyOf(failed).forEach(this::write));
        worker.close();
        ready.clear();
        waiting.clear();
    }
}
