package io.github.trytobeatthemaster.serverplugin.geld;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/** Hält die Bank auf der Platte. Ein einziger Thread schreibt, so kann kein alter Stand einen neuen überholen. */
final class BankFile {

    private static final long DELAY_SECONDS = 1;
    private static final long RETRY_SECONDS = 30;

    private final Path file;
    private final Logger logger;
    private final Bank bank;
    private final AtomicBoolean waiting = new AtomicBoolean();
    private final ScheduledExecutorService writer = Executors.newSingleThreadScheduledExecutor(
        Thread.ofPlatform().name("ServerPlugin-Bank").daemon().factory());
    private boolean readOnly;

    BankFile(Path file, Clock clock, Logger logger) {
        this.file = file;
        this.logger = logger;
        bank = new Bank(clock, () -> writeIn(DELAY_SECONDS));
        load();
    }

    Bank bank() {
        return bank;
    }

    /** Die Datei war nicht lesbar: Nichts, was jetzt gebucht wird, bliebe erhalten. */
    boolean isReadOnly() {
        return readOnly;
    }

    private void load() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            List<String> broken = bank.load(new String(Files.readAllBytes(file), StandardCharsets.UTF_8).lines().toList());
            if (!broken.isEmpty()) {
                Path copy = file.resolveSibling(file.getFileName() + ".defekt-" + System.currentTimeMillis());
                Files.copy(file, copy);
                logger.severe(broken.size() + " Zeilen der Konten sind nicht lesbar, Kopie liegt in " + copy);
            }
        } catch (IOException e) {
            readOnly = true;
            logger.log(Level.SEVERE, "Konten nicht lesbar. Bis zum nächsten Laden wird nichts gespeichert, damit "
                + file + " heil bleibt", e);
        }
    }

    /** Sammelt alles, was bis dahin gebucht wird, in einem Schreibvorgang. */
    private void writeIn(long seconds) {
        if (!readOnly && waiting.compareAndSet(false, true)) {
            writer.schedule(this::write, seconds, TimeUnit.SECONDS);
        }
    }

    private void write() {
        waiting.set(false);
        String text = bank.lines().stream().map(line -> line + "\n").collect(Collectors.joining());
        try {
            replace(file, text);
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Konten nicht gespeichert, neuer Versuch in " + RETRY_SECONDS + " s", e);
            writeIn(RETRY_SECONDS);
        }
    }

    /** Ersetzt die Datei als Ganzes, auch ein Stromausfall lässt nie eine halbe zurück. */
    static void replace(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.CREATE,
            StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
            ByteBuffer bytes = ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
            while (bytes.hasRemaining()) {
                channel.write(bytes);
            }
            // Erst auf die Platte, dann umbenennen, sonst wäre die Datei nach einem Stromausfall leer
            channel.force(true);
        }
        Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Schreibt den letzten Stand und wartet darauf. */
    void close() {
        try {
            if (!readOnly) {
                writer.submit(this::write).get(10, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            logger.log(Level.SEVERE, "Konten beim Beenden nicht gespeichert", e);
        } finally {
            writer.shutdownNow();
        }
    }
}
