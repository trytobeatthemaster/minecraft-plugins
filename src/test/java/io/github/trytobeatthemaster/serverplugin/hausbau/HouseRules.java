package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Prüft ein Haus gegen die Bauregeln und nennt jede Verletzung mit Stelle. Rechnet in der Südansicht des Plans. */
final class HouseRules {

    private static final int[][] STEPS = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private static final Pattern FORBIDDEN = Pattern.compile(".*(nether|quartz|crimson|warped|blackstone|basalt|soul|glowstone"
        + "|shroomlight|gold|diamond|emerald|netherite|lapis|redstone|iron_block|iron_bars|anvil|beacon|purpur|end_stone|magma"
        + "|obsidian|amethyst|prismarine|sea_lantern|copper_block|raw_|ancient|shulker|spawner|command).*");
    private static final Map<String, Boolean> KNOWN = new HashMap<>();
    private static final int MAX_BLOCKS = 9000;
    private static final int DARK = 3;

    private final House house;
    private final Grid grid;
    private final Site site;
    private final List<String> faults = new ArrayList<>();
    /** Alle Stellen mit einem Block, und der Kasten darum mit einem Block Luft. */
    private final List<int[]> solid = new ArrayList<>();
    private final int[] low = {99, 99, 99};
    private final int[] high = {-99, -99, -99};

    private HouseRules(House house) {
        this.house = house;
        grid = house.grid;
        // Vor der Tür liegt der Boden so hoch, wie ihn der Bau haben will
        Map<Pos, Integer> way = new HashMap<>();
        house.graded().forEach((pos, level) -> way.put(local(pos), level));
        site = house.order().site().facingSouth().graded(way);
        for (int cell = 0; cell < grid.length(); cell++) {
            if (grid.at(cell) != null && !grid.at(cell).equals(Grid.AIR)) {
                int[] at = {grid.x(cell), grid.y(cell), grid.z(cell)};
                solid.add(at);
                for (int i = 0; i < 3; i++) {
                    low[i] = Math.min(low[i], at[i] - 1);
                    high[i] = Math.max(high[i], at[i] + 1);
                }
            }
        }
    }

    static List<String> check(House house) {
        HouseRules rules = new HouseRules(house);
        rules.blocks();
        rules.held();
        rules.tight();
        rules.reachable();
        rules.lit();
        rules.dressed();
        rules.roofed();
        return rules.faults;
    }

    private void fault(String what, int x, int y, int z) {
        if (faults.size() < 12) {
            faults.add(what + " bei " + x + " " + y + " " + z + ": " + grid.get(x, y, z));
        }
    }

    private int cell(int x, int y, int z) {
        return ((y - Grid.BOTTOM) * grid.size + z + grid.reach) * grid.size + x + grid.reach;
    }

    /** Nur eigener Grund, nichts Teures, nichts aus dem Nether, begrenzte Größe. */
    private void blocks() {
        for (int[] at : solid) {
            int x = at[0];
            int y = at[1];
            int z = at[2];
            String block = grid.get(x, y, z);
            if (!site.owns(x, z)) {
                fault("Über der Grenze", x, y, z);
            }
            if (KNOWN.computeIfAbsent(block, state -> FORBIDDEN.matcher(Blocks.name(state)).matches())) {
                fault("Verboten", x, y, z);
            }
            support(block, x, y, z);
        }
        if (solid.size() > MAX_BLOCKS) {
            faults.add("Zu groß: " + solid.size() + " Blöcke");
        }
    }

    /** Was ohne Halt abfiele, sobald sich daneben etwas ändert. */
    private void support(String block, int x, int y, int z) {
        String name = Blocks.name(block);
        String below = below(x, y, z);
        String above = grid.get(x, y + 1, z);
        if (name.equals("lantern")) {
            String holder = Blocks.has(block, "hanging=true") ? above : below;
            boolean held = !Blocks.name(holder).endsWith("_leaves") && Blocks.has(block, "hanging=true")
                ? !above.equals(Grid.AIR) && !Blocks.isPassable(above) && !(Blocks.isStairs(above) && Blocks.has(above, "half=top"))
                : !below.equals(Grid.AIR) && !Blocks.isPassable(below) && !Blocks.name(holder).endsWith("_leaves");
            if (!held) {
                fault("Laterne ohne Halt", x, y, z);
            }
        } else if (name.equals("snow") && !Blocks.isFlatOnTop(below) && !Blocks.name(below).endsWith("_leaves") || name.endsWith("candle") && !carries(below) || name.endsWith("_carpet") && below.equals(Grid.AIR)
            || Blocks.has(block, "half=lower") && !Blocks.isFlatOnTop(below)) {
            fault("Ohne Untergrund", x, y, z);
        }
        if (name.equals("wall_torch") || name.endsWith("_wall_banner")) {
            for (Side side : Side.values()) {
                if (Blocks.has(block, "facing=" + side.key()) && !Blocks.isFull(grid.get(x - side.dx, y, z - side.dz))) {
                    fault("Fackel ohne Wand", x, y, z);
                }
            }
        }
        if (Blocks.has(block, "half=lower") && !Blocks.name(above).equals(name)) {
            fault("Halbe Tür", x, y, z);
        }
    }

    /** Oben in der Mitte fest genug für eine Kerze. */
    private static boolean carries(String block) {
        return Blocks.isFlatOnTop(block) || Blocks.name(block).endsWith("_trapdoor") && Blocks.has(block, "half=top") && Blocks.has(block, "open=false");
    }

    private String below(int x, int y, int z) {
        return site.height(x, z) >= y - 1 ? "dirt" : grid.get(x, y - 1, z);
    }

    /** Alles hängt über Flächen oder Kanten mit dem Boden zusammen, Dachreihen berühren sich nur an Kanten. */
    private void held() {
        BitSet seen = new BitSet();
        ArrayDeque<int[]> open = new ArrayDeque<>();
        for (int[] at : solid) {
            if (at[1] - 1 <= site.height(at[0], at[2])) {
                seen.set(cell(at[0], at[1], at[2]));
                open.add(at);
            }
        }
        while (!open.isEmpty()) {
            int[] at = open.poll();
            for (int i = 0; i < 27; i++) {
                int dx = i % 3 - 1;
                int dy = i / 3 % 3 - 1;
                int dz = i / 9 - 1;
                int x = at[0] + dx;
                int y = at[1] + dy;
                int z = at[2] + dz;
                if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) < 3 && grid.contains(x, y, z) && isBlock(x, y, z)
                    && !seen.get(cell(x, y, z))) {
                    seen.set(cell(x, y, z));
                    open.add(new int[] {x, y, z});
                }
            }
        }
        for (int[] at : solid) {
            if (!seen.get(cell(at[0], at[1], at[2]))) {
                fault("Schwebt", at[0], at[1], at[2]);
            }
        }
    }

    private boolean isBlock(int x, int y, int z) {
        return !grid.isFree(x, y, z);
    }

    /**
     * Bei geschlossenen Türen kommt von außen keine Luft hinein. Gerechnet wird in Achteln eines Blocks, denn neben
     * Stufen und Treppen bleibt sonst unbemerkt ein halber Block offen.
     */
    private void tight() {
        int width = 2 * (high[0] - low[0] + 1);
        int depth = 2 * (high[2] - low[2] + 1);
        int layers = 2 * (high[1] - low[1] + 1);
        BitSet closed = new BitSet(width * depth * layers);
        for (int y = low[1]; y <= high[1]; y++) {
            for (int z = low[2]; z <= high[2]; z++) {
                for (int x = low[0]; x <= high[0]; x++) {
                    int mask = y <= site.height(x, z) ? 255 : Blocks.filled(grid.get(x, y, z));
                    for (int i = 0; mask != 0 && i < 8; i++) {
                        if ((mask >> i & 1) == 1) {
                            closed.set(((2 * (y - low[1]) + (i >> 2)) * depth + 2 * (z - low[2]) + (i >> 1 & 1)) * width + 2 * (x - low[0]) + (i & 1));
                        }
                    }
                }
            }
        }
        int[] steps = {1, -1, width, -width, width * depth, -width * depth};
        int[] open = new int[width * depth * layers];
        int[] from = new int[open.length];
        int count = 0;
        int start = (layers - 1) * depth * width;
        closed.set(start);
        open[count++] = start;
        BitSet seen = new BitSet(open.length);
        seen.set(start);
        for (int i = 0; i < count; i++) {
            int at = open[i];
            int x = at % width;
            int z = at / width % depth;
            int y = at / width / depth;
            for (int step = 0; step < 6; step++) {
                boolean inside = switch (step) {
                    case 0 -> x < width - 1;
                    case 1 -> x > 0;
                    case 2 -> z < depth - 1;
                    case 3 -> z > 0;
                    case 4 -> y < layers - 1;
                    default -> y > 0;
                };
                int next = at + steps[step];
                if (inside && !closed.get(next)) {
                    closed.set(next);
                    seen.set(next);
                    from[next] = at;
                    open[count++] = next;
                }
            }
        }
        for (Pos pos : house.standing) {
            int at = (2 * (pos.y() - low[1]) * depth + 2 * (pos.z() - low[2])) * width + 2 * (pos.x() - low[0]);
            if (seen.get(at)) {
                // Zurück bis zu der Stelle, an der es hereinzieht
                int gap = at;
                while (from[gap] != start && isIndoors(gap % width / 2 + low[0], gap / width / depth / 2 + low[1], gap / width % depth / 2 + low[2])) {
                    gap = from[gap];
                }
                fault("Undicht", gap % width / 2 + low[0], gap / width / depth / 2 + low[1], gap / width % depth / 2 + low[2]);
                return;
            }
        }
    }

    private boolean isIndoors(int x, int y, int z) {
        for (Body body : house.layout.bodies) {
            if (body.hasRooms() && body.roofed().contains(x, z)) {
                for (int up = y; up <= high[1]; up++) {
                    if (!grid.isFree(x, up, z)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    // ----------------------------------------------------------------------- Wege

    private boolean isFree(int x, int y, int z) {
        return y > (isBuilt(x, z) ? lowest(x, z) : site.height(x, z)) && Blocks.isPassable(grid.get(x, y, z));
    }

    /** Unter dem Haus ist bis zum tiefsten Boden ausgeschachtet, unter Pfahlhäusern gar nicht. */
    private int lowest(int x, int z) {
        int height = site.height(x, z);
        return house.layout.stilts ? height : Math.min(height, house.layout.bodies.stream()
            .filter(body -> body.hasRooms() && body.ground().contains(x, z)).mapToInt(Body::floor).min().orElse(height));
    }

    private boolean isBuilt(int x, int z) {
        return house.layout.bodies.stream().anyMatch(body -> body.hasRooms() && body.ground().contains(x, z));
    }

    private boolean isStand(int x, int y, int z) {
        String below = below(x, y, z);
        return grid.contains(x, y, z) && isFree(x, y, z) && isFree(x, y + 1, z) && (Blocks.isFlatOnTop(below) || Blocks.isStep(below));
    }

    /** Von der Straße durch die Tür zu jedem freien Platz, jedem Bett, Arbeitsplatz und Lager. */
    private void reachable() {
        int x = house.layout.main().ground().x1() + house.layout.door;
        int z = house.layout.main().ground().z2() + 1;
        while (site.owns(x, z + 1)) {
            z++;
        }
        // Auf der Straße davor steht man auf dem Boden, von dort geht es höchstens einen Block hinauf
        int road = site.curbed() ? site.height(x, z + 1) : site.water(x, z) ? 0 : Math.max(site.height(x, z + 1), site.height(x, z));
        int y = road + 2;
        while (!isStand(x, y, z) && y > road) {
            y--;
        }
        // Auf eine ganze Stufe, die selbst schon einen Block höher liegt, kommt niemand mehr
        if (!isStand(x, y, z) || site.curbed() && y > road + 1 && !Blocks.isStep(below(x, y, z))) {
            fault("Kein Zugang von der Straße", x, y, z);
            return;
        }
        BitSet seen = walk(List.of(new int[] {x, y, z}), false);
        // In den Garten darf niemand über den Grund der Nachbarn müssen
        if (!house.gardenColumns().isEmpty()) {
            BitSet own = walk(front(), true);
            if (house.gardenColumns().stream().map(this::local).noneMatch(pos -> own.get(cell(pos.x(), site.height(pos.x(), pos.z()) + 1, pos.z())))) {
                faults.add("Kein Weg in den Garten");
            }
        }
        for (Pos pos : house.standing) {
            if (!seen.get(cell(pos.x(), pos.y(), pos.z()))) {
                fault("Nicht erreichbar", pos.x(), pos.y(), pos.z());
            }
        }
        // Auf den Pokerplätzen liegen Stufen, man steht darin
        house.den().ifPresent(den -> den.seats().stream().map(this::local).filter(seat -> !seen.get(cell(seat.x(), seat.y() + 1, seat.z())))
            .forEach(seat -> fault("Pokerplatz nicht erreichbar", seat.x(), seat.y(), seat.z())));
        if (house.standing.stream().mapToInt(Pos::y).max().orElse(0) < house.layout.main().floor(house.layout.main().storeys() - 1) + 1) {
            faults.add("Oberstes Geschoss fehlt");
        }
        for (List<Pos> spots : List.of(house.beds(), house.workplaces(), house.stores())) {
            for (Pos spot : spots) {
                Pos at = local(spot);
                boolean near = false;
                for (Side side : Side.values()) {
                    near |= seen.get(cell(at.x() + side.dx, at.y(), at.z() + side.dz));
                }
                if (!near) {
                    fault("Niemand kommt heran", at.x(), at.y(), at.z());
                }
            }
        }
    }

    /** Wohin man von dort zu Fuß kommt. */
    private BitSet walk(List<int[]> starts, boolean onlyOwn) {
        BitSet seen = new BitSet();
        ArrayDeque<int[]> open = new ArrayDeque<>(starts);
        starts.forEach(at -> seen.set(cell(at[0], at[1], at[2])));
        while (!open.isEmpty()) {
            int[] at = open.poll();
            for (Side side : Side.values()) {
                int nx = at[0] + side.dx;
                int nz = at[2] + side.dz;
                if (onlyOwn && !site.owns(nx, nz)) {
                    continue;
                }
                for (int ny = at[1] + 1; ny >= at[1] - 1; ny--) {
                    boolean room = ny <= at[1] || isFree(at[0], at[1] + 2, at[2]) || isLow(at, nx, ny, nz);
                    boolean below = ny >= at[1] || isFree(nx, at[1] + 1, nz);
                    if (room && below && isStand(nx, ny, nz) && !seen.get(cell(nx, ny, nz))) {
                        seen.set(cell(nx, ny, nz));
                        open.add(new int[] {nx, ny, nz});
                    }
                }
            }
        }
        return seen;
    }

    /** Von Treppe zu Treppe geht es ohne Sprung, da stört eine Markise über dem Kopf nicht. */
    private boolean isLow(int[] at, int nx, int ny, int nz) {
        String above = grid.get(at[0], at[1] + 2, at[2]);
        return Blocks.isStairs(below(at[0], at[1], at[2])) && Blocks.isStairs(below(nx, ny, nz)) && Blocks.has(above, "half=top")
            && Blocks.has(above, "open=false");
    }

    /** Wo man überall von der Straße auf das Grundstück treten kann. */
    private List<int[]> front() {
        List<int[]> starts = new ArrayList<>();
        for (int x = -grid.reach; x <= grid.reach; x++) {
            int z = grid.reach;
            while (z > -grid.reach && !site.owns(x, z)) {
                z--;
            }
            for (int y = site.height(x, z + 1); site.owns(x, z) && !site.water(x, z) && y <= Math.max(site.height(x, z), site.height(x, z + 1)) + 2; y++) {
                if (isStand(x, y, z)) {
                    starts.add(new int[] {x, y, z});
                }
            }
        }
        return starts;
    }

    private Pos local(Pos pos) {
        return io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.turn(pos.x(), pos.y(), pos.z(),
            -house.order().site().turns());
    }

    /** Monster entstehen im Dunkeln, also gibt es innen kein Dunkel. */
    private void lit() {
        Light light = new Light(grid);
        for (Pos pos : house.standing) {
            if (light.at(pos.x(), pos.y(), pos.z()) < DARK) {
                fault("Dunkel", pos.x(), pos.y(), pos.z());
            }
        }
        litOutside(light);
    }

    /** Zur Straße hat jedes Obergeschoss ein Fenster, eine Tür oder eine Ladeluke, auch wenn davor etwas angebaut ist. */
    private void dressed() {
        Body main = house.layout.main();
        for (int storey = 1; storey < main.storeys(); storey++) {
            Area area = main.area(storey);
            boolean found = false;
            for (int z = area.z2(); z <= Math.min(grid.reach, area.z2() + 9); z++) {
                for (int x = area.x1(); x <= area.x2(); x++) {
                    for (int y = main.floor(storey) + 1; y < main.floor(storey) + Body.STOREY; y++) {
                        String name = Blocks.name(grid.get(x, y, z));
                        found |= name.endsWith("_pane") || name.endsWith("_door") || name.endsWith("_trapdoor");
                    }
                }
            }
            if (!found) {
                fault("Kein Fenster zur Straße", area.x1(), main.floor(storey), area.z2());
            }
        }
    }

    /** Jedes Stück Dachüberstand hängt an einem Dach über einem Raum, sonst klebt es lose an einer Wand. */
    private void roofed() {
        BitSet seen = new BitSet();
        for (int[] at : solid) {
            if (!isOverhang(at[0], at[1], at[2]) || seen.get(cell(at[0], at[1], at[2]))) {
                continue;
            }
            boolean joined = false;
            ArrayDeque<int[]> open = new ArrayDeque<>(List.of(at));
            seen.set(cell(at[0], at[1], at[2]));
            while (!open.isEmpty()) {
                int[] from = open.poll();
                for (int i = 0; i < 25; i++) {
                    Side side = Side.values()[i % 4];
                    int x = i >= 20 ? from[0] : from[0] + side.dx;
                    int z = i >= 20 ? from[2] : from[2] + side.dz;
                    int y = from[1] + i % 20 / 4 - 2 + (i >= 20 ? i - 20 : 0);
                    if (!grid.contains(x, y, z) || grid.isFree(x, y, z)
                        || grid.phaseAt(cell(x, y, z)) != Phase.DACH && !grid.get(x, y, z).startsWith("snow")) {
                        continue;
                    }
                    if (!isOverhang(x, y, z)) {
                        joined |= grid.ownerAt(cell(x, y, z)) == grid.ownerAt(cell(from[0], from[1], from[2]));
                    } else if (!seen.get(cell(x, y, z))) {
                        seen.set(cell(x, y, z));
                        open.add(new int[] {x, y, z});
                    }
                }
            }
            if (!joined) {
                fault("Loses Dachstück", at[0], at[1], at[2]);
            }
        }
    }

    private boolean isOverhang(int x, int y, int z) {
        return !grid.isFree(x, y, z) && grid.phaseAt(cell(x, y, z)) == Phase.DACH
            && house.layout.bodies.stream().noneMatch(body -> body.roofed().contains(x, z));
    }

    /** Auch auf Balkonen, Stegen und flachen Dachstücken entstehen Monster, wenn gar kein Licht hinkommt. */
    private void litOutside(Light light) {
        for (int[] at : solid) {
            if (Spots.isDark(grid, light, site, at[0], at[1], at[2])) {
                fault("Draußen dunkel", at[0], at[1], at[2]);
            }
        }
    }
}
