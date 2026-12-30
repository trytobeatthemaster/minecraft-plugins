package io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Parts;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Plan;
import java.util.Random;

/** Eispalast mit Türmen, Thronsaal und Schatzkammer. */
public final class IcePalace {

    private IcePalace() {
    }

    public static void build(Plan plan, Random random) {
        for (int x = -18; x <= 18; x++) {
            for (int z = -18; z <= 18; z++) {
                if (Math.abs(x) + Math.abs(z) <= 32) {
                    plan.put(x, 0, z, "snow_block");
                }
            }
        }
        plan.box(-13, 0, -13, 13, 0, 13, "packed_ice");
        for (int x = -12; x <= 12; x += 4) {
            for (int z = -12; z <= 12; z += 4) {
                plan.put(x, 0, z, "sea_lantern");
            }
        }
        plan.walls(-13, 1, -13, 13, 10, 13, "packed_ice");
        for (int side = 0; side < 4; side++) {
            Plan wall = new Plan();
            for (int x = -9; x <= 9; x += 6) {
                wall.box(x, 1, 14, x, 11, 14, "blue_ice").put(x, 12, 14, "sea_lantern");
            }
            for (int x = -6; x <= 6; x += 6) {
                wall.box(x - 1, 3, 13, x + 1, 8, 13, "light_blue_stained_glass").put(x, 9, 13, "light_blue_stained_glass");
            }
            for (int x = -13; x <= 13; x += 2) {
                wall.put(x, 12, 13, "blue_ice");
            }
            wall.box(-13, 11, 13, 13, 11, 13, "snow_block");
            tower(wall, 14, 14);
            plan.insert(wall, 0, 0, 0, side);
        }
        plan.box(-13, 10, -13, 13, 10, 13, "snow_block");
        // Hauptturm mit hoher Spitze, innen offen
        plan.walls(-6, 11, -6, 6, 18, 6, "packed_ice").box(-5, 10, -5, 5, 10, 5, "air");
        for (int side = 0; side < 4; side++) {
            Plan window = new Plan();
            window.box(-3, 12, 6, 3, 16, 6, "light_blue_stained_glass").box(0, 12, 6, 0, 16, 6, "blue_ice");
            window.box(6, 11, 6, 6, 20, 6, "blue_ice").put(6, 21, 6, "sea_lantern");
            plan.insert(window, 0, 0, 0, side);
        }
        for (int layer = 0; layer <= 18; layer++) {
            double radius = 7.4 * (1 - layer / 19.0);
            plan.disc(0, 19 + layer, 0, radius, layer % 4 == 3 ? "light_blue_stained_glass" : "blue_ice");
            if (layer < 9) {
                plan.disc(0, 19 + layer, 0, radius - 1.6, "air");
            }
        }
        Parts.star(plan, 0, 38, 0, 1);
        // Tor nach Süden
        plan.box(-3, 1, 13, 3, 8, 15, "blue_ice").box(-2, 1, 13, 2, 6, 15, "air").box(-1, 7, 13, 1, 7, 15, "air");
        plan.box(-4, 1, 15, -4, 7, 15, "blue_ice").box(4, 1, 15, 4, 7, 15, "blue_ice");
        plan.put(-4, 8, 15, "sea_lantern").put(4, 8, 15, "sea_lantern");
        // Thronsaal
        plan.box(-1, 0, -9, 1, 0, 18, "light_blue_wool").box(0, 0, -9, 0, 0, 18, "white_wool");
        for (int z = -8; z <= 8; z += 8) {
            for (int x : new int[] {-8, 8}) {
                plan.box(x, 1, z, x, 9, z, "blue_ice").put(x, 4, z, "sea_lantern");
            }
        }
        plan.box(-4, 1, -12, 4, 1, -9, "blue_ice").box(-3, 2, -12, 3, 2, -10, "packed_ice");
        plan.box(-1, 3, -12, 1, 7, -12, "blue_ice").put(0, 8, -12, "sea_lantern").put(0, 3, -11, "quartz_stairs[facing=north]");
        plan.box(-1, 3, -11, -1, 4, -11, "blue_ice").box(1, 3, -11, 1, 4, -11, "blue_ice");
        plan.box(-1, 1, -8, 1, 1, -8, "quartz_stairs[facing=north]").box(-1, 2, -9, 1, 2, -9, "quartz_stairs[facing=north]");
        plan.loot(-3, 3, -11, "south").loot(3, 3, -11, "south").loot(11, 1, -11, "west");
        // Verstecktes Sockenlager im Turm hinten links
        plan.box(-11, 1, -12, -11, 2, -12, "air").loot(-14, 1, -16, "south");
        plan.put(-15, 1, -16, "white_wool").put(-13, 1, -16, "light_gray_wool").put(-15, 2, -16, "gray_wool").put(-16, 1, -15, "white_wool");
        plan.sign(-12, 1, -14, 14, "Sockenlager", "Jahr 1 bis 299", "Zutritt nur mit", "kalten Füßen");
        // Kronleuchter
        plan.box(0, 14, 0, 0, 18, 0, "iron_chain").box(-2, 13, 0, 2, 13, 0, "blue_ice").box(0, 13, -2, 0, 13, 2, "blue_ice");
        for (int[] end : new int[][] {{-2, 0}, {2, 0}, {0, -2}, {0, 2}}) {
            plan.put(end[0], 12, end[1], "soul_lantern[hanging=true]");
        }
    }

    private static void tower(Plan plan, int cx, int cz) {
        for (int y = 0; y <= 17; y++) {
            plan.disc(cx, y, cz, 4.2, y % 6 == 5 ? "blue_ice" : "packed_ice");
            if (y > 0) {
                plan.disc(cx, y, cz, 3.1, "air");
            }
        }
        for (int y = 7; y <= 14; y += 7) {
            plan.disc(cx, y, cz, 3.1, "snow_block").put(cx, y, cz, "sea_lantern");
        }
        for (int[] side : new int[][] {{4, 0}, {-4, 0}, {0, 4}, {0, -4}}) {
            plan.box(cx + side[0], 9, cz + side[1], cx + side[0], 11, cz + side[1], "light_blue_stained_glass");
        }
        for (int layer = 0; layer <= 10; layer++) {
            plan.disc(cx, 18 + layer, cz, 5 * (1 - layer / 11.0), "blue_ice");
        }
        plan.put(cx, 29, cz, "sea_lantern");
    }
}
