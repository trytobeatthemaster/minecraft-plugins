package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Building.Column;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;

/**
 * Bauplatz: prüft das Gelände, ebnet es ein und setzt dann die Struktur.
 * Bei der Weltgenerierung kommt nur flaches, trockenes Gelände in Frage. Hat ein Spieler den Ort
 * ausgesucht (adapt), passt sich der Unterbau auch an Hänge und Wasser an.
 */
final class Site {

    /** So breit läuft das Gelände außen herum an die Struktur heran. */
    static final int APRON = 3;
    /** Am ausgesuchten Ort breiter, damit auch steile Hänge weich auslaufen. */
    static final int WIDE_APRON = 8;
    private static final int MAX_CUT = 24;
    private static final int MAX_FILL = 40;
    /** Ab dieser Tiefe bekommt der Unterbau außen eine Mauer. */
    private static final int WALL_DEPTH = 3;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final Area area;
    private final Building.Shape shape;
    private final int x;
    private final int z;
    private final boolean adapt;
    private String problem;
    /** Spalten außen herum mit ihrem Abstand zur Struktur. */
    private final Map<Column, Integer> apron = new HashMap<>();

    Site(Area area, Building.Shape shape, int x, int z, boolean adapt) {
        this.area = area;
        this.shape = shape;
        this.x = x;
        this.z = z;
        this.adapt = adapt;
        Set<Column> inside = shape.columns();
        Set<Column> edge = inside;
        for (int distance = 1; distance <= (adapt ? WIDE_APRON : APRON); distance++) {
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
        if (adapt) {
            return findAdaptedFloor();
        }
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

    /** Warum hier nicht gebaut werden kann, nach {@link #findFloor()}. */
    String problem() {
        return problem;
    }

    private int refuse(String reason) {
        problem = reason;
        return Area.NO_GROUND;
    }

    private int findAdaptedFloor() {
        int[] levels = new int[shape.columns().size()];
        int lowest = Integer.MAX_VALUE;
        int water = Area.NO_GROUND;
        int count = 0;
        for (Column column : shape.columns()) {
            int cx = x + column.x();
            int cz = z + column.z();
            Area.Terrain terrain = area.terrain(cx, cz);
            if (terrain.solid() == Area.NO_GROUND) {
                return refuse(terrain.obstacle() == Area.NO_GROUND ? "Hier ist kein Boden" : obstacle(cx, terrain.obstacle(), cz));
            }
            levels[count++] = terrain.level();
            lowest = Math.min(lowest, terrain.solid());
            water = Math.max(water, terrain.water());
        }
        for (Column column : apron.keySet()) {
            water = Math.max(water, area.terrain(x + column.x(), z + column.z()).water());
        }
        Arrays.sort(levels);
        // Die mittlere Höhe bewegt am wenigsten Erde. Unter den Wasserspiegel darf der Boden nicht, sonst läuft er voll
        int floor = Math.max(levels[count / 2], water);
        if (levels[count - 1] - floor > MAX_CUT || floor - lowest > MAX_FILL) {
            return refuse("Hier ist es zu steil");
        }
        if (floor + shape.height() >= area.top()) {
            return refuse("Hier ist es zu hoch");
        }
        for (Column column : shape.columns()) {
            int cx = x + column.x();
            int cz = z + column.z();
            int blocked = obstacleBetween(cx, floor, area.terrain(cx, cz).solid(), cz);
            if (blocked != Area.NO_GROUND) {
                return refuse(obstacle(cx, blocked, cz));
            }
        }
        return floor;
    }

    private String obstacle(int cx, int y, int cz) {
        String where = " (" + cx + " " + y + " " + cz + ")";
        return (area.get(cx, y, cz) == Material.LAVA ? "Hier ist Lava" : "Hier ist schon etwas gebaut") + where;
    }

    /** Was jemand rings um den Bauplatz gebaut hat, oder null. Gilt nur für Plätze, die ein Spieler ausgesucht hat. */
    String neighbour() {
        for (Column column : apron.keySet()) {
            Area.Terrain terrain = area.terrain(x + column.x(), z + column.z());
            if (terrain.solid() == Area.NO_GROUND && terrain.obstacle() != Area.NO_GROUND) {
                return "Zu nah an etwas Gebautem (" + (x + column.x()) + " " + terrain.obstacle() + " " + (z + column.z()) + ")";
            }
        }
        return null;
    }

    /** Auch was am Hang abgetragen wird, muss natürlich sein, etwa kein Keller. */
    private int obstacleBetween(int cx, int from, int to, int cz) {
        for (int y = from; y < to; y++) {
            if (!area.isNatural(cx, y, cz)) {
                return y;
            }
        }
        return Area.NO_GROUND;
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
        prepare(floor);
        for (Column column : shape.columns()) {
            int cx = x + column.x();
            int cz = z + column.z();
            clearAbove(cx, cz, floor, floor + shape.height());
            area.set(cx, floor, cz, "snow_block");
        }
        shape.place(area, x, floor, z);
    }

    /** Gleicht das Gelände außen herum an und baut den Unterbau. Über dem Boden bleibt innen alles, wie es ist. */
    void prepare(int floor) {
        if (adapt) {
            Set<Column> touched = new HashSet<>();
            shape.columns().forEach(column -> touched.add(new Column(x + column.x(), z + column.z())));
            apron.keySet().forEach(column -> touched.add(new Column(x + column.x(), z + column.z())));
            area.clearDecor(touched);
        }
        for (Map.Entry<Column, Integer> entry : apron.entrySet()) {
            if (adapt) {
                blendWide(x + entry.getKey().x(), z + entry.getKey().z(), floor, entry.getValue());
            } else {
                blend(x + entry.getKey().x(), z + entry.getKey().z(), floor, entry.getValue());
            }
        }
        for (Column column : shape.columns()) {
            int cx = x + column.x();
            int cz = z + column.z();
            int ground = adapt ? area.terrain(cx, cz).solid() : area.ground(cx, cz);
            String filling = adapt && floor - ground > WALL_DEPTH && isEdge(column) ? "stone_bricks" : "dirt";
            for (int y = Math.min(ground, floor); ground != Area.NO_GROUND && y < floor; y++) {
                area.set(cx, y, cz, filling);
            }
        }
    }

    private boolean isEdge(Column column) {
        for (int[] side : SIDES) {
            if (!shape.columns().contains(new Column(column.x() + side[0], column.z() + side[1]))) {
                return true;
            }
        }
        return false;
    }

    /** Läuft außen steiler aus. Wasser, Gebautes und tiefe Abgründe daneben bleiben, wie sie sind. */
    private void blendWide(int cx, int cz, int floor, int distance) {
        Area.Terrain terrain = area.terrain(cx, cz);
        int reach = distance <= APRON ? distance : APRON + (distance - APRON) * 2;
        int deepest = floor - APRON - (WIDE_APRON - APRON) * 2;
        if (terrain.solid() == Area.NO_GROUND || terrain.water() != Area.NO_GROUND || terrain.solid() < deepest) {
            return;
        }
        int target = Math.clamp(terrain.solid(), floor - reach, floor + reach);
        if (obstacleBetween(cx, target, terrain.solid(), cz) == Area.NO_GROUND) {
            shape(cx, cz, terrain.solid(), target);
        }
    }

    /** Je weiter außen, desto weniger wird das Gelände angepasst. */
    private void blend(int cx, int cz, int floor, int distance) {
        int ground = area.ground(cx, cz);
        if (ground != Area.NO_GROUND) {
            shape(cx, cz, ground, Math.clamp(ground, floor - distance, floor + distance));
        }
    }

    private void shape(int cx, int cz, int ground, int target) {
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
