package io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Parts;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Plan;
import java.util.Random;

/** Schlitten mit Geschenkesack und sieben Rentieren auf einer Eisbahn. */
public final class ReindeerSleigh {

    private ReindeerSleigh() {
    }

    public static void build(Plan plan, Random random) {
        for (int z = -18; z <= 19; z++) {
            for (int x = -5; x <= 5; x++) {
                plan.put(x, 0, z, Math.abs(x) == 2 ? "packed_ice" : "snow_block");
            }
        }
        for (int z = -17; z <= 18; z += 7) {
            Parts.lamp(plan, -5, 1, z);
            Parts.lamp(plan, 5, 1, z);
        }
        // Kufen, vorn hochgebogen
        for (int x : new int[] {-2, 2}) {
            plan.box(x, 1, -16, x, 1, -6, "gold_block").put(x, 2, -5, "gold_block").put(x, 3, -4, "gold_block").put(x, 4, -5, "gold_block");
        }
        plan.box(-2, 2, -16, 2, 2, -6, "red_concrete");
        plan.walls(-3, 3, -16, 3, 3, -6, "red_concrete").walls(-3, 4, -16, 3, 4, -13, "red_concrete");
        plan.box(-3, 4, -6, 3, 4, -6, "red_concrete").box(-3, 5, -6, 3, 5, -6, "gold_block");
        plan.box(-3, 5, -16, 3, 6, -16, "red_concrete").box(-3, 7, -16, 3, 7, -16, "gold_block");
        plan.box(-3, 5, -15, -3, 5, -13, "gold_block").box(3, 5, -15, 3, 5, -13, "gold_block");
        plan.box(-3, 4, -12, -3, 4, -7, "gold_block").box(3, 4, -12, 3, 4, -7, "gold_block");
        // Sitzbank und Sack
        plan.box(-2, 3, -9, 2, 3, -9, "dark_oak_stairs[facing=north]").box(-2, 3, -10, 2, 5, -10, "dark_oak_planks");
        plan.ball(0, 5, -13, 2.4, false, "brown_wool").box(-2, 3, -15, 2, 4, -11, "brown_wool");
        plan.put(0, 8, -13, "yellow_wool");
        plan.put(-2, 7, -12, "red_wool").put(2, 7, -14, "lime_wool").put(2, 6, -12, "light_blue_wool").put(-2, 6, -15, "magenta_wool");
        plan.put(1, 8, -14, "white_wool").put(-1, 8, -12, "yellow_wool");
        plan.loot(0, 3, -7, "south").put(-3, 6, -6, "lantern").put(3, 6, -6, "lantern");
        plan.actor(Plan.Figure.SANTA, 1, 3, -8, 0);
        for (int z = 0; z <= 10; z += 5) {
            reindeer(plan, -2, z, "brown_terracotta");
            reindeer(plan, 2, z, "brown_terracotta");
        }
        reindeer(plan, 0, 15, "redstone_block");
        // Platz für das fehlende achte Rentier
        plan.box(3, 1, 14, 3, 2, 14, "dark_oak_fence").box(3, 1, 16, 3, 2, 16, "dark_oak_fence").put(3, 1, 17, "hay_block");
        plan.sign(3, 1, 12, 12, "Nummer Acht", "Platz frei", "seit Dienstag");
        // Zügel
        plan.box(-2, 4, -4, -2, 4, 0, "iron_chain[axis=z]").box(2, 4, -4, 2, 4, 0, "iron_chain[axis=z]");
    }

    /** Rentier mit Blick nach Süden, die Nase ist beim vordersten rot. */
    private static void reindeer(Plan plan, int x, int z, String nose) {
        plan.box(x, 1, z - 1, x, 2, z - 1, "dark_oak_fence").box(x, 1, z + 1, x, 2, z + 1, "dark_oak_fence");
        plan.box(x, 3, z - 1, x, 3, z + 1, "brown_wool").put(x, 4, z + 1, "red_wool").put(x, 5, z + 1, "brown_wool");
        plan.put(x, 5, z + 2, nose).put(x, 3, z - 2, "white_carpet");
        plan.put(x, 3, z - 2, "air");
        for (int side : new int[] {-1, 1}) {
            plan.put(x + side, 6, z + 1, "oak_fence").put(x + side, 7, z + 1, "oak_fence");
        }
        plan.put(x, 6, z + 1, "oak_fence");
    }
}
