package io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Parts;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Plan;
import java.util.Random;

/** Zwei riesige Nussknacker bewachen ein Tor. */
public final class Nutcrackers {

    private Nutcrackers() {
    }

    public static void build(Plan plan, Random random) {
        plan.box(-12, 0, -5, 12, 0, 6, "snow_block").box(-2, 0, -5, 2, 0, 6, "red_concrete").box(-1, 0, -5, 1, 0, 6, "white_concrete");
        nutcracker(plan, -7, "red_concrete", "blue_concrete");
        nutcracker(plan, 7, "blue_concrete", "red_concrete");
        // Torbogen aus Zuckerstange
        for (int i = 0; i <= 24; i++) {
            double angle = Math.PI * i / 24;
            int x = (int) Math.round(Math.cos(angle) * 3);
            int y = 5 + (int) Math.round(Math.sin(angle) * 3);
            plan.put(x, y, 0, i / 2 % 2 == 0 ? "red_concrete" : "white_concrete");
        }
        for (int y = 1; y <= 5; y++) {
            plan.put(-3, y, 0, y % 2 == 0 ? "white_concrete" : "red_concrete").put(3, y, 0, y % 2 == 0 ? "white_concrete" : "red_concrete");
        }
        plan.put(0, 9, 0, "shroomlight").put(0, 7, 0, "lantern[hanging=true]");
        plan.loot(-11, 1, 3, "south").loot(11, 1, 3, "south");
        plan.sign(2, 1, 5, 0, "Durchgang nur", "für Höfliche", "Bitte und Danke", "Die Wache");
        Parts.gift(plan, -12, 1, -3, 2, random);
        Parts.gift(plan, 11, 1, -3, 2, random);
        Parts.lamp(plan, -3, 1, 6);
        Parts.lamp(plan, 3, 1, 6);
    }

    /** Soldat mit Blick nach Süden auf einem Sockel. */
    private static void nutcracker(Plan plan, int cx, String coat, String trousers) {
        plan.box(cx - 3, 1, -2, cx + 3, 1, 2, "polished_andesite");
        for (int x : new int[] {-2, 1}) {
            plan.box(cx + x, 2, -1, cx + x + 1, 3, 1, "black_concrete").box(cx + x, 2, 2, cx + x + 1, 2, 2, "black_concrete");
            plan.box(cx + x, 4, -1, cx + x + 1, 7, 1, trousers).box(cx + x, 7, -1, cx + x + 1, 7, 1, "white_concrete");
        }
        plan.box(cx - 2, 8, -1, cx + 2, 13, 1, coat).box(cx - 2, 9, -1, cx + 2, 9, 1, "black_concrete").put(cx, 9, 1, "gold_block");
        plan.put(cx, 11, 2, "gold_block").put(cx, 13, 2, "gold_block").put(cx, 11, 1, "white_concrete").put(cx, 12, 1, "white_concrete");
        plan.put(cx, 11, 2, "air").put(cx, 13, 2, "air").put(cx - 1, 11, 1, "gold_block").put(cx + 1, 11, 1, "gold_block");
        plan.put(cx - 1, 13, 1, "gold_block").put(cx + 1, 13, 1, "gold_block");
        for (int x : new int[] {-3, 3}) {
            plan.box(cx + x, 9, -1, cx + x, 13, 1, coat).box(cx + x, 13, -1, cx + x, 13, 1, "gold_block");
            plan.box(cx + x, 9, -1, cx + x, 9, 1, "white_concrete").box(cx + x, 8, 0, cx + x, 8, 1, "smooth_sandstone");
        }
        // Kopf mit Bart, Zähnen und Pelzmütze
        plan.box(cx - 2, 14, -1, cx + 2, 18, 1, "smooth_sandstone");
        plan.box(cx - 2, 14, 1, cx + 2, 15, 1, "white_wool").box(cx - 1, 13, 2, cx + 1, 14, 2, "white_wool");
        plan.box(cx - 1, 15, 1, cx + 1, 15, 1, "quartz_block").box(cx - 2, 16, 2, cx + 2, 16, 2, "white_wool").put(cx, 16, 2, "smooth_sandstone");
        plan.put(cx - 1, 17, 1, "light_blue_concrete").put(cx + 1, 17, 1, "light_blue_concrete").put(cx, 17, 2, "pink_terracotta");
        plan.box(cx - 2, 14, -1, cx - 2, 17, 0, "white_wool").box(cx + 2, 14, -1, cx + 2, 17, 0, "white_wool");
        plan.box(cx - 2, 19, -2, cx + 2, 23, 2, "black_wool").box(cx - 3, 19, -1, cx + 3, 22, 1, "black_wool");
        plan.box(cx - 2, 19, 2, cx + 2, 19, 2, "gold_block").put(cx, 21, 2, "gold_block").put(cx, 22, 2, "gold_block");
    }
}
