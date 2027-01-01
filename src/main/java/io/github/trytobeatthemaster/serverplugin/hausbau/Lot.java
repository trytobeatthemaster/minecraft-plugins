package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Ein mit /haus gebautes Haus: alles, um nach einem Neustart weiterzubauen, umzubauen oder es zurückzunehmen.
 *
 * <p>Diese Datei ist sofort auf der Platte, die Welt erst beim nächsten Speichern. Deshalb hat jeder Zustand eine Nummer,
 * und fertige Chunks merken sich, welchen sie zeigen. Nach einem Absturz sieht man daran, was fehlt.
 *
 * @param built       wann der Bau begann, in Millisekunden
 * @param history     alle Zustände, die noch auf der Platte liegen könnten. Der letzte ist der jetzige oder der, der es werden soll
 * @param stand       Nummer dessen, was herauskommen soll. Der erste Bau hat 1, jeder Umbau und das Zurücknehmen zählen weiter
 * @param columns     alle Spalten mit y = 0, in denen das Haus je stand
 * @param fingerprint Prüfsumme des Bauplans. Ändert ein Update den Generator, passt sie nicht mehr
 * @param den         mit Pokerraum bestellt, fehlt in Dateien von früher
 * @param garden      wo der Garten liegt, fehlt in Dateien von früher, dann gibt es keinen
 * @param quick       ohne Bautrupp
 * @param work        in der Datei bleibt die letzte Arbeit stehen, bis feststeht, dass die Welt gespeichert ist
 */
record Lot(Place place, Style style, Purpose purpose, int wealth, long seed, long built, List<State> history, int stand,
           Set<Pos> columns, int fingerprint, boolean den, Garden garden, boolean quick, Work work) {

    enum Work { BAU, UMBAU, WEG, FERTIG }

    /** Ausbaustufe und Weihnachtsschmuck. */
    record State(int stage, boolean festive) {
    }

    /** Lage in der Welt. Das Grundstück ist rechteckig, half reicht von der Mitte bis zum Rand an der Straße entlang, back in die Tiefe. */
    record Place(UUID world, int x, int floor, int z, Side street, int half, int back) implements Terrain.Plot {

        @Override
        public boolean owns(int dx, int dz) {
            return Math.abs(dx) <= (street.dx == 0 ? half : back) && Math.abs(dz) <= (street.dx == 0 ? back : half);
        }

        @Override
        public int extent() {
            return Math.max(half, back);
        }

        @Override
        public String name(int dx, int dy, int dz) {
            return (x + dx) + " " + (floor + dy) + " " + (z + dz);
        }

        Place at(int newFloor) {
            return new Place(world, x, newFloor, z, street, half, back);
        }
    }

    static Lot create(Place place, Style style, Purpose purpose, int wealth, long seed, State state, boolean quick) {
        return new Lot(place, style, purpose, wealth, seed, System.currentTimeMillis(), List.of(state), 1, Set.of(), 0, false, Garden.NONE, quick, Work.BAU);
    }

    /** Nur vor dem Bau. */
    Lot den(boolean wanted) {
        return new Lot(place, style, purpose, wealth, seed, built, history, stand, columns, fingerprint, wanted, garden, quick, work);
    }

    /** Nur vor dem Bau. */
    Lot garden(Garden wanted) {
        return new Lot(place, style, purpose, wealth, seed, built, history, stand, columns, fingerprint, den, wanted, quick, work);
    }

    /** Auch dasselbe Haus am selben Ort bekommt beim nächsten Mal eine neue Kennung. */
    String id() {
        return seed + "_" + place.x + "_" + place.z + "_" + place.world.toString().substring(0, 8) + "_" + Long.toString(built, 36);
    }

    State now() {
        return history.getLast();
    }

    /** Was ein Chunk mit dieser Nummer zeigt, leer wenn dort noch gar nichts vom Haus steht. */
    Optional<State> shown(int number) {
        int first = stand - (work == Work.WEG ? 1 : 0) - (history.size() - 1);
        if (number < first) {
            return first == 1 ? Optional.empty() : Optional.of(history.getFirst());
        }
        return Optional.of(history.get(Math.min(number - first, history.size() - 1)));
    }

    String title() {
        return purpose.title + " im Stil von " + style.title;
    }

    Commission commission(Site site, State state) {
        return new Commission(site, purpose, style, wealth, state.stage, seed, state.festive, den, garden);
    }

    Lot at(int floor) {
        return with(place.at(floor), history, stand, columns, fingerprint, quick, work);
    }

    /** Der Plan steht fest. */
    Lot planned(House house) {
        Set<Pos> all = new HashSet<>(columns);
        all.addAll(house.columns());
        return with(place, history, stand, Set.copyOf(all), house.fingerprint(), quick, work);
    }

    Lot rebuild(State next, boolean nowQuick) {
        List<State> longer = new ArrayList<>(history);
        longer.add(next);
        return with(place, List.copyOf(longer), stand + 1, columns, fingerprint, nowQuick, Work.UMBAU);
    }

    Lot undo() {
        return work == Work.WEG ? this : with(place, history, stand + 1, columns, fingerprint, quick, Work.WEG);
    }

    Lot finished() {
        return with(place, history, stand, columns, fingerprint, quick, Work.FERTIG);
    }

    /** Die Welt ist so gespeichert, was vorher war, braucht niemand mehr. */
    Lot settled() {
        return with(place, List.of(now()), stand, columns, fingerprint, quick, Work.FERTIG);
    }

    Lot hurried() {
        return with(place, history, stand, columns, fingerprint, true, work);
    }

    private Lot with(Place newPlace, List<State> newHistory, int newStand, Set<Pos> newColumns, int newFingerprint, boolean nowQuick, Work newWork) {
        return new Lot(newPlace, style, purpose, wealth, seed, built, newHistory, newStand, newColumns, newFingerprint, den, garden, nowQuick, newWork);
    }

    void write(Path file) throws IOException {
        Properties values = new Properties();
        values.setProperty("stil", style.id());
        values.setProperty("zweck", purpose.id());
        values.setProperty("wohlstand", String.valueOf(wealth));
        values.setProperty("seed", String.valueOf(seed));
        values.setProperty("gebaut", String.valueOf(built));
        values.setProperty("verlauf", history.stream().map(state -> state.stage + " " + state.festive).collect(Collectors.joining(",")));
        values.setProperty("stand", String.valueOf(stand));
        values.setProperty("spalten", pack(columns, place.extent()));
        values.setProperty("welt", place.world.toString());
        values.setProperty("ort", place.x + " " + place.floor + " " + place.z);
        values.setProperty("strasse", place.street.name());
        values.setProperty("groesse", place.half + " " + place.back);
        values.setProperty("bauplan", String.valueOf(fingerprint));
        values.setProperty("pokerraum", String.valueOf(den));
        if (!garden.isNone()) {
            values.setProperty("garten", garden.text());
        }
        values.setProperty("sofort", String.valueOf(quick));
        values.setProperty("arbeit", work.name());
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        try (var out = Files.newBufferedWriter(temp)) {
            values.store(out, null);
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    static Lot read(Path file) throws IOException {
        Properties values = new Properties();
        try (var in = Files.newBufferedReader(file)) {
            values.load(in);
        }
        String[] spot = values.getProperty("ort").split(" ");
        String[] size = values.getProperty("groesse").split(" ");
        Place place = new Place(UUID.fromString(values.getProperty("welt")), Integer.parseInt(spot[0]), Integer.parseInt(spot[1]),
            Integer.parseInt(spot[2]), Side.valueOf(values.getProperty("strasse")), Integer.parseInt(size[0]), Integer.parseInt(size[1]));
        return new Lot(place, Style.byId(values.getProperty("stil")).orElseThrow(), Purpose.byId(values.getProperty("zweck")).orElseThrow(),
            Integer.parseInt(values.getProperty("wohlstand")), Long.parseLong(values.getProperty("seed")),
            Long.parseLong(values.getProperty("gebaut")), Stream.of(values.getProperty("verlauf").split(",")).map(Lot::state).toList(),
            Integer.parseInt(values.getProperty("stand")), unpack(values.getProperty("spalten"), place.extent()),
            Integer.parseInt(values.getProperty("bauplan")), Boolean.parseBoolean(values.getProperty("pokerraum")),
            values.containsKey("garten") ? Garden.of(values.getProperty("garten")) : Garden.NONE, Boolean.parseBoolean(values.getProperty("sofort")),
            Work.valueOf(values.getProperty("arbeit")));
    }

    private static State state(String text) {
        String[] parts = text.split(" ");
        return new State(Integer.parseInt(parts[0]), Boolean.parseBoolean(parts[1]));
    }

    private static String pack(Set<Pos> columns, int extent) {
        BitSet bits = new BitSet();
        columns.forEach(column -> bits.set((column.z() + extent) * (2 * extent + 1) + column.x() + extent));
        return Base64.getEncoder().encodeToString(bits.toByteArray());
    }

    private static Set<Pos> unpack(String text, int extent) {
        int width = 2 * extent + 1;
        return BitSet.valueOf(Base64.getDecoder().decode(text)).stream()
            .mapToObj(bit -> new Pos(bit % width - extent, 0, bit / width - extent)).collect(Collectors.toUnmodifiableSet());
    }
}
