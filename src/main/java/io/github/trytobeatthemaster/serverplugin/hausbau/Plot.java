package io.github.trytobeatthemaster.serverplugin.hausbau;

/**
 * Der Garten eines Hauses auf dem Gelände. Gerechnet wird mit der Straße im Süden.
 *
 * @param whole das ganze Grundstück
 * @param strip der Streifen, der Garten wird
 * @param side  auf dieser Seite des Hauses liegt er
 */
record Plot(Site whole, Area strip, Side side) {

    /** Mit weniger trockenem Boden lohnt es sich nicht, auch nicht, wenn er aus lauter Inseln besteht. */
    private static final int LEAST = 12;

    /** Null, wenn kein Garten bestellt ist oder dort zu viel Wasser ist. */
    static Plot of(Garden garden, Site site) {
        if (garden.isNone()) {
            return null;
        }
        int reach = site.extent();
        int x1 = reach;
        int x2 = -reach;
        int z1 = reach;
        for (int z = -reach; z <= reach; z++) {
            for (int x = -reach; x <= reach; x++) {
                if (site.owns(x, z)) {
                    x1 = Math.min(x1, x);
                    x2 = Math.max(x2, x);
                    z1 = Math.min(z1, z);
                }
            }
        }
        Plot plot = switch (garden.place()) {
            case LEFT -> new Plot(site, new Area(x1, -reach, x1 + garden.depth() - 1, reach), Side.WEST);
            case RIGHT -> new Plot(site, new Area(x2 - garden.depth() + 1, -reach, x2, reach), Side.EAST);
            default -> new Plot(site, new Area(-reach, z1, reach, z1 + garden.depth() - 1), Side.NORTH);
        };
        int dry = 0;
        int wet = 0;
        for (int z = plot.strip.z1(); z <= plot.strip.z2(); z++) {
            for (int x = plot.strip.x1(); x <= plot.strip.x2(); x++) {
                dry += plot.holds(x, z) ? 1 : 0;
                wet += plot.strip.contains(x, z) && site.water(x, z) ? 1 : 0;
            }
        }
        return dry < LEAST || 2 * wet > dry ? null : plot;
    }

    /** Trockener Boden im Garten? */
    boolean holds(int x, int z) {
        return strip.contains(x, z) && whole.owns(x, z) && !whole.water(x, z);
    }

    /** Was für das Haus übrig bleibt. */
    Site rest() {
        return whole.only(pos -> !strip.contains(pos.x(), pos.z()));
    }
}
