package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Routes;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Ein Bauplan zum Aufheben. Jeder Bau behält die Zeichnung, nach der er entstand: Ändert ein Update die Zeichner, bleibt Stehendes, wie
 * es ist, und ein späterer Ausbau weiß trotzdem genau, was er vorfindet.
 */
final class Drawing implements BuildPlan {

    private static final int FORMAT = 1;

    /** Ein Stück Boden, siehe {@link BuildPlan#level} und {@link BuildPlan#fills}. */
    record Column(int level, boolean fills) {
    }

    private final int extent;
    private final int depth;
    private final List<Part> parts;
    private final List<Map.Entry<Pos, String>> floor;
    private final Map<Pos, Column> columns;
    private final Map<Pos, String> blocks = new LinkedHashMap<>();

    /** @param columns alle Spalten, in denen geräumt werden darf, mit y = 0 */
    Drawing(int extent, int depth, List<Part> parts, List<Map.Entry<Pos, String>> floor, Map<Pos, Column> columns) {
        this.extent = extent;
        this.depth = depth;
        this.parts = List.copyOf(parts);
        this.floor = List.copyOf(floor);
        this.columns = Collections.unmodifiableMap(columns);
        floor.forEach(entry -> blocks.put(entry.getKey(), entry.getValue()));
        parts.forEach(part -> blocks.putAll(part.blocks));
    }

    static Drawing of(BuildPlan plan) {
        if (plan instanceof Drawing drawing) {
            return drawing;
        }
        Map<Pos, Column> columns = new LinkedHashMap<>();
        for (Pos column : plan.columns()) {
            columns.put(new Pos(column.x(), 0, column.z()), new Column(column.y(), plan.fills(column.x(), column.z())));
        }
        List<Map.Entry<Pos, String>> floor = plan.floorOrder().stream()
            .map(entry -> Map.entry(entry.getKey(), entry.getValue() == null ? plan.blockAt(entry.getKey()) : entry.getValue())).toList();
        return new Drawing(plan.extent(), plan.depth(), plan.parts(), floor, columns);
    }

    Map<Pos, String> blocks() {
        return Collections.unmodifiableMap(blocks);
    }

    Map<Pos, Column> ground() {
        return columns;
    }

    /** Dieselbe Zeichnung mit anderen Blöcken. change bekommt jeden Block und liefert den neuen, null lässt ihn weg. */
    Drawing changed(BiFunction<Pos, String, String> change, Map<Pos, String> more, String title, int turn) {
        List<Part> newParts = new ArrayList<>();
        for (Part part : parts) {
            Part copy = new Part(part.title, 1, part.turn);
            part.blocks.forEach((pos, state) -> {
                String next = change.apply(pos, state);
                if (next != null) {
                    copy.blocks.put(pos, next);
                }
            });
            if (!copy.blocks.isEmpty()) {
                newParts.add(copy);
            }
        }
        List<Map.Entry<Pos, String>> newFloor = new ArrayList<>();
        for (Map.Entry<Pos, String> entry : floor) {
            String next = change.apply(entry.getKey(), entry.getValue());
            if (next != null) {
                newFloor.add(Map.entry(entry.getKey(), next));
            }
        }
        if (!more.isEmpty()) {
            Part extra = new Part(title, 1, turn);
            extra.blocks.putAll(more);
            newParts.add(extra);
        }
        return new Drawing(extent, depth, newParts, newFloor, columns);
    }

    /** Schließt Löcher im Boden neben dem Bau. Was er selbst dort hinsetzt, geht vor. */
    Drawing covering(Map<Pos, String> cover) {
        Map<Pos, Column> more = new LinkedHashMap<>(columns);
        List<Map.Entry<Pos, String>> newFloor = new ArrayList<>();
        cover.forEach((pos, state) -> {
            Pos column = new Pos(pos.x(), 0, pos.z());
            if (!columns.containsKey(column)) {
                more.put(column, new Column(0, true));
                newFloor.add(Map.entry(pos, state));
            }
        });
        if (newFloor.isEmpty()) {
            return this;
        }
        newFloor.sort(Comparator.comparingInt((Map.Entry<Pos, String> entry) -> entry.getKey().y())
            .thenComparingInt(entry -> entry.getKey().x()).thenComparingInt(entry -> entry.getKey().z()));
        newFloor.addAll(floor);
        return new Drawing(extent, depth, parts, newFloor, more);
    }

    // ----------------------------------------------------------------- Bauplan

    @Override
    public int extent() {
        return extent;
    }

    @Override
    public int depth() {
        return depth;
    }

    @Override
    public List<Part> parts() {
        return parts;
    }

    @Override
    public List<Map.Entry<Pos, String>> floorOrder() {
        return floor;
    }

    @Override
    public Routes routes() {
        throw new UnsupportedOperationException("Hier bauen Bewohner, die finden ihren Weg selbst");
    }

    @Override
    public List<Pos> spots(Part part) {
        return List.of();
    }

    @Override
    public String blockAt(Pos pos) {
        return blocks.get(pos);
    }

    @Override
    public boolean usesColumn(int x, int z) {
        return columns.containsKey(new Pos(x, 0, z));
    }

    @Override
    public int level(int x, int z) {
        Column column = columns.get(new Pos(x, 0, z));
        return column == null ? 0 : column.level;
    }

    @Override
    public boolean fills(int x, int z) {
        Column column = columns.get(new Pos(x, 0, z));
        return column == null || column.fills;
    }

    // -------------------------------------------------------------------- Datei

    void write(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        List<String> palette = blocks.values().stream().distinct().toList();
        Map<String, Integer> index = new LinkedHashMap<>();
        palette.forEach(state -> index.put(state, index.size()));
        try (var out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(temp))))) {
            out.writeInt(FORMAT);
            out.writeInt(extent);
            out.writeInt(depth);
            out.writeInt(palette.size());
            for (String state : palette) {
                out.writeUTF(state);
            }
            write(out, floor, index);
            out.writeInt(parts.size());
            for (Part part : parts) {
                out.writeUTF(part.title);
                out.writeInt(part.turn);
                write(out, List.copyOf(part.blocks.entrySet()), index);
            }
            out.writeInt(columns.size());
            for (Map.Entry<Pos, Column> entry : columns.entrySet()) {
                out.writeByte(entry.getKey().x());
                out.writeByte(entry.getKey().z());
                out.writeByte(entry.getValue().level);
                out.writeBoolean(entry.getValue().fills);
            }
        }
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private static void write(DataOutputStream out, List<Map.Entry<Pos, String>> steps, Map<String, Integer> index) throws IOException {
        out.writeInt(steps.size());
        for (Map.Entry<Pos, String> step : steps) {
            out.writeByte(step.getKey().x());
            out.writeByte(step.getKey().y());
            out.writeByte(step.getKey().z());
            out.writeShort(index.get(step.getValue()));
        }
    }

    static Drawing read(Path file) throws IOException {
        try (var in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file))))) {
            int format = in.readInt();
            if (format != FORMAT) {
                throw new IOException("Bauplan in unbekanntem Format " + format + ": " + file);
            }
            int extent = in.readInt();
            int depth = in.readInt();
            String[] palette = new String[in.readInt()];
            for (int i = 0; i < palette.length; i++) {
                palette[i] = in.readUTF();
            }
            List<Map.Entry<Pos, String>> floor = steps(in, palette);
            List<Part> parts = new ArrayList<>();
            for (int left = in.readInt(); left > 0; left--) {
                Part part = new Part(in.readUTF(), 1, in.readInt());
                steps(in, palette).forEach(step -> part.blocks.put(step.getKey(), step.getValue()));
                parts.add(part);
            }
            Map<Pos, Column> columns = new LinkedHashMap<>();
            for (int left = in.readInt(); left > 0; left--) {
                columns.put(new Pos(in.readByte(), 0, in.readByte()), new Column(in.readByte(), in.readBoolean()));
            }
            return new Drawing(extent, depth, parts, floor, columns);
        }
    }

    private static List<Map.Entry<Pos, String>> steps(DataInputStream in, String[] palette) throws IOException {
        List<Map.Entry<Pos, String>> steps = new ArrayList<>();
        for (int left = in.readInt(); left > 0; left--) {
            steps.add(Map.entry(new Pos(in.readByte(), in.readByte(), in.readByte()), palette[in.readUnsignedShort()]));
        }
        return steps;
    }
}
