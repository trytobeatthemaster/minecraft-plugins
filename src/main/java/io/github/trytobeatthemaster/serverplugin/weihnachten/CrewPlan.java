package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Routes;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Macht aus einer Struktur einen Auftrag für den Bautrupp. */
final class CrewPlan implements BuildPlan {

    private static final int FASTEST = 500;
    private static final int SLOWEST = 1900;

    private final Map<Pos, String> blocks = new HashMap<>();
    private final Set<Building.Column> columns;
    private final List<Map.Entry<Pos, String>> floor;
    private final Part part;
    private final Routes routes;
    private final int extent;

    CrewPlan(String title, Map<Plan.Pos, String> plan, Set<Building.Column> columns) {
        this.columns = columns;
        // Außen herum bleibt ein Streifen, auf dem der Trupp laufen kann
        extent = 1 + columns.stream().mapToInt(column -> Math.max(Math.abs(column.x()), Math.abs(column.z()))).max().orElse(0);
        columns.forEach(column -> blocks.put(new Pos(column.x(), 0, column.z()), "snow_block"));
        part = new Part(title, crew());
        plan.forEach((pos, block) -> {
            Pos spot = new Pos(pos.x(), pos.y(), pos.z());
            blocks.put(spot, block);
            if (pos.y() > 0) {
                part.blocks.put(spot, block);
            }
        });
        floor = blocks.entrySet().stream().filter(entry -> entry.getKey().y() == 0)
            .sorted(Comparator.comparingDouble(entry -> Math.hypot(entry.getKey().x(), entry.getKey().z())))
            .map(entry -> Map.entry(entry.getKey(), entry.getValue())).toList();
        routes = new Routes(this::isWalkable, extent, new Pos(0, 1, extent));
    }

    private boolean isWalkable(int x, int z) {
        return isFree(new Pos(x, 1, z)) && isFree(new Pos(x, 2, z));
    }

    private boolean isFree(Pos pos) {
        String block = blocks.get(pos);
        return block == null || block.equals(Plan.AIR);
    }

    @Override
    public int extent() {
        return extent;
    }

    @Override
    public List<Part> parts() {
        return List.of(part);
    }

    @Override
    public List<Map.Entry<Pos, String>> floorOrder() {
        return floor;
    }

    @Override
    public Routes routes() {
        return routes;
    }

    @Override
    public String blockAt(Pos pos) {
        return blocks.get(pos);
    }

    @Override
    public boolean usesColumn(int x, int z) {
        return columns.contains(new Building.Column(x, z));
    }

    @Override
    public int duration() {
        return Math.clamp(part.blocks.size() / 4, FASTEST, SLOWEST);
    }
}
