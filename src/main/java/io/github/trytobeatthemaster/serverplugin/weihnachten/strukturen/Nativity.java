package io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Parts;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Plan;
import java.util.Random;

/** Krippe: Stall mit Tieren, Futterkrippe und Stern. */
public final class Nativity {

    private Nativity() {
    }

    public static void build(Plan plan, Random random) {
        plan.disc(0, 0, 0, 10.4, "snow_block").box(-5, 0, -4, 5, 0, 3, "coarse_dirt");
        for (int x : new int[] {-5, 0, 5}) {
            plan.box(x, 1, -4, x, 5, -4, "spruce_log");
        }
        for (int x : new int[] {-5, 5}) {
            plan.box(x, 1, 3, x, 5, 3, "spruce_log").box(x, 1, -3, x, 3, 2, "spruce_planks").box(x, 4, -3, x, 5, 2, "spruce_fence");
            plan.box(x, 5, -3, x, 5, 2, "spruce_planks");
        }
        plan.box(-4, 1, -4, -1, 5, -4, "spruce_planks").box(1, 1, -4, 4, 5, -4, "spruce_planks");
        plan.box(-4, 5, 3, 4, 5, 3, "spruce_log[axis=x]");
        Parts.roof(plan, -5, 5, 6, -4, 3, "spruce_stairs", "hay_block", "spruce_planks");
        // Krippe mit Stroh
        plan.box(-1, 1, -1, 1, 1, -1, "hay_block[axis=x]").put(0, 2, -1, "white_carpet").put(-1, 2, -1, "yellow_carpet").put(1, 2, -1, "yellow_carpet");
        plan.put(-4, 1, -3, "hay_block").put(-3, 1, -3, "hay_block").put(-4, 2, -3, "hay_block").put(4, 1, -3, "hay_block");
        plan.box(-2, 0, 0, 2, 0, 2, "hay_block");
        for (int x : new int[] {-3, 3}) {
            plan.put(x, 5, 0, "lantern[hanging=true]").box(x, 6, -3, x, 6, 2, "spruce_planks");
        }
        plan.loot(4, 1, 1, "west");
        plan.actor(Plan.Figure.DONKEY, -3, 1, -1, 270).actor(Plan.Figure.COW, 3, 1, -1, 90);
        plan.actor(Plan.Figure.SHEEP, -2, 1, 5, 180).actor(Plan.Figure.SHEEP, 3, 1, 6, 150);
        // Stern mit Schweif auf dem First
        Parts.star(plan, 0, 11, 0, 2);
        plan.put(3, 14, 0, "yellow_stained_glass").put(4, 15, 0, "yellow_stained_glass").put(5, 16, 0, "white_stained_glass");
        Parts.fir(plan, -8, 1, 2, 7);
        Parts.fir(plan, 8, 1, 1, 6);
        plan.put(-5, 1, 7, "campfire[lit=true]");
    }
}
