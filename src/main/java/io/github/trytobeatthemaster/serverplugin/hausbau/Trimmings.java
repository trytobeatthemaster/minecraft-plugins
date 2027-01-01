package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.hausbau.Body.Kind;
import java.util.ArrayList;
import java.util.List;

/** Was ein Haus bewohnt aussehen lässt: Weg, Holzstapel, Bänke, Trockengestell, Ladebalken, Turmspitze, Laternen. */
final class Trimmings {

    private final Commission order;
    private final Site site;
    private final Look look;
    private final Dice dice;
    private final Grid grid;
    private final Layout layout;
    private final Roofing roofing;

    Trimmings(Commission order, Site site, Look look, Dice dice, Grid grid, Layout layout, Roofing roofing) {
        this.order = order;
        this.site = site;
        this.look = look;
        this.dice = dice;
        this.grid = grid;
        this.layout = layout;
        this.roofing = roofing;
    }

    void build() {
        grid.work(Phase.SCHMUCK, 0);
        for (Body body : layout.bodies) {
            if (body.kind() == Kind.TOWER) {
                finial(body);
            } else if (body.kind() == Kind.MAIN || body.kind() == Kind.WING) {
                ridgeEnds(body);
            }
        }
        boolean harbour = order.purpose() == Purpose.LAGER || order.purpose() == Purpose.HAFENHAUS;
        if (harbour || order.style() == Style.KANALHAFEN && dice.of("ladebalken").chance(0.6)) {
            hoist(harbour);
        }
        path();
        gardenPath();
        boolean fisher = harbour || order.purpose() == Purpose.WOHNHAUS || order.purpose() == Purpose.TURMHAUS;
        if (fisher && dice.of("gestell").chance(order.style().habit.racks)) {
            rack();
        }
        surroundings();
    }

    private void finial(Body tower) {
        int x = tower.ground().x1() + 2;
        int z = tower.ground().z1() + 2;
        int y = roofing.height(tower, x, z);
        grid.put(x, y, z, look.tiles());
        grid.put(x, y + 1, z, look.wood + "_fence");
        grid.put(x, y + 2, z, order.wealth() > 3 ? "lightning_rod[facing=up]" : look.wood + "_fence");
    }

    /** Steht in der Nähe schon ein Zapfen? Bei fast gleich hohen Dächern sähe das nach einem Versehen aus. */
    private boolean isCrowded(int x, int y, int z) {
        for (int i = 0; i < 125; i++) {
            String block = grid.get(x + i % 5 - 2, y + i / 25 - 1, z + i / 5 % 5 - 2);
            if (Blocks.name(block).equals(look.wood + "_fence")) {
                return true;
            }
        }
        return false;
    }

    /** Zapfen auf den Enden des Firsts, darunter eine Laterne. */
    private void ridgeEnds(Body body) {
        if (body.span() % 2 == 0 || body.form() != Body.Form.GABLED) {
            return;
        }
        for (Side side : Side.values()) {
            if (!body.isGable(side)) {
                continue;
            }
            Area area = body.roofed();
            int u = area.length(side) / 2;
            int x = area.wallX(side, u) + side.dx;
            int z = area.wallZ(side, u) + side.dz;
            int y = roofing.height(body, x, z);
            if (!site.owns(x, z) || !roofing.rules(body, x, z) || area.contains(x, z) || !Blocks.isSlab(grid.get(x, y, z))
                || Math.abs(x - layout.chimney.x()) + Math.abs(z - layout.chimney.z()) < 2 || isCrowded(x, y, z)) {
                continue;
            }
            grid.put(x, y, z, look.beam(side.turn(1)));
            grid.put(x, y + 1, z, look.wood + "_fence");
            if (Blocks.isFull(grid.get(x, y - 1, z)) && (side == Side.SOUTH || dice.of("giebellaterne", body.id(), side.ordinal()).chance(0.4))) {
                grid.putIfFree(x, y - 2, z, "lantern[hanging=true]");
            }
        }
    }

    /** Ladebalken mit Seil am Giebel zur Straße. */
    private void hoist(boolean loaded) {
        Body main = layout.main();
        Area area = main.roofed();
        if (main.alongX()) {
            return;
        }
        int x = area.x1() + area.width() / 2;
        int z = area.z2() + 1;
        int y = main.top() + 2;
        boolean far = site.owns(x, z + 1) && grid.isFree(x, y, z + 1) && y < roofing.height(x, z + 1);
        if (site.owns(x, z) && grid.isFree(x, y, z) && y < roofing.height(x, z)) {
            int end = far ? z + 1 : z;
            for (int at = z; at <= end; at++) {
                grid.put(x, y, at, look.beam(Side.EAST));
            }
            for (int i = 1; i <= 4 && grid.isFree(x, y - i, end); i++) {
                grid.put(x, y - i, end, i == 4 ? loaded ? "barrel[facing=up]" : look.wood + "_trapdoor[facing=south,half=top,open=false]" : "iron_chain[axis=y]");
            }
        }
    }

    /** Vom Fuß der Stufen bis an die Straße. */
    private void path() {
        int left = layout.main().ground().x1() + layout.door;
        for (int x = left; x <= left + (layout.wideDoor ? 1 : 0); x++) {
            // Hinter einer Lücke im Grundstück hinge ein Steg lose im Wasser
            for (int z = layout.main().ground().z2() + 1; site.owns(x, z); z++) {
                int y = site.walkway(x, z);
                if (site.water(x, z) && grid.isFree(x, y, z) && grid.isFree(x, y + 1, z)) {
                    jetty(x, z, x == left);
                }
                if (!site.water(x, z) && grid.isFree(x, y + 1, z) && grid.isFree(x, y, z)) {
                    grid.put(x, y, z, dice.of("weg", x, z).pick(look.path));
                }
            }
        }
    }

    /** Zum Garten, auf dem Bauland. Den Rest legt der {@link Gardener}. */
    private void gardenPath() {
        Area way = layout.way;
        for (int z = way == null ? 0 : way.z1(); way != null && z <= way.z2(); z++) {
            for (int x = way.x1(); x <= way.x2(); x++) {
                int y = site.height(x, z);
                if (site.owns(x, z) && grid.isFree(x, y + 1, z) && grid.isFree(x, y, z)) {
                    grid.put(x, y, z, dice.of("weg", x, z).pick(look.path));
                }
            }
        }
    }

    /** Führt der Weg über Wasser, liegt er auf Pfählen. Neben der Tür ist er mindestens zwei Blöcke breit. */
    private void jetty(int x, int z, boolean first) {
        grid.put(x, 0, z, look.boards);
        int beside = x + 1;
        if (first && !layout.wideDoor && site.water(beside, z) && site.owns(beside, z) && grid.isFree(beside, 0, z) && grid.isFree(beside, 1, z)) {
            grid.put(beside, 0, z, look.boards);
        }
        if (first && z % 3 == 0) {
            for (int y = Math.max(Grid.BOTTOM, site.height(x, z)); y < 0; y++) {
                grid.putIfFree(x, y, z, look.post());
            }
        }
    }

    /** Ein Balken auf zwei Pfosten neben oder hinter dem Haus, daran trocknet der Fang. */
    private void rack() {
        Area spot = new Yard(site, grid, layout).find(5, 3, dice.of("platz fürs gestell"), 0);
        if (spot == null) {
            return;
        }
        grid.work(Phase.SCHMUCK, 0);
        int z = spot.z1() + 1;
        int ground = site.height(spot.x1(), z);
        for (int i = 0; i <= 4; i++) {
            int x = spot.x1() + i;
            if (i % 4 == 0) {
                grid.put(x, ground + 1, z, look.wood + "_fence");
                grid.put(x, ground + 2, z, look.wood + "_fence");
            } else {
                grid.put(x, ground + 2, z, "pointed_dripstone[thickness=tip,vertical_direction=down]");
            }
            grid.put(x, ground + 3, z, look.beam(Side.SOUTH));
        }
    }

    /** Hängt oder stellt Laternen dorthin, wo draußen am Haus noch gar kein Licht ist. */
    void lamps() {
        Light light = new Light(grid);
        for (int cell = 0; cell < grid.length(); cell++) {
            int x = grid.x(cell);
            int y = grid.y(cell);
            int z = grid.z(cell);
            if (grid.at(cell) != null && Spots.isDark(grid, light, site, x, y, z)) {
                grid.work(Phase.SCHMUCK, 0);
                grid.put(x, y + 1, z, "lantern");
                light.add(x, y + 1, z, 15);
            }
        }
    }

    private void surroundings() {
        List<int[]> spots = new ArrayList<>();
        int door = layout.main().ground().x1() + layout.door;
        for (Body body : layout.bodies) {
            if (!body.hasRooms()) {
                continue;
            }
            for (Side side : Side.values()) {
                for (int u = 0; u < body.ground().length(side); u++) {
                    int x = body.ground().wallX(side, u) + side.dx;
                    int z = body.ground().wallZ(side, u) + side.dz;
                    int y = body.floor();
                    boolean entrance = z > layout.main().ground().z2() && x >= door - 1 && x <= door + (layout.wideDoor ? 2 : 1);
                    if (site.owns(x, z) && !site.water(x, z) && !entrance && site.height(x, z) == y - 1 && grid.isFree(x, y, z)
                        && isOutside(x, z) && !isAtExit(x, z) && (layout.way == null || !layout.way.contains(x, z))) {
                        spots.add(new int[] {x, y, z, side.ordinal(), body.id(), u});
                    }
                }
            }
        }
        double share = 0.10 + 0.03 * order.wealth() + 0.02 * order.stage();
        for (int[] spot : spots) {
            Side side = Side.values()[spot[3]];
            Dice pick = dice.of("davor", spot[4], spot[3], spot[5] / 2);
            if (!grid.isFree(spot[0], spot[1], spot[2]) || !pick.chance(share * 1.6)) {
                continue;
            }
            grid.put(spot[0], spot[1], spot[2], switch (pick.next(6)) {
                case 0, 1 -> (look.wood.equals("oak") ? "oak_log" : "spruce_log") + (side.wallAlongX() ? "[axis=x]" : "[axis=z]");
                case 2 -> "barrel[facing=up]";
                case 3 -> look.stairs(look.wood, side.opposite());
                default -> order.style().habit.bush;
            });
        }
    }

    private boolean isAtExit(int x, int z) {
        for (Layout.Exit exit : layout.exits) {
            Area area = layout.bodies.get(exit.body()).ground();
            if (Math.abs(area.wallX(exit.side(), exit.u()) - x) + Math.abs(area.wallZ(exit.side(), exit.u()) - z) < 4) {
                return true;
            }
        }
        return false;
    }

    private boolean isOutside(int x, int z) {
        return layout.bodies.stream().noneMatch(body -> body.ground().contains(x, z));
    }
}
