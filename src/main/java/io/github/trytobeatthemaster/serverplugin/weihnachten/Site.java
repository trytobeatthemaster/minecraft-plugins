package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Building.Column;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;

/** Bauplatz: prüft das Gelände, ebnet es ein und setzt dann die Struktur. */
final class Site {

    /** So breit läuft das Gelände außen herum an die Struktur heran. */
    static final int APRON = 3;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final Area area;
    private final Building.Shape shape;
    private final int x;
    private final int z;
    /** Spalten außen herum mit ihrem Abstand zur Struktur. */
    private final Map<Column, Integer> apron = new HashMap<>();

    Site(Area area, Building.Shape shape, int x, int z) {
        this.area = area;
        this.shape = shape;
        this.x = x;
        this.z = z;
        Set<Column> inside = shape.columns();
        Set<Column> edge = inside;
        for (int distance = 1; distance <= APRON; distance++) {
            Map<Column, Integer> next = new HashMap<>();
            for (Column column : edge) {
                for (int[] side : SIDES) {
                    Column beside = new Column(column.x() + side[0], column.z() + side[1]);
                    if (!inside.contains(beside) && !apron.containsKey(beside) && area.contains(x + beside.x(), z + beside.z())) {
                        next.put(beside, distance);
                    }
                }
            }
            apron.putAll(next);
            edge = next.keySet();
        }
    }

    /** Höhe für den Boden, oder {@link Area#NO_GROUND}, wenn hier Wasser, Steilhang oder Gebautes ist. */
    int findFloor() {
        int[] heights = new int[shape.columns().size()];
        int count = 0;
        for (Column column : shape.columns()) {
            if (!area.contains(x + column.x(), z + column.z())) {
                return Area.NO_GROUND;
            }
            int ground = area.ground(x + column.x(), z + column.z());
            if (ground == Area.NO_GROUND) {
                return Area.NO_GROUND;
            }
            heights[count++] = ground;
        }
        Arrays.sort(heights);
        int floor = heights[count / 2];
        int allowed = 4 + (int) Math.sqrt(count) / 8;
        if (heights[count - 1] - floor > allowed || floor - heights[0] > allowed || floor + shape.height() >= area.top()) {
            return Area.NO_GROUND;
        }
        for (Column column : apron.keySet()) {
            if (area.ground(x + column.x(), z + column.z()) == Area.NO_GROUND && !isWater(column)) {
                return Area.NO_GROUND;
            }
        }
        return isUntouched(floor) ? floor : Area.NO_GROUND;
    }

    private boolean isWater(Column column) {
        int cx = x + column.x();
        int cz = z + column.z();
        Material surface = area.get(cx, area.surface(cx, cz), cz);
        return surface == Material.WATER || surface == Material.ICE;
    }

    /** Auch was beim Einebnen abgetragen wird, muss natürlich sein, etwa kein Keller. */
    private boolean isUntouched(int floor) {
        for (Column column : shape.columns()) {
            int cx = x + column.x();
            int cz = z + column.z();
            for (int y = floor; y < area.ground(cx, cz); y++) {
                Material material = area.get(cx, y, cz);
                if (!Area.isEarth(material) && !Area.isVegetation(material)) {
                    return false;
                }
            }
        }
        return true;
    }

    void build(int floor) {
        blendApron(floor);
        for (Column column : shape.columns()) {
            int cx = x + column.x();
            int cz = z + column.z();
            clearAbove(cx, cz, floor, floor + shape.height());
            int ground = area.ground(cx, cz);
            for (int y = Math.min(ground, floor); ground != Area.NO_GROUND && y < floor; y++) {
                area.set(cx, y, cz, "dirt");
            }
            area.set(cx, floor, cz, "snow_block");
        }
        shape.place(area, x, floor, z);
    }

    /** Lässt nur das Gelände außen herum an die Struktur heranlaufen. */
    void blendApron(int floor) {
        for (Map.Entry<Column, Integer> entry : apron.entrySet()) {
            blend(x + entry.getKey().x(), z + entry.getKey().z(), floor, entry.getValue());
        }
    }

    /** Je weiter außen, desto weniger wird das Gelände angepasst. */
    private void blend(int cx, int cz, int floor, int distance) {
        int ground = area.ground(cx, cz);
        if (ground == Area.NO_GROUND) {
            return;
        }
        int target = Math.clamp(ground, floor - distance, floor + distance);
        Material surface = area.get(cx, ground, cz);
        clearAbove(cx, cz, target, target);
        for (int y = ground + 1; y < target; y++) {
            area.set(cx, y, cz, "dirt");
        }
        if (target != ground) {
            area.set(cx, target, cz, target > ground ? "snow_block" : surface.getKey().getKey());
        }
        if (area.get(cx, target, cz) == Material.GRASS_BLOCK) {
            area.set(cx, target, cz, "grass_block[snowy=true]");
        }
        area.set(cx, target + 1, cz, "snow[layers=" + (1 + (cx * 31 + cz * 17 & 1)) + "]");
    }

    private void clearAbove(int cx, int cz, int from, int atLeast) {
        int top = Math.min(area.top(), Math.max(area.surface(cx, cz), atLeast));
        for (int y = from + 1; y <= top; y++) {
            if (!area.get(cx, y, cz).isAir()) {
                area.set(cx, y, cz, Plan.AIR);
            }
        }
    }
}
