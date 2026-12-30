package io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Parts;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Plan;
import java.util.Random;

/** Lebkuchenhaus mit Zuckerguss, Lollis und Zuckerstangenzaun. */
public final class GingerbreadHouse {

    private static final String[] CANDY = {
        "red_concrete", "lime_concrete", "yellow_concrete", "light_blue_concrete", "magenta_concrete", "orange_concrete"};

    private GingerbreadHouse() {
    }

    public static void build(Plan plan, Random random) {
        plan.box(-10, 0, -8, 10, 0, 10, "snow_block");
        for (int z = 5; z <= 10; z++) {
            plan.box(-1, 0, z, 1, 0, z, z % 2 == 0 ? "pink_concrete" : "white_concrete");
        }
        plan.box(-5, 0, -4, 5, 0, 4, "pink_terracotta");
        plan.walls(-5, 1, -4, 5, 5, 4, "packed_mud");
        for (int x : new int[] {-5, 5}) {
            for (int z : new int[] {-4, 4}) {
                for (int y = 1; y <= 5; y++) {
                    plan.put(x, y, z, y % 2 == 0 ? "white_concrete" : "red_concrete");
                }
            }
        }
        // Steiles Dach: je Reihe zwei hoch, Zuckerguss mit bunten Bonbons
        for (int i = 0; i <= 5; i++) {
            int z = 5 - i;
            int y = 5 + i * 2 - (i == 0 ? 0 : 1);
            for (int x = -6; x <= 6; x++) {
                boolean rim = Math.abs(x) == 6;
                for (int side : new int[] {-1, 1}) {
                    for (int up = 0; up < (i == 0 ? 1 : 2); up++) {
                        boolean candy = !rim && (x + i) % 3 == 0 && up == 1 && i < 5;
                        plan.put(x, y + up, side * z, rim ? "white_concrete"
                            : candy ? CANDY[random.nextInt(CANDY.length)] : "brown_concrete");
                    }
                }
            }
            if (i > 0 && z > 0) {
                for (int x : new int[] {-5, 5}) {
                    plan.box(x, y, -z + 1, x, y + 1, z - 1, "packed_mud");
                }
            }
        }
        plan.box(-6, 16, 0, 6, 16, 0, "snow_block");
        for (int x = -6; x <= 6; x += 3) {
            plan.put(x, 17, 0, CANDY[Math.floorMod(x, CANDY.length)]);
        }
        // Zuckergusskante unter der Traufe
        for (int x = -5; x <= 5; x++) {
            plan.put(x, 4, 5, x % 2 == 0 ? "quartz_slab[type=top]" : "air").put(x, 4, -5, x % 2 == 0 ? "quartz_slab[type=top]" : "air");
        }
        for (int x : new int[] {-3, 3}) {
            plan.box(x - 1, 1, 4, x + 1, 4, 4, "white_concrete").put(x, 2, 4, "yellow_stained_glass").put(x, 3, 4, "yellow_stained_glass");
        }
        for (int x : new int[] {-5, 5}) {
            plan.box(x, 7, -1, x, 9, 1, "white_concrete").put(x, 8, 0, "yellow_stained_glass");
            plan.box(x, 2, -1, x, 3, 1, "yellow_stained_glass");
        }
        plan.door(0, 1, 4, "cherry_door", "north").box(-1, 1, 4, -1, 3, 4, "red_concrete").box(1, 1, 4, 1, 3, 4, "red_concrete");
        plan.put(0, 3, 4, "red_concrete").put(0, 4, 4, "shroomlight");
        // Innen: Backstube und Tisch
        plan.box(-4, 1, -3, -2, 1, -3, "furnace[facing=south,lit=true]").put(-1, 1, -3, "water_cauldron[level=3]");
        plan.put(1, 1, -3, "smoker[facing=south]").put(2, 1, -3, "crafting_table");
        plan.box(-4, 1, 0, -3, 1, 1, "cherry_slab[type=top]").put(-4, 2, 0, "cake").put(-3, 2, 1, "pink_candle[candles=3,lit=true]");
        plan.loot(4, 1, -2, "west").box(3, 1, 1, 4, 1, 1, "hay_block").put(0, 6, 0, "lantern");
        plan.box(-4, 5, -3, 4, 5, 3, "cherry_planks");
        plan.put(0, 6, 0, "air").put(-2, 4, 0, "lantern[hanging=true]").put(2, 4, 0, "lantern[hanging=true]");
        plan.actor(Plan.Figure.ELF, 0, 1, -2, 0);
        // Zaun und Lollis
        for (int x = -10; x <= 10; x += 2) {
            if (Math.abs(x) > 1) {
                post(plan, x, 10);
            }
            post(plan, x, -8);
        }
        for (int z = -6; z <= 8; z += 2) {
            post(plan, -10, z);
            post(plan, 10, z);
        }
        lollipop(plan, -7, 7, "red_concrete", "white_concrete");
        lollipop(plan, 7, 7, "lime_concrete", "yellow_concrete");
        lollipop(plan, -8, -3, "light_blue_concrete", "pink_concrete");
        lollipop(plan, 8, -3, "magenta_concrete", "white_concrete");
    }

    private static void post(Plan plan, int x, int z) {
        plan.put(x, 1, z, "red_concrete").put(x, 2, z, "white_concrete");
    }

    /** Lutscher aus zwei Farben, die sich zur Spirale drehen. */
    private static void lollipop(Plan plan, int x, int z, String first, String second) {
        plan.box(x, 1, z, x, 4, z, "white_concrete");
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                double distance = Math.hypot(dx, dy);
                if (distance <= 2.3) {
                    double turn = Math.atan2(dy, dx) / Math.PI * 2 + distance * 0.8 + 8;
                    plan.put(x + dx, 6 + dy, z, (int) Math.floor(turn) % 2 == 0 ? first : second);
                }
            }
        }
    }
}
