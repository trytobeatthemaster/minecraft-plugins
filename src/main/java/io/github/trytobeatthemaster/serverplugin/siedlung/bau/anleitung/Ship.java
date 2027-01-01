package io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung;

import io.github.trytobeatthemaster.serverplugin.hausbau.Phase;

/** Ein Schiff aus Blöcken, der Bug zeigt nach hinten. Es fährt nie, es liegt am Steg oder auf der Helling. */
final class Ship {

    /** Spanten zeigen, so weit ist der Rumpf */
    static final int KEEL = 1;
    static final int RIBS = 2;
    static final int PLANKED = 3;
    static final int READY = 4;

    private final Sheet sheet;
    private final Palette look;
    private final int x;
    private final int bow;
    private final int length;
    private final int half;
    private final int y;

    /**
     * @param x      Mitte
     * @param bow    vorderste Reihe, davor ragen noch zwei Blöcke Bugspriet hinaus
     * @param half   so viele Blöcke auf jeder Seite der Mitte
     * @param y      Höhe des Decks
     */
    Ship(Sheet sheet, int x, int bow, int length, int half, int y) {
        this.sheet = sheet;
        look = sheet.look;
        this.x = x;
        this.bow = bow;
        this.length = length;
        this.half = half;
        this.y = y;
    }

    /** Halbe Breite der Reihe i vom Bug aus. */
    private int reach(int i) {
        int fromBow = i == 0 ? 0 : i == 1 ? 1 : i <= 3 ? 2 : half;
        int fromStern = i >= length - 2 ? half - 1 : half;
        return Math.min(half, Math.min(fromBow, fromStern));
    }

    /** @param progress auf der Helling wächst es mit, im Wasser ist es {@link #READY} */
    void draw(int progress) {
        hull(progress);
        if (progress >= READY) {
            deck();
            castle();
            rig(length * 2 / 5, 12, half);
            if (length >= 20) {
                rig(length - 4, 9, half - 1);
            }
        }
    }

    private void hull(int progress) {
        sheet.part("Rumpf", Phase.ROHBAU);
        for (int i = 0; i < length; i++) {
            int z = bow + i;
            int wide = reach(i);
            boolean rib = i % 3 == 1;
            for (int dx = -wide; dx <= wide; dx++) {
                boolean side = Math.abs(dx) == wide;
                if (dx == 0) {
                    sheet.put(x, y - 1, z, look.beam("z"));
                } else if (!side && (progress >= RIBS || rib)) {
                    sheet.put(x + dx, y - 1, z, look.planks());
                }
                if (side && (progress >= PLANKED || progress == RIBS || rib || wide == 0)) {
                    sheet.put(x + dx, y, z, wide == 0 ? look.log("y") : rib && progress < PLANKED ? look.log("y") : look.accent() + "_planks");
                } else if (progress >= READY) {
                    sheet.put(x + dx, y, z, look.planks());
                }
                if (side && wide > 0 && progress >= PLANKED) {
                    sheet.put(x + dx, y + 1, z, look.planks());
                } else if (side && wide > 0 && rib && progress < PLANKED) {
                    sheet.put(x + dx, y + 1, z, look.fence());
                }
            }
            // Das Heck ist gerade abgeschnitten
            for (int dx = 1 - wide; i == length - 1 && progress >= PLANKED && dx < wide; dx++) {
                sheet.put(x + dx, y, z, look.accent() + "_planks");
                sheet.put(x + dx, y + 1, z, look.planks());
            }
        }
        for (int h = 1; h <= 3; h++) {
            sheet.put(x, y + h, bow, look.log("y"));
        }
    }

    private void deck() {
        sheet.part("Reling", Phase.AUSBAU);
        for (int i = 1; i < length - 6; i++) {
            int wide = reach(i);
            for (int side : new int[] {-1, 1}) {
                sheet.put(x + side * wide, y + 2, bow + i, i <= 3 ? look.planks() : look.roofSlab(false));
                if (i <= 3) {
                    sheet.put(x + side * wide, y + 3, bow + i, look.roofSlab(false));
                }
            }
        }
        sheet.part("Bugspriet", Phase.AUSBAU);
        for (int i = 1; i <= 2; i++) {
            sheet.put(x, y + 3, bow - i, look.beam("z"));
        }
        sheet.part("Ladung", Phase.EINRICHTUNG);
        int hatch = bow + length / 2;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                sheet.put(x + dx, y + 1, hatch + dz, look.accent() + "_trapdoor[facing=north,half=bottom,open=false]");
            }
        }
        sheet.put(x - half + 1, y + 1, bow + 5, "barrel[facing=up]");
        sheet.put(x - half + 1, y + 1, bow + 6, "barrel[facing=up]");
        sheet.put(x + half - 1, y + 1, bow + 5, look.cloth() + "_wool");
    }

    /** Die Kajüte achtern, auf ihrem Dach steht das Steuer. */
    private void castle() {
        int front = length - 6;
        sheet.part("Kajüte", Phase.AUSBAU);
        for (int i = front; i < length; i++) {
            int wide = reach(i);
            for (int dx = -wide; dx <= wide; dx++) {
                boolean wall = Math.abs(dx) == wide || i == front || i == length - 1;
                int z = bow + i;
                if (wall) {
                    boolean window = i == length - 1 ? dx != 0 && Math.abs(dx) < wide : i == front + 2 && Math.abs(dx) == wide;
                    sheet.putIfFree(x + dx, y + 1, z, look.planks());
                    sheet.put(x + dx, y + 2, z, window ? "glass_pane" : Math.abs(dx) == wide && (i == front || i == length - 1) ? look.beam("y")
                        : look.fill());
                }
                sheet.put(x + dx, y + 3, z, wall ? look.accent() + "_planks" : look.planks());
                if (Math.abs(dx) == wide || i == length - 1) {
                    sheet.put(x + dx, y + 4, z, look.fence());
                }
            }
        }
        int z = bow + front;
        sheet.put(x + 1, y + 1, z, look.accent() + "_door[facing=south,half=lower,hinge=left]");
        sheet.put(x + 1, y + 2, z, look.accent() + "_door[facing=south,half=upper,hinge=left]");
        for (int h = 1; h <= 3; h++) {
            sheet.put(x - 1, y + h, z - 1, "ladder[facing=north]");
            sheet.put(x - 1, y + h, z, h == 3 ? look.accent() + "_planks" : look.planks());
        }
        sheet.part("Licht", Phase.SCHMUCK);
        sheet.put(x, y + 5, bow + length - 1, "lantern");
        sheet.put(x, y + 2, bow + front + 2, "lantern[hanging=true]");
    }

    /** Mast mit Rah und aufgetuchtem Segel. */
    private void rig(int i, int high, int reach) {
        int z = bow + i;
        sheet.part("Mast", Phase.AUSBAU);
        for (int h = y + 1; h <= y + high; h++) {
            sheet.put(x, h, z, look.log("y"));
        }
        int yard = y + high - 2;
        for (int dx = -reach; dx <= reach; dx++) {
            if (dx != 0) {
                sheet.put(x + dx, yard, z - 1, look.beam("x"));
            }
        }
        sheet.put(x, yard, z - 1, look.beam("x"));
        sheet.put(x, y + high + 1, z, look.fence());
        sheet.part("Segel", Phase.DACH);
        for (int dx = -reach; dx <= reach; dx++) {
            sheet.put(x + dx, yard - 1, z - 1, Math.floorMod(dx, 2) == 0 ? "white_wool" : look.wool());
            if (Math.abs(dx) < reach) {
                sheet.put(x + dx, yard - 2, z - 1, Math.floorMod(dx, 2) == 0 ? "white_wool" : look.wool());
            }
        }
        sheet.part("Wimpel", Phase.SCHMUCK);
        sheet.put(x, y + high + 2, z, look.wool());
        sheet.put(x, y + high + 2, z + 1, look.wool());
    }

    /** Öffnet die Reling auf der rechten Seite und legt eine Planke bis dorthin. */
    void gangway(int to) {
        int z = bow + length / 2 - 2;
        sheet.part("Laufplanke", Phase.AUSBAU);
        sheet.clear(x + half, y + 1, z);
        sheet.clear(x + half, y + 2, z);
        for (int px = x + half + 1; px <= to; px++) {
            sheet.putIfFree(px, y, z, look.slab(true));
        }
    }
}
