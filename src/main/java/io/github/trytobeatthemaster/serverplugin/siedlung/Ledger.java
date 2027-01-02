package io.github.trytobeatthemaster.serverplugin.siedlung;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.State;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Der Stand aller Orte in einer Datei. Rechnung, Tageszahl und was heute noch entsteht gehören zusammen und werden zusammen
 * geschrieben. Eine kaputte Datei kommt beiseite, ein Ort wird deshalb nie neu gegründet.
 */
public final class Ledger {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final String NAME = "stand.json";
    private static final String BEFORE = "stand-vorher.json";

    /** Alles, was einen Neustart übersteht. Feldnamen nie umbenennen. */
    public static final class Book {
        int version = 1;
        public State state = new State();
        boolean founded;
        /** Dorfzeit, zu der Tag 0 anfing. Rückt mit, solange angehalten ist, und kann vor aller Zeit liegen */
        long began;
        /** Dorfzeit der letzten Rechnung */
        long reckoned;
        /** Bis zu dieser Dorfzeit wurde schon hingesehen */
        long seen;
        /** Vom Admin angehalten */
        boolean resting;
        public Map<String, Page> pages = new LinkedHashMap<>();
        /** Was Spieler heute schon geholfen haben */
        public Map<UUID, Helped> helpers = new LinkedHashMap<>();

        public Page page(String place) {
            return pages.computeIfAbsent(place, unknown -> new Page());
        }
    }

    /** @param loads an diesem Dorftag */
    public record Helped(int day, int loads) {
    }

    /**
     * Jemand hat geändert, wie schnell ein Ort wächst.
     *
     * @param when Zeitpunkt nach ISO 8601, in UTC
     */
    public record PaceChange(String when, String who, int from, int to, String why) {
    }

    /** Was die Welt sich zu einem Ort merkt. */
    public static final class Page {
        public Shift shift = Shift.resting(List.of());
        /** Wer heute baut */
        public List<UUID> crew = new ArrayList<>();
        /** und woran, 0 an nichts */
        public int site;
        /** Aushänge der letzten Räte, der neueste zuerst */
        public List<String> posters = new ArrayList<>();
        public String planning = "";
        /** Wo der Villager eines Bürgers zuletzt stand. Wer hier fehlt, ist noch unterwegs */
        public Map<UUID, Point> bodies = new LinkedHashMap<>();
        /** Wurde zum Zombie und kann noch geheilt werden */
        public List<UUID> sick = new ArrayList<>();
        public Point depot;
        public Point board;
        /** Seit der Rechnung war jemand in der Nähe */
        public boolean visited;
        /** Änderungen am Wachstum, die neueste zuletzt */
        public List<PaceChange> paces = new ArrayList<>();
        /** Alles vom Anfang steht in der Welt */
        public boolean raised;
    }

    /**
     * @param book    null, wenn es noch keinen Stand gibt oder keiner lesbar ist
     * @param problem null, wenn alles in Ordnung ist
     * @param blocked Es gab einen Stand, aber er ist nicht zu lesen. Dann darf nichts neu gegründet werden
     */
    public record Loaded(Book book, String problem, boolean blocked) {
    }

    private final Path folder;
    private final Logger logger;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> new Thread(task, "Siedlungen speichern"));

    public Ledger(Path folder, Logger logger) {
        this.folder = folder;
        this.logger = logger;
    }

    /** Das erste Speichern ist viel langsamer als jedes weitere. Darf in jedem Thread laufen. */
    void warm() {
        GSON.toJson(new Book());
        GSON.getAdapter(State.class);
        GSON.getAdapter(Page.class);
    }

    public Loaded load() {
        String problem = null;
        for (String name : List.of(NAME, BEFORE)) {
            Path file = folder.resolve(name);
            if (!Files.exists(file)) {
                continue;
            }
            try {
                Book book = GSON.fromJson(Files.readString(file), Book.class);
                if (book == null || book.state == null || book.pages == null || book.helpers == null) {
                    throw new IOException("Datei ist unvollständig");
                }
                book.state.repair();
                return new Loaded(book, problem, false);
            } catch (IOException | RuntimeException e) {
                problem = (problem == null ? "" : problem + ". ") + name + " ist nicht lesbar (" + e.getMessage() + ")" + setAside(file);
            }
        }
        return new Loaded(null, problem, problem != null || hadOne());
    }

    private String setAside(Path file) {
        try {
            Path aside = folder.resolve("stand-kaputt-" + System.currentTimeMillis() + "-" + file.getFileName());
            Files.move(file, aside);
            return " und liegt jetzt als " + aside.getFileName() + " daneben";
        } catch (IOException e) {
            return " und ließ sich nicht wegräumen: " + e.getMessage();
        }
    }

    private boolean hadOne() {
        if (!Files.isDirectory(folder)) {
            return false;
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.anyMatch(file -> file.getFileName().toString().startsWith("stand-kaputt-"));
        } catch (IOException e) {
            return true;
        }
    }

    /** @param newDay der alte Stand bleibt einen Tag lang daneben liegen */
    public void save(Book book, boolean newDay) {
        String text = GSON.toJson(book);
        worker.execute(() -> {
            try {
                write(text, newDay);
            } catch (IOException | RuntimeException e) {
                logger.log(Level.SEVERE, "Stand der Siedlungen nicht gespeichert", e);
            }
        });
    }

    private void write(String text, boolean newDay) throws IOException {
        Files.createDirectories(folder);
        Path file = folder.resolve(NAME);
        if (newDay && Files.exists(file)) {
            Files.copy(file, folder.resolve(BEFORE), StandardCopyOption.REPLACE_EXISTING);
        }
        Path temp = folder.resolve(NAME + ".tmp");
        try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
            StandardOpenOption.TRUNCATE_EXISTING)) {
            ByteBuffer bytes = ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
            while (bytes.hasRemaining()) {
                channel.write(bytes);
            }
            channel.force(true);
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    CompletableFuture<Drafts.Prepared> prepare(Path folder, String encoded) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return Drafts.prepare(folder, encoded);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, worker);
    }

    /** Wartet, bis alles auf der Platte ist. */
    public void close() {
        worker.shutdown();
        try {
            if (!worker.awaitTermination(10, TimeUnit.SECONDS)) {
                logger.severe("Stand der Siedlungen wurde nicht rechtzeitig gespeichert");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
