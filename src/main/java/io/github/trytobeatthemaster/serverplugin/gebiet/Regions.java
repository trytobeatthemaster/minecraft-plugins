package io.github.trytobeatthemaster.serverplugin.gebiet;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/** Der jetzige Zustand aller Gebiete und wer wo schon gebaut hat. Ohne Bukkit, nur im Haupt-Thread benutzen. */
final class Regions {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final String STAGE = "etappe-";

    private static final class Builder {
        String name;
        long bloecke;
    }

    /** So steht es in der Datei. */
    private static final class Stored {
        Map<String, String> zustand = new TreeMap<>();
        Map<String, Map<UUID, Builder>> gebaut = new TreeMap<>();
    }

    /** Ein Gebiet oder eine ganze Etappe, opening ist die Ansage beim Öffnen. */
    record Selection(String id, String title, String opening, List<Region> regions) {
    }

    private final RegionMap map;
    private final Path file;
    private final Access[] access;
    private Stored stored = new Stored();
    private boolean changed;

    Regions(RegionMap map, Path file) {
        this.map = map;
        this.file = file;
        access = new Access[map.regions().size()];
        apply();
    }

    /** Ist die Datei mit dem Stand nicht lesbar, fliegt eine IOException, und es bleibt beim Zustand aus der Karte. */
    void load() throws IOException {
        if (!Files.exists(file)) {
            return;
        }
        try {
            Stored read = GSON.fromJson(Files.readString(file), Stored.class);
            if (read == null || read.zustand == null || read.gebaut == null) {
                throw new IOException("Der Inhalt ist unvollständig");
            }
            read.zustand.values().forEach(Access::of);
            stored = read;
        } catch (IOException | JsonParseException | IllegalArgumentException e) {
            // Nicht überschreiben, vielleicht lässt sich noch etwas retten
            Files.move(file, file.resolveSibling(file.getFileName() + ".defekt-" + System.currentTimeMillis()),
                StandardCopyOption.REPLACE_EXISTING);
            throw new IOException(e.getMessage(), e);
        }
        apply();
    }

    private void apply() {
        for (int i = 0; i < access.length; i++) {
            Region region = map.regions().get(i);
            String own = stored.zustand.get(region.id());
            access[i] = own == null ? region.initial() : Access.of(own);
        }
    }

    boolean isChanged() {
        return changed;
    }

    void save() throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, GSON.toJson(stored));
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        changed = false;
    }

    RegionMap map() {
        return map;
    }

    Access accessAt(int x, int z) {
        return access[map.indexAt(x >> 4, z >> 4)];
    }

    Region at(int x, int z) {
        return map.regions().get(map.indexAt(x >> 4, z >> 4));
    }

    Access access(Region region) {
        return access[map.regions().indexOf(region)];
    }

    void set(Region region, Access next) {
        stored.zustand.put(region.id(), next.key);
        access[map.regions().indexOf(region)] = next;
        changed = true;
    }

    /** Merkt sich, dass jemand im Gebiet etwas hingestellt hat, für die Warnung beim Sperren. */
    void built(Region region, UUID player, String name, int blocks) {
        Builder builder = stored.gebaut.computeIfAbsent(region.id(), id -> new HashMap<>()).computeIfAbsent(player, id -> new Builder());
        builder.name = name;
        builder.bloecke += blocks;
        changed = true;
    }

    /** Etwa "Tom (312 Blöcke), Anna (1 Block)", leer wenn dort noch niemand gebaut hat. */
    String builders(List<Region> regions) {
        Map<UUID, Builder> sum = new HashMap<>();
        for (Region region : regions) {
            stored.gebaut.getOrDefault(region.id(), Map.of()).forEach((id, builder) -> {
                Builder total = sum.computeIfAbsent(id, key -> new Builder());
                total.name = builder.name;
                total.bloecke += builder.bloecke;
            });
        }
        return sum.values().stream().sorted(Comparator.comparingLong((Builder builder) -> builder.bloecke).reversed())
            .map(builder -> builder.name + " (" + builder.bloecke + (builder.bloecke == 1 ? " Block)" : " Blöcke)"))
            .collect(Collectors.joining(", "));
    }

    /** Kennung oder Name eines Gebiets, oder "etappe-2" für alle dieser Etappe. Null, wenn es das nicht gibt. */
    Selection select(String wanted) {
        String key = wanted.strip().toLowerCase(Locale.ROOT);
        for (Region region : map.regions()) {
            if (region.id().equals(key) || region.name().toLowerCase(Locale.ROOT).equals(key)) {
                String own = region.opening().isEmpty() ? "Der Weg ist frei: " + region.name() + "." : region.opening();
                return new Selection(region.id(), region.name(), own, List.of(region));
            }
        }
        for (int number : stages()) {
            if (key.equals(STAGE + number)) {
                List<Region> all = map.regions().stream().filter(region -> region.stage() == number).toList();
                RegionMap.Stage stage = map.stage(number);
                String names = all.stream().map(Region::name).collect(Collectors.joining(", "));
                return new Selection(key, stage.name().isEmpty() ? names : stage.name(),
                    stage.opening().isEmpty() ? "Der Weg ist frei: " + names + "." : stage.opening(), all);
            }
        }
        return null;
    }

    private List<Integer> stages() {
        return map.regions().stream().map(Region::stage).distinct().sorted().toList();
    }

    /** Alles, was {@link #select} kennt. */
    List<String> choices() {
        List<String> result = new ArrayList<>(map.regions().stream().map(Region::id).toList());
        stages().forEach(number -> result.add(STAGE + number));
        return result;
    }

    /** Was geschehen würde, ein Satz je Zeile. */
    List<String> preview(Selection selection, Access next) {
        List<Region> affected = selection.regions().stream().filter(region -> access(region) != next).toList();
        List<String> lines = new ArrayList<>();
        if (affected.isEmpty()) {
            lines.add(selection.title() + " ist schon " + next.key + ".");
            return lines;
        }
        String names = affected.stream().map(region -> region.name() + " (jetzt " + access(region).key + ")").collect(Collectors.joining(", "));
        long side = Math.round(Math.sqrt(affected.stream().mapToInt(map::size).sum()) * 16);
        lines.add((next == Access.OPEN ? "Geöffnet wird: " : next == Access.LOCKED ? "Gesperrt wird: " : "Baustelle wird: ") + names
            + ", zusammen so groß wie " + side + " x " + side + " Blöcke.");
        String builders = builders(affected);
        switch (next) {
            case OPEN -> {
                lines.add("Danach darf dort jeder bauen. Kartenstücke lassen sich dann nicht mehr tauschen, ohne Gebautes zu verlieren.");
                lines.add("Ansage: „" + selection.opening() + "“");
            }
            case LOCKED -> lines.add("Danach darf dort niemand mehr etwas verändern, durchreisen geht weiter.");
            case SITE -> lines.add("Danach kommt niemand mehr hinein. Wer gerade dort ist, wird an den Rand gesetzt.");
        }
        if (next != Access.OPEN) {
            lines.add(builders.isEmpty() ? "Gebaut hat dort bisher niemand."
                : "Achtung, dort haben schon gebaut: " + builders + ". Es bleibt stehen, solange das Kartenstück nicht getauscht wird.");
        }
        return lines;
    }

    boolean isDone(Selection selection, Access next) {
        return selection.regions().stream().allMatch(region -> access(region) == next);
    }
}
