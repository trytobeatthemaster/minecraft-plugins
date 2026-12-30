package io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Parts;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Plan;
import java.util.Random;

/** Werkstatt des Weihnachtsmanns mit Fließband, Kamin und Wichteln. */
public final class Workshop {

    private Workshop() {
    }

    public static void build(Plan plan, Random random) {
        plan.box(-12, 0, -9, 12, 0, 11, "snow_block").box(-1, 0, 7, 1, 0, 11, "polished_andesite");
        plan.box(-9, 0, -6, 9, 0, 6, "spruce_planks");
        plan.walls(-9, 1, -6, 9, 1, 6, "stone_bricks").walls(-9, 2, -6, 9, 5, 6, "stripped_spruce_wood");
        for (int x = -9; x <= 9; x += 6) {
            plan.box(x, 1, -6, x, 5, -6, "dark_oak_log").box(x, 1, 6, x, 5, 6, "dark_oak_log");
        }
        for (int z : new int[] {-6, 6}) {
            for (int x : new int[] {-6, 6}) {
                plan.box(x - 1, 2, z, x + 1, 4, z, "glass_pane");
            }
        }
        for (int x : new int[] {-9, 9}) {
            plan.box(x, 2, -1, x, 4, 1, "glass_pane");
        }
        Parts.roof(plan, -9, 9, 6, -6, 6, "quartz_stairs", "snow_block", "spruce_planks");
        for (int x : new int[] {-9, 9}) {
            plan.box(x, 8, -1, x, 9, 1, "yellow_stained_glass");
        }
        // Lichterkette an der Traufe
        for (int x = -10; x <= 10; x++) {
            plan.put(x, 5, 7, x % 2 == 0 ? "spruce_fence" : "air");
        }
        Parts.lights(plan, -10, 5, 8, 10, 5, 8, 0);
        plan.door(0, 1, 6, "dark_oak_door", "north").put(0, 3, 6, "shroomlight");
        Parts.candyCane(plan, -4, 1, 10, 5, 1, 0);
        Parts.candyCane(plan, 4, 1, 10, 5, -1, 0);

        // Kamin mit rauchendem Schornstein
        plan.box(5, 1, -5, 8, 5, -4, "bricks").box(6, 1, -4, 7, 2, -4, "air");
        plan.put(6, 1, -5, "campfire[lit=true]").put(7, 1, -5, "campfire[lit=true]");
        plan.box(6, 6, -5, 7, 13, -4, "bricks").box(6, 14, -5, 7, 14, -4, "campfire[lit=true]");
        // Fließband mit Geschenken
        plan.box(-7, 1, -3, 3, 1, -3, "smooth_stone").box(-7, 1, -4, 3, 1, -4, "smooth_stone");
        String[] wrapping = {"red_wool", "lime_wool", "light_blue_wool", "yellow_wool", "magenta_wool", "white_wool"};
        for (int x = -7; x <= 3; x++) {
            plan.put(x, 2, -3, "gray_carpet").put(x, 2, -4, x % 2 == 0 ? wrapping[random.nextInt(6)] : "gray_carpet");
        }
        plan.box(-8, 1, 3, -8, 3, 5, "bookshelf").put(-7, 1, 5, "crafting_table").put(-6, 1, 5, "smithing_table");
        plan.put(-5, 1, 5, "loom[facing=north]").put(-4, 1, 5, "cartography_table");
        // Tisch, Sessel und kleiner Baum
        plan.box(3, 1, 4, 5, 1, 4, "spruce_slab[type=top]").put(4, 2, 4, "cake");
        plan.put(4, 1, 5, "red_wool");
        Parts.tree(plan, 7, 1, 3, 5, 1.2, random);
        plan.box(-4, 0, -1, 4, 0, 2, "red_wool").box(-3, 0, 0, 3, 0, 1, "white_wool");
        for (int x : new int[] {-6, 0, 6}) {
            plan.box(x, 6, -5, x, 6, 5, "dark_oak_log[axis=z]").put(x, 5, 0, "lantern[hanging=true]");
        }
        plan.box(6, 6, -5, 7, 6, -4, "bricks");
        plan.loot(-8, 1, 0, "east").loot(8, 1, 0, "west");
        plan.actor(Plan.Figure.SANTA, 3, 1, 1, 0).actor(Plan.Figure.ELF, -4, 1, -2, 180).actor(Plan.Figure.ELF, 1, 1, -2, 180);
        Parts.fir(plan, -10, 1, 9, 7);
        Parts.snowman(plan, 9, 1, 9, "south");
        Parts.lamp(plan, -2, 1, 11);
        Parts.lamp(plan, 2, 1, 11);
    }
}
