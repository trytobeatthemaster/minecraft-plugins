package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * Das Gelände zu einem Stadtplan, grob gerastert, mit den Flächen, die der Plan frei hält. Im Repo liegt nur ein erfundener Ort,
 * der Ordner eines echten kommt mit {@code -Dsiedlung.plan=<Ordner>}.
 */
final class MapTerrain implements Terrain {

    static final MapTerrain PLANNED = new MapTerrain((x, z) -> 0);
    private static final int LOWEST = 50;

    private final List<String> rows = resource("gelaende.txt").lines().toList();
    private final int step;
    private final int west;
    private final int north;
    /** Größer als 0, wo inzwischen ein Spieler wohnt */
    private final IntBinaryOperator claimed;

    MapTerrain(IntBinaryOperator claimed) {
        this.claimed = claimed;
        String[] head = rows.getFirst().split(" ");
        step = Integer.parseInt(head[0]);
        west = Integer.parseInt(head[1]);
        north = Integer.parseInt(head[2]);
    }

    static String resource(String name) {
        String folder = System.getProperty("siedlung.plan");
        try (InputStream in = folder == null ? MapTerrain.class.getResourceAsStream("/siedlung/beispiel/" + name)
            : Files.newInputStream(Path.of(folder, name))) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private char at(int x, int z, int layer) {
        String row = rows.get(Math.clamp(Math.floorDiv(z - north, step), 0, rows.size() - 2) + 1);
        return row.charAt(2 * Math.clamp(Math.floorDiv(x - west, step), 0, row.length() / 2 - 1) + layer);
    }

    @Override
    public int height(int x, int z) {
        return LOWEST + at(x, z, 0) - 'A';
    }

    @Override
    public Ground ground(int x, int z) {
        return at(x, z, 1) == '~' ? Ground.WASSER : Ground.WIESE;
    }

    @Override
    public boolean closed(int x, int z) {
        return claimed.applyAsInt(x, z) > 0;
    }

    @Override
    public boolean kept(int x, int z) {
        return at(x, z, 1) == '#';
    }

    @Override
    public boolean snowy() {
        return true;
    }

    @Override
    public boolean castle() {
        return false;
    }
}
