package io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Parts;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Plan;
import java.util.Random;

/** Eisbahn mit Lichterketten, Baum und Schlittschuhverleih. */
public final class IceRink {

    private IceRink() {
    }

    public static void build(Plan plan, Random random) {
        for (int x = -18; x <= 18; x++) {
            for (int z = -13; z <= 17; z++) {
                double edge = Math.hypot(x / 16.0, z / 11.0);
                boolean plaza = z > 0 && Math.abs(x) <= 16;
                if (edge > 1.12 && !plaza) {
                    continue;
                }
                double fromCenter = Math.hypot(x, z);
                if (edge <= 1) {
                    boolean line = Math.abs(fromCenter - 6) < 0.5 || Math.abs(x) == 11 && Math.abs(z) < 8;
                    plan.put(x, 0, z, line ? "blue_ice" : "packed_ice");
                } else {
                    plan.put(x, 0, z, "snow_block");
                    boolean entrance = z > 0 && Math.abs(x) <= 2;
                    if (edge <= 1.12 && !entrance) {
                        plan.put(x, 1, z, (x + z) % 2 == 0 ? "white_concrete" : "red_concrete");
                    }
                }
            }
        }
        plan.disc(0, 0, 0, 3.4, "snow_block");
        Parts.tree(plan, 0, 1, 0, 11, 3.2, random);
        int[][] poles = {{-15, -6}, {-6, -11}, {6, -11}, {15, -6}, {15, 6}, {6, 11}, {-6, 11}, {-15, 6}};
        for (int i = 0; i < poles.length; i++) {
            int[] from = poles[i];
            int[] to = poles[(i + 1) % poles.length];
            plan.box(from[0], 1, from[1], from[0], 6, from[1], "spruce_fence").put(from[0], 7, from[1], "shroomlight");
            Parts.lights(plan, from[0], 7, from[1], to[0], 7, to[1], 1.5);
            Parts.lights(plan, from[0], 7, from[1], 0, 12, 0, 1.5);
        }
        // Verleih
        plan.box(8, 0, 13, 15, 0, 17, "spruce_planks").walls(8, 1, 13, 15, 3, 17, "spruce_planks");
        plan.box(9, 2, 13, 14, 3, 13, "air").box(9, 1, 13, 14, 1, 13, "barrel[facing=north]");
        plan.box(9, 1, 14, 14, 3, 16, "air").door(8, 1, 15, "spruce_door", "east");
        Parts.roof(plan, 8, 15, 4, 13, 17, "quartz_stairs", "snow_block", "spruce_planks");
        plan.put(10, 2, 13, "red_candle[candles=3,lit=true]").put(13, 2, 13, "cake").put(12, 3, 15, "lantern[hanging=true]");
        plan.box(12, 4, 15, 12, 4, 15, "spruce_planks").loot(14, 1, 16, "north").actor(Plan.Figure.ELF, 11, 1, 14, 180);
        plan.sign(12, 1, 16, 8, "Fundsachen:", "1 Krone", "12 Schals", "0 Handschuhe");
        // Feuer und Bänke
        plan.put(-10, 1, 15, "campfire[lit=true]").box(-13, 1, 14, -13, 1, 16, "spruce_stairs[facing=west]");
        plan.box(-7, 1, 14, -7, 1, 16, "spruce_stairs[facing=east]");
        Parts.snowman(plan, -4, 1, 15, "north");
    }
}
