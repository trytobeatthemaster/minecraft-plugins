package io.github.trytobeatthemaster.serverplugin.hausbau;

/** Freie Stellen vor, neben und hinter dem Haus. */
final class Yard {

    private final Site site;
    private final Grid grid;
    private final Layout layout;

    Yard(Site site, Grid grid, Layout layout) {
        this.site = site;
        this.grid = grid;
        this.layout = layout;
    }

    /** Ein freies Rechteck, near größer als 0 zieht es zur Haustür. Null, wenn keins da ist. */
    Area find(int width, int depth, Dice pick, double near) {
        Area best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        int door = layout.main().ground().x1() + layout.door;
        for (int z = -site.extent(); z + depth - 1 <= site.extent(); z++) {
            for (int x = -site.extent(); x + width - 1 <= site.extent(); x++) {
                Area area = new Area(x, z, x + width - 1, z + depth - 1);
                double score = pick.next() - near * (Math.abs(x + (width - 1) / 2 - door) + Math.abs(z - layout.front()));
                if (score > bestScore && isFree(area)) {
                    bestScore = score;
                    best = area;
                }
            }
        }
        return best;
    }

    /** Ebener eigener Boden abseits der Wege, auf dem nichts steht und über den auch später nichts gebaut wird. */
    boolean isFree(Area area) {
        if (!site.owns(area) || layout.way != null && layout.way.touches(area) || layout.future.stream().anyMatch(body -> body.ground().grow(1).touches(area))
            || layout.exits.stream().anyMatch(exit -> exit.deck() != null && exit.deck().grow(1).touches(area) || isAtDoor(exit, area))) {
            return false;
        }
        int door = layout.main().ground().x1() + layout.door;
        if (area.z2() > layout.front() && area.x1() <= door + (layout.wideDoor ? 2 : 1) && area.x2() >= door - 1) {
            return false;
        }
        int ground = site.height(area.x1(), area.z1());
        for (int z = area.z1(); z <= area.z2(); z++) {
            for (int x = area.x1(); x <= area.x2(); x++) {
                for (int y = ground + 1; y <= ground + 4; y++) {
                    if (site.water(x, z) || site.height(x, z) != ground || !grid.isFree(x, y, z)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** Ein Streifen von drei Blöcken vor jeder Nebentür bleibt frei. */
    private boolean isAtDoor(Layout.Exit exit, Area area) {
        Area house = layout.bodies.get(exit.body()).ground();
        int x = house.wallX(exit.side(), exit.u());
        int z = house.wallZ(exit.side(), exit.u());
        for (int i = 1; i <= 4; i++) {
            if (area.grow(1).contains(x + i * exit.side().dx, z + i * exit.side().dz)) {
                return true;
            }
        }
        return false;
    }
}
