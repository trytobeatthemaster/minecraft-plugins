package io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Parts;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Plan;
import java.util.Random;

/** Riesiger Schneemann mit Zylinder und gemütlichem Versteck im Bauch. */
public final class GiantSnowman {

    private GiantSnowman() {
    }

    public static void build(Plan plan, Random random) {
        plan.disc(0, 0, 0, 9.5, "snow_block");
        plan.ball(0, 5, 0, 6.4, false, "snow_block").ball(0, 13, 0, 4.7, false, "snow_block").ball(0, 20, 0, 3.6, false, "snow_block");
        // Versteck im Bauch, Eingang hinten
        for (int y = 1; y <= 8; y++) {
            plan.disc(0, y, 0, Math.min(4.2, Math.sqrt(Math.max(0, 25 - (y - 5) * (y - 5)))), "air");
        }
        plan.disc(0, 0, 0, 4.2, "spruce_planks").box(0, 1, -7, 0, 2, -4, "air");
        plan.put(0, 7, 0, "shroomlight").disc(0, 1, 0, 2.3, "red_carpet");
        plan.loot(-3, 1, 0, "east").put(3, 1, 0, "furnace[facing=west,lit=true]").put(3, 1, 1, "crafting_table");
        plan.put(3, 1, -1, "bookshelf").put(3, 2, -1, "bookshelf").put(-3, 1, 1, "spruce_stairs[facing=west]");
        // Gesicht nach Süden
        plan.box(-1, 21, 3, -1, 21, 3, "coal_block").box(1, 21, 3, 1, 21, 3, "coal_block");
        plan.box(0, 20, 3, 0, 20, 7, "orange_concrete").put(0, 20, 7, "orange_terracotta");
        plan.put(-2, 19, 3, "coal_block").put(2, 19, 3, "coal_block").box(-1, 18, 3, 1, 18, 3, "coal_block");
        for (int y : new int[] {11, 13, 15}) {
            plan.put(0, y, y == 13 ? 5 : 4, "coal_block");
        }
        // Schal und Zylinder
        plan.disc(0, 17, 0, 4.2, "red_wool").box(2, 13, 4, 3, 16, 4, "red_wool").box(2, 12, 5, 3, 12, 5, "white_wool");
        plan.box(2, 13, 5, 3, 15, 5, "red_wool");
        plan.disc(0, 23, 0, 4.6, "black_wool").disc(0, 24, 0, 3, "red_wool");
        for (int y = 25; y <= 28; y++) {
            plan.disc(0, y, 0, 3, "black_wool");
        }
        // Arme aus Ästen
        for (int side : new int[] {-1, 1}) {
            for (int i = 0; i < 6; i++) {
                plan.put(side * (4 + i), 14 + i / 2, 0, "dark_oak_log[axis=x]");
            }
            plan.box(side * 9, 17, 0, side * 9, 18, 0, "dark_oak_fence").put(side * 10, 16, 0, "dark_oak_fence").put(side * 9, 16, 1, "dark_oak_fence");
        }
        Parts.fir(plan, -7, 1, 5, 6);
        Parts.lamp(plan, 7, 1, 5);
    }
}
