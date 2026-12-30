package io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Parts;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Plan;
import java.util.Random;

/** Riesiger Weihnachtsbaum mit Geschenken, Rundweg und Laternen. */
public final class GiantTree {

    private GiantTree() {
    }

    public static void build(Plan plan, Random random) {
        plan.disc(0, 0, 0, 13.4, "snow_block").disc(0, 0, 0, 12.4, "polished_andesite").disc(0, 0, 0, 10.4, "snow_block");
        Parts.tree(plan, 0, 1, 0, 28 + random.nextInt(5), 8.6, random);
        plan.loot(0, 1, 5, "south").loot(5, 1, 0, "east");
        Parts.scatterGifts(plan, 1, 3, 8, 16, 2, random);
        for (int i = 0; i < 8; i++) {
            double angle = Math.toRadians(i * 45 + 22.5);
            Parts.lamp(plan, (int) Math.round(Math.cos(angle) * 13), 1, (int) Math.round(Math.sin(angle) * 13));
        }
        // Bänke mit Blick auf den Baum
        plan.box(-1, 1, 12, 1, 1, 12, "spruce_stairs[facing=south]").box(-1, 1, -12, 1, 1, -12, "spruce_stairs[facing=north]");
        plan.box(12, 1, -1, 12, 1, 1, "spruce_stairs[facing=east]").box(-12, 1, -1, -12, 1, 1, "spruce_stairs[facing=west]");
    }
}
