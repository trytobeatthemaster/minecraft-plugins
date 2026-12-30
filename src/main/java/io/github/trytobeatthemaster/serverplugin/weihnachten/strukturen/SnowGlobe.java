package io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Parts;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Plan;
import java.util.Random;

/** Begehbare Schneekugel mit kleinem Winterdorf darin. */
public final class SnowGlobe {

    private SnowGlobe() {
    }

    public static void build(Plan plan, Random random) {
        int center = 9;
        plan.disc(0, 0, 0, 10.4, "snow_block");
        plan.disc(0, 1, 0, 9.4, "dark_oak_planks").disc(0, 2, 0, 9.4, "gold_block").disc(0, 3, 0, 8.6, "dark_oak_planks");
        plan.ball(0, center, 0, 8.6, true, "glass");
        for (int y = center - 5; y < center + 9; y++) {
            double inside = Math.sqrt(Math.max(0, 7.6 * 7.6 - (y - center) * (y - center)));
            plan.disc(0, y, 0, inside, y <= 4 ? "snow_block" : "air");
        }
        // Treppe und Eingang nach Süden
        for (int step = 0; step < 4; step++) {
            plan.box(-1, 1, 12 - step, 1, 1 + step, 12 - step, "spruce_planks");
            plan.box(-1, 1 + step, 12 - step, 1, 1 + step, 12 - step, "spruce_stairs[facing=north]");
        }
        plan.box(-1, 5, 6, 1, 7, 9, "air").box(-1, 4, 6, 1, 4, 9, "spruce_planks");
        plan.walls(-2, 5, 8, 2, 8, 8, "gold_block").box(-1, 5, 8, 1, 7, 8, "air");
        // Häuschen, Baum und Laterne
        plan.walls(-5, 5, -4, -1, 7, 0, "spruce_planks").box(-4, 5, -3, -2, 7, -1, "air");
        plan.door(-3, 5, 0, "spruce_door", "north").put(-1, 6, -2, "yellow_stained_glass").put(-5, 6, -2, "yellow_stained_glass");
        Parts.roof(plan, -5, -1, 8, -4, 0, "quartz_stairs", "quartz_slab", "spruce_planks");
        plan.put(-3, 7, -2, "lantern[hanging=true]").box(-3, 8, -3, -3, 8, -1, "spruce_planks");
        plan.loot(-3, 5, -3, "south");
        Parts.tree(plan, 3, 5, -1, 8, 2.4, random);
        Parts.lamp(plan, -3, 5, 4);
        Parts.snowman(plan, 4, 5, 4, "south");
        for (int i = 0; i < 14; i++) {
            // Schwebende Flocken
            int x = random.nextInt(9) - 4;
            int y = 11 + random.nextInt(4);
            int z = random.nextInt(9) - 4;
            plan.putIfFree(x, y, z, "white_stained_glass_pane");
        }
    }
}
