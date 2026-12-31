package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.hausbau.Body.Kind;
import java.util.List;

/** Woran man von außen sieht, wozu ein Haus dient: Esse, Backofen, Markise, Holzlager, Wirtshausschild oder Glocke. */
final class Trade {

    private final Commission order;
    private final Site site;
    private final Look look;
    private final Dice dice;
    private final Grid grid;
    private final Layout layout;
    private final Roofing roofing;

    Trade(Commission order, Site site, Look look, Dice dice, Grid grid, Layout layout, Roofing roofing) {
        this.order = order;
        this.site = site;
        this.look = look;
        this.dice = dice.of("gewerbe");
        this.grid = grid;
        this.layout = layout;
        this.roofing = roofing;
    }

    void build() {
        grid.work(Phase.SCHMUCK, 0);
        for (Body body : layout.bodies) {
            if (body.kind() == Kind.SHED) {
                switch (order.purpose()) {
                    case SCHMIEDE -> forge(body);
                    case BAECKEREI -> oven(body);
                    default -> timber(body);
                }
            }
        }
        switch (order.purpose()) {
            case LADEN -> awning();
            case GASTHAUS -> tavern();
            case RATHAUS -> flags();
            case KAPELLE -> bell();
            default -> {
            }
        }
    }

    /** Stelle im Unterstand: along zählt entlang der Wand, out von ihr weg, beginnend mit 0 direkt davor. */
    private void put(Body shed, int along, int out, int up, String block) {
        Area area = shed.ground();
        Side side = shed.side();
        Side wall = side.opposite();
        int x = area.wallX(wall, along) + (out + 1) * side.dx;
        int z = area.wallZ(wall, along) + (out + 1) * side.dz;
        if (grid.isFree(x, shed.floor() + 1 + up, z)) {
            grid.put(x, shed.floor() + 1 + up, z, block.replace("{f}", side.key()).replace("{x}", side.wallAlongX() ? "x" : "z"));
        }
    }

    /** Offene Esse unter dem Dach, daneben Amboss aus Holz und Stein, Schleifstein und Kohlen. */
    private void forge(Body shed) {
        int length = shed.ground().length(shed.side());
        int fire = length / 2;
        for (int off : new int[] {-1, 1}) {
            put(shed, fire + off, 0, 0, look.chimney);
            put(shed, fire + off, 0, 1, look.chimney);
        }
        put(shed, fire, 0, 0, "blast_furnace[facing={f},lit=true]");
        put(shed, fire, 0, 1, "campfire[facing={f},lit=true,signal_fire=false]");
        put(shed, length - 2, 0, 0, "smithing_table");
        put(shed, 1, 0, 0, "barrel[facing=up]");
        put(shed, 1, 0, 1, look.wood + "_slab[type=bottom]");
        put(shed, fire, 2, 0, "grindstone[face=floor,facing={f}]");
        flue(shed, fire, look.chimney, look.chimneyTop + "_wall");
        lantern(shed, 1);
    }

    /** Gemauerter Backofen mit Holz für morgen und Mehlsäcken. */
    private void oven(Body shed) {
        int length = shed.ground().length(shed.side());
        int fire = length / 2;
        for (int off = -1; off <= 1; off++) {
            put(shed, fire + off, 0, 0, off == 0 ? "smoker[facing={f},lit=true]" : "bricks");
            put(shed, fire + off, 0, 1, "bricks");
        }
        put(shed, length - 2, 0, 0, look.wood + "_log[axis={x}]");
        put(shed, length - 2, 0, 1, look.wood + "_log[axis={x}]");
        put(shed, 1, 0, 0, look.wood + "_log[axis={x}]");
        put(shed, 1, 2, 0, "white_wool");
        put(shed, length - 2, 2, 0, "barrel[facing=up]");
        flue(shed, fire, "bricks", "brick_wall");
        lantern(shed, 1);
    }

    /** Der Rauch zieht durchs Vordach ab, sofern darüber nicht noch ein Dach kommt. */
    private void flue(Body shed, int along, String block, String top) {
        Area area = shed.ground();
        Side side = shed.side();
        int x = area.wallX(side.opposite(), along) + side.dx;
        int z = area.wallZ(side.opposite(), along) + side.dz;
        int roof = roofing.height(x, z);
        if (!roofing.rules(shed, x, z) || !grid.isFree(x, roof + 1, z) || !grid.isFree(x, roof + 2, z)) {
            return;
        }
        for (int y = shed.floor() + 3; y <= roof + 1; y++) {
            grid.put(x, y, z, block);
        }
        grid.put(x, roof + 2, z, top);
    }

    /** Gestapelte Stämme, Bretter und ein Sägebock. */
    private void timber(Body shed) {
        int length = shed.ground().length(shed.side());
        String log = look.wood + "_log[axis={x}]";
        for (int along = 1; along < length - 2; along++) {
            put(shed, along, 0, 0, log);
            put(shed, along, 0, 1, along < length - 3 ? log : look.wood + "_slab[type=bottom]");
        }
        put(shed, length - 2, 0, 0, "stonecutter[facing={f}]");
        put(shed, 1, 2, 0, "crafting_table");
        put(shed, 2, 2, 0, look.wood + "_slab[type=top]");
        lantern(shed, length - 2);
    }

    private void lantern(Body shed, int along) {
        // Am vorderen Balken
        put(shed, along, 2, 1, "lantern[hanging=true]");
    }

    // ----------------------------------------------------------------- An der Front

    /** Gestreifte Markise über dem Schaufenster, darunter Kisten mit Ware. */
    private void awning() {
        Body main = layout.main();
        Area area = main.ground();
        int base = main.floor();
        int z = area.z2() + 1;
        for (int x = area.x1(); x <= area.x2(); x++) {
            if (!isDisplay(x - 1) && !isDisplay(x) && !isDisplay(x + 1)) {
                continue;
            }
            front(x, base + 3, z, Math.floorMod(x, 2) == 0 ? look.cloth + "_wool" : "white_wool", false);
            if (!isDisplay(x) || !front(x, base + 1, z,
                dice.of("auslage", x).pick(List.of("barrel[facing=up]", "composter", "barrel[facing=up]", "hay_block[axis=y]", "pumpkin")), true)) {
                continue;
            }
            String ware = dice.of("ware", x).pick(List.of("potted_spruce_sapling", "", look.cloth + "_carpet", "lantern", "potted_red_tulip", ""));
            if (!ware.isEmpty() && Blocks.isFull(grid.get(x, base + 1, z))) {
                front(x, base + 2, z, ware, false);
            }
        }
    }

    /** Ist hier das Schaufenster, eine Scheibe über einer Brüstung aus Brettern neben der Tür? */
    private boolean isDisplay(int x) {
        Body main = layout.main();
        int wall = main.ground().z2();
        return Blocks.name(grid.get(x, main.floor() + 2, wall)).endsWith("_pane") && grid.get(x, main.floor() + 1, wall).endsWith("_planks")
            && Math.abs(x - main.ground().x1() - layout.door) > 1;
    }

    /** Setzt etwas vor die Straßenwand, wenn dort eigener Grund frei ist. filled: bis auf den Boden hinunter. */
    private boolean front(int x, int y, int z, String block, boolean filled) {
        int ground = site.walkway(x, z);
        if (!site.owns(x, z) || !grid.isFree(x, y, z) || y <= ground || filled && (layout.stilts || site.water(x, z) || y - ground > 3)) {
            return false;
        }
        grid.put(x, y, z, block);
        for (int below = ground + 1; filled && below < y; below++) {
            grid.putIfFree(x, below, z, look.wood + "_planks");
        }
        return true;
    }

    /** Schild an einem Balken neben der Tür, darunter Bänke und ein Fass als Tisch. */
    private void tavern() {
        Body main = layout.main();
        Area area = main.ground();
        int door = area.x1() + layout.door;
        int last = door + (layout.wideDoor ? 1 : 0);
        int z = area.z2() + 1;
        int y = main.floor() + 4 + (main.jetty() ? -1 : 0);
        boolean signed = false;
        for (int x : new int[] {last + 2, door - 2, last + 3, door - 3}) {
            if (x > area.x1() && x < area.x2() && site.owns(x, z + 1) && grid.isFree(x, y, z) && grid.isFree(x, y, z + 1) && grid.isFree(x, y - 1, z + 1)
                && grid.isFree(x, y - 1, z) && y < roofing.height(x, z) && y < roofing.height(x, z + 1)) {
                grid.put(x, y, z, look.beam(Side.EAST));
                grid.put(x, y, z + 1, look.beam(Side.EAST));
                grid.put(x, y - 1, z + 1, look.accent + "_trapdoor[facing=east,half=top,open=true]");
                grid.put(x, y - 1, z, "lantern[hanging=true]");
                signed = true;
                break;
            }
        }
        Area spot = signed ? null : new Yard(site, grid, layout).find(2, 1, dice.of("schild"), 1);
        if (spot != null) {
            // Vor der Wand ist kein Platz, dann steht es an einem Pfosten
            int ground = site.height(spot.x1(), z = spot.z1());
            int x = spot.x1();
            for (int up = 1; up <= 3; up++) {
                grid.put(x, ground + up, z, look.post());
            }
            grid.put(x + 1, ground + 3, z, look.beam(Side.SOUTH));
            grid.put(x + 1, ground + 2, z, look.accent + "_trapdoor[facing=south,half=top,open=true]");
            grid.put(x, ground + 4, z, "lantern");
            z = area.z2() + 1;
        }
        int floor = layout.has(Kind.VERANDA) ? main.floor() : site.walkway(door, z);
        for (int side : new int[] {-1, 1}) {
            for (int i = 0; i < 3; i++) {
                int x = (side < 0 ? door - 3 : last + 3) + side * i;
                boolean ground = layout.has(Kind.VERANDA) ? Blocks.isFlatOnTop(grid.get(x, floor, z)) : !site.water(x, z) && site.height(x, z) == floor;
                if (x > area.x1() && x < area.x2() && site.owns(x, z) && ground && grid.isFree(x, floor + 1, z)) {
                    grid.put(x, floor + 1, z, i == 1 ? "barrel[facing=up]" : look.stairs(look.wood, Side.NORTH));
                }
            }
        }
    }

    private void flags() {
        Body main = layout.main();
        Area area = main.ground();
        int door = area.x1() + layout.door;
        int last = door + (layout.wideDoor ? 1 : 0);
        for (int x : new int[] {door - 2, last + 2}) {
            int y = main.floor() + 3;
            if (x > area.x1() && x < area.x2() && Blocks.isFull(grid.get(x, y, area.z2()))) {
                front(x, y, area.z2() + 1, look.cloth + "_wall_banner[facing=south]", false);
            }
        }
    }

    // ------------------------------------------------------------------- Am Haus

    /** Dachreiter mit Glocke auf dem First, sonst eine Glocke an der Wand über der Tür. */
    private void bell() {
        Body main = layout.main();
        Area area = main.roofed();
        boolean alongX = main.alongX();
        if (main.span() % 2 == 1 && main.form() == Body.Form.GABLED) {
            int first = alongX ? area.x1() : area.z1();
            int last = alongX ? area.x2() : area.z2();
            int across = alongX ? (area.z1() + area.z2()) / 2 : (area.x1() + area.x2()) / 2;
            // Möglichst nah an der Straße, sonst dort, wo kein anderes Dach im Weg ist
            for (int at = alongX ? (first + last) / 2 : last - 2; at >= first + 2; at--) {
                int x = alongX ? at : across;
                int z = alongX ? across : at;
                if (fitsTurret(main, x, z)) {
                    turret(x, roofing.height(x, z), z);
                    return;
                }
            }
        }
        int x = area.x1() + layout.door;
        int y = main.floor() + 5;
        if (Blocks.isFull(grid.get(x, y, area.z2())) && Blocks.isFull(grid.get(x, y + 1, area.z2()))
            && front(x, y, area.z2() + 1, "bell[attachment=single_wall,facing=north]", false)) {
            return;
        }
        Area spot = new Yard(site, grid, layout).find(3, 1, dice.of("glocke"), 0.5);
        if (spot != null) {
            // Glockenstuhl neben dem Weg
            int ground = site.height(spot.x1(), spot.z1());
            for (int up = 1; up <= 3; up++) {
                grid.put(spot.x1(), ground + up, spot.z1(), look.post());
                grid.put(spot.x2(), ground + up, spot.z1(), look.post());
            }
            for (int along = spot.x1(); along <= spot.x2(); along++) {
                grid.put(along, ground + 4, spot.z1(), look.slab(look.verge, false));
            }
            grid.put(spot.x1() + 1, ground + 3, spot.z1(), look.beam(Side.SOUTH));
            grid.put(spot.x1() + 1, ground + 2, spot.z1(), "bell[attachment=ceiling,facing=east]");
        }
    }

    private boolean fitsTurret(Body main, int x, int z) {
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                if (!main.roofed().grow(1).contains(x + dx, z + dz) || !roofing.rules(main, x + dx, z + dz)
                    || Math.abs(x + dx - layout.chimney.x()) + Math.abs(z + dz - layout.chimney.z()) == 0) {
                    return false;
                }
            }
        }
        return Blocks.name(grid.get(x, roofing.height(x, z), z)).matches("snow|.*_slab");
    }

    /** Vier Pfosten auf dem First, darüber ein kleines Zeltdach, darin die Glocke. */
    private void turret(int x, int ridge, int z) {
        grid.work(Phase.DACH, 0);
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                int away = Math.abs(dx) + Math.abs(dz);
                int from = roofing.height(x + dx, z + dz);
                for (int y = Math.min(from, ridge); y <= ridge + 3; y++) {
                    if (away == 2) {
                        grid.put(x + dx, y, z + dz, look.post());
                    } else if (y <= ridge) {
                        grid.put(x + dx, y, z + dz, look.tiles());
                    }
                }
                Side in = dz < 0 ? Side.SOUTH : dz > 0 ? Side.NORTH : dx < 0 ? Side.EAST : Side.WEST;
                grid.put(x + dx, ridge + 4, z + dz, away == 0 ? look.tiles() : look.stairs(look.verge, in));
            }
        }
        grid.put(x, ridge + 5, z, look.tiles());
        grid.put(x, ridge + 6, z, look.wood + "_fence");
        grid.put(x, ridge + 7, z, look.wood + "_fence");
        for (int dx = -1; dx <= 1; dx += 2) {
            grid.put(x + dx, ridge + 3, z, look.beam(Side.SOUTH));
            grid.put(x, ridge + 3, z + dx, look.beam(Side.SOUTH));
        }
        grid.put(x, ridge + 3, z, look.beam(Side.SOUTH));
        grid.work(Phase.AUSBAU, 0);
        grid.put(x, ridge + 2, z, "bell[attachment=ceiling,facing=north]");
    }
}
