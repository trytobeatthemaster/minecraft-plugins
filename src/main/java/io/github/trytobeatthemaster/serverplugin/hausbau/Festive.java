package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.hausbau.Body.Kind;
import java.util.List;

/** Weihnachtsschmuck: Girlande, Kerzen auf den Fensterbrettern, ein Baum im Garten, Geschenke neben der Tür. */
final class Festive {

    private static final String LEAVES = "spruce_leaves[persistent=true]";
    private static final List<String> GIFTS = List.of("red_wool/white_carpet", "green_wool/red_carpet", "white_wool/red_carpet",
        "yellow_wool/green_carpet", "light_blue_wool/white_carpet");

    private final Commission order;
    private final Site site;
    private final Look look;
    private final Dice dice;
    private final Grid grid;
    private final Layout layout;

    Festive(Commission order, Site site, Look look, Dice dice, Grid grid, Layout layout) {
        this.order = order;
        this.site = site;
        this.look = look;
        this.dice = dice.of("weihnacht");
        this.grid = grid;
        this.layout = layout;
    }

    void build() {
        grid.work(Phase.WEIHNACHT, 0);
        boolean tree = tree();
        boolean garland = (!tree || dice.of("girlande").chance(0.45 + 0.1 * order.wealth())) && garland();
        // Ohne Baum und Girlande sollen es wenigstens viele Kerzen und Geschenke sein
        boolean bare = !tree && !garland;
        candles(bare ? 1 : 0.45);
        gifts(bare ? 1 : 0.3 + 0.1 * order.wealth());
    }

    private boolean isFree(int x, int y, int z) {
        return site.owns(x, z) && grid.isFree(x, y, z) && site.height(x, z) < y;
    }

    /** Tannengrün vor der Balkenlage über dem Erdgeschoss, dazwischen Balkenköpfe mit Laternen. */
    private boolean garland() {
        Body main = layout.main();
        if (main.storeys() < 2 || layout.exits.stream().anyMatch(exit -> exit.storey() > 0 && exit.side() == Side.SOUTH)) {
            return false;
        }
        Area area = main.area(1);
        int y = main.floor(1);
        int z = area.z2() + 1;
        int middle = (area.x1() + area.x2()) / 2;
        for (int x = area.x1(); x <= area.x2(); x++) {
            if (!isFree(x, y, z) || Blocks.isFull(grid.get(x, y, z + 1))) {
                continue;
            }
            if (Math.floorMod(x - middle, 4) == 2 && isFree(x, y - 1, z)) {
                grid.put(x, y, z, look.beam(Side.EAST));
                grid.put(x, y - 1, z, "lantern[hanging=true]");
            } else {
                grid.put(x, y, z, LEAVES);
            }
        }
        return true;
    }

    /** Auf Brettern und Simsen vor den Fenstern. */
    private void candles(double share) {
        for (int cell = 0; cell < grid.length(); cell++) {
            String block = grid.at(cell);
            if (block == null || !Blocks.name(block).endsWith("_pane")) {
                continue;
            }
            int x = grid.x(cell);
            int y = grid.y(cell);
            int z = grid.z(cell);
            for (Side side : Side.values()) {
                int outX = x + side.dx;
                int outZ = z + side.dz;
                String sill = grid.get(outX, y - 1, outZ);
                boolean ledge = Blocks.name(sill).endsWith("_trapdoor") && Blocks.has(sill, "half=top") && Blocks.has(sill, "open=false")
                    || Blocks.isSlab(sill) && Blocks.has(sill, "type=top");
                if (ledge && isFree(outX, y, outZ) && dice.of("kerze", outX, y, outZ).chance(share)) {
                    grid.put(outX, y, outZ, dice.of("farbe", outX, y, outZ).pick(List.of("white", "white", "red"))
                        + "_candle[candles=" + (1 + dice.of("zahl", outX, y, outZ).next(3)) + ",lit=true]");
                }
            }
        }
    }

    private void gifts(double share) {
        Body main = layout.main();
        int left = main.ground().x1() + layout.door;
        int right = left + (layout.wideDoor ? 1 : 0);
        int z = main.ground().z2() + 1;
        Dice pick = dice.of("geschenke");
        for (int x : new int[] {left - 2, right + 2, left - 3, right + 3}) {
            int y = layout.has(Kind.VERANDA) ? main.floor() + 1 : site.walkway(x, z) + 1;
            boolean ground = layout.has(Kind.VERANDA) ? Blocks.isFlatOnTop(grid.get(x, y - 1, z)) : !site.water(x, z);
            if (main.ground().contains(x, z - 1) && ground && isFree(x, y, z) && isFree(x, y + 1, z) && pick.chance(share)) {
                String[] gift = pick.pick(GIFTS).split("/");
                grid.put(x, y, z, gift[0]);
                grid.put(x, y + 1, z, gift[1]);
            }
        }
    }

    /** Vor dem Haus, sonst daneben, wo fünf mal fünf Blöcke ebener Boden frei sind. */
    private boolean tree() {
        int door = layout.main().ground().x1() + layout.door;
        int[] best = null;
        double bestScore = -1e9;
        // Hinter dem Haus sieht ihn keiner, dort steht nur manchmal einer
        boolean anywhere = dice.of("baum").chance(0.25);
        for (int z = anywhere ? -site.extent() + 2 : layout.main().ground().z1(); z <= site.extent() - 2; z++) {
            for (int x = -site.extent() + 2; x <= site.extent() - 2; x++) {
                if (z > layout.main().ground().z2() && Math.abs(x - door) < 4 || !hasRoom(x, z)) {
                    continue;
                }
                double score = Math.min(z, layout.front() + 3) * 1.5 - Math.abs(x - door) * 0.5;
                if (score > bestScore) {
                    bestScore = score;
                    best = new int[] {x, site.height(x, z) + 1, z};
                }
            }
        }
        if (best == null) {
            return false;
        }
        int x = best[0];
        int y = best[1];
        int z = best[2];
        for (int layer = 1; layer <= 4; layer++) {
            int reach = layer < 3 ? 2 : 1;
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    int far = Math.abs(dx) + Math.abs(dz);
                    if (far == 0 || far > List.of(3, 2, 2, 1).get(layer - 1)) {
                        continue;
                    }
                    double ball = dice.of("kugel", dx, layer, dz).next();
                    grid.put(x + dx, y + layer, z + dz, ball < 0.2 ? (ball < 0.14 ? "red" : "yellow") + "_poplar_leaves[persistent=true]" : LEAVES);
                }
            }
        }
        for (int layer = 0; layer <= 5; layer++) {
            grid.put(x, y + layer, z, layer == 5 ? "lantern" : "spruce_log[axis=y]");
        }
        return true;
    }

    private boolean hasRoom(int x, int z) {
        for (int dz = -2; dz <= 2; dz++) {
            for (int dx = -2; dx <= 2; dx++) {
                int ground = site.height(x, z);
                if (!site.owns(x + dx, z + dz) || site.water(x + dx, z + dz) || site.height(x + dx, z + dz) != ground) {
                    return false;
                }
                for (int y = ground; y <= ground + 6; y++) {
                    if (!grid.isFree(x + dx, y, z + dz)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
