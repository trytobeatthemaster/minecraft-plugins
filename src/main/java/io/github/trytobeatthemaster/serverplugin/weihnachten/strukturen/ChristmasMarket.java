package io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Parts;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Plan;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Weihnachtsmarkt: acht Buden rund um den Baum, Karussell, Feuerstelle und Lichterketten. */
public final class ChristmasMarket {

    private static final String[] PAVING = {
        "stone_bricks", "stone_bricks", "polished_andesite", "cracked_stone_bricks", "andesite"};
    private static final String[] ROOFS = {"red_wool", "green_wool", "red_wool", "light_blue_wool"};

    private ChristmasMarket() {
    }

    public static void build(Plan plan, Random random) {
        for (int x = -19; x <= 19; x++) {
            for (int z = -19; z <= 19; z++) {
                if (Math.abs(x) + Math.abs(z) > 33) {
                    continue;
                }
                double distance = Math.hypot(x, z);
                boolean path = Math.abs(x) <= 2 || Math.abs(z) <= 2 || distance >= 7 && distance <= 11.5;
                plan.put(x, 0, z, path ? PAVING[random.nextInt(PAVING.length)] : "snow_block");
            }
        }
        plan.disc(0, 0, 0, 6.3, "snow_block");
        Parts.tree(plan, 0, 1, 0, 19, 5, random);
        Parts.scatterGifts(plan, 1, 2, 5, 8, 1, random);

        List<Goods> goods = new ArrayList<>(List.of(Goods.values()));
        Collections.shuffle(goods, random);
        for (int side = 0; side < 4; side++) {
            for (int half = 0; half < 2; half++) {
                Plan row = new Plan();
                stall(row, half == 0 ? -6 : 6, -15, goods.get(side * 2 + half), side * 2 + half);
                plan.insert(row, 0, 0, 0, side);
            }
            Plan gate = new Plan();
            Parts.candyCane(gate, -3, 1, 19, 6, 1, 0);
            Parts.candyCane(gate, 3, 1, 19, 6, -1, 0);
            gate.put(0, 7, 19, "shroomlight");
            // Lichterketten vom Baum zu den Masten und zwischen den Masten
            gate.box(10, 1, 10, 10, 6, 10, "spruce_fence").put(10, 7, 10, "shroomlight");
            Parts.lights(gate, -10, 7, 10, 10, 7, 10, 2);
            Parts.lights(gate, 2, 14, 2, 10, 7, 10, 1);
            plan.insert(gate, 0, 0, 0, side);
        }
        carousel(plan, 14, -14);
        campfire(plan, -14, -14);
        Parts.snowman(plan, -15, 1, 13, "south");
        Parts.snowman(plan, -12, 1, 15, "south");
        Parts.fir(plan, -15, 1, 16, 6);
        Parts.gift(plan, 12, 1, 12, 4, random);
        Parts.gift(plan, 16, 1, 13, 3, random);
        Parts.gift(plan, 13, 1, 17, 2, random);
        plan.loot(16, 1, 16, "south");
        plan.put(0, 1, 14, "bell[attachment=floor,facing=north]");
        plan.sign(-10, 1, -14, 12, "Balduin Beutel", "bin gleich da", "(seit Montag)");
    }

    private enum Goods {
        BAKERY("cake", "orange_candle[candles=3,lit=true]", "cake", "hay_block"),
        TOYS("light_blue_wool", "yellow_wool", "magenta_wool", "bookshelf"),
        CANDLES("red_candle[candles=4,lit=true]", "white_candle[candles=3,lit=true]", "green_candle[candles=4,lit=true]", "honeycomb_block"),
        TREES("potted_spruce_sapling", "potted_poppy", "potted_spruce_sapling", "spruce_log"),
        PUNCH("water_cauldron[level=3]", "red_candle[lit=true]", "water_cauldron[level=3]", "barrel[facing=up]"),
        LANTERNS("lantern", "soul_lantern", "lantern", "glowstone"),
        ORNAMENTS("red_stained_glass", "yellow_stained_glass", "blue_stained_glass", "white_wool"),
        SWEETS("melon", "cake", "red_glazed_terracotta", "honey_block");

        final String left;
        final String middle;
        final String right;
        final String shelf;

        Goods(String left, String middle, String right, String shelf) {
            this.left = left;
            this.middle = middle;
            this.right = right;
            this.shelf = shelf;
        }
    }

    /** Bude, sieben Blöcke breit, offen nach Süden, dahinter steht ein Wichtel. */
    private static void stall(Plan plan, int cx, int cz, Goods goods, int number) {
        plan.box(cx - 3, 0, cz - 2, cx + 3, 0, cz + 1, "spruce_planks");
        plan.box(cx - 3, 1, cz - 2, cx + 3, 3, cz - 2, "spruce_planks");
        for (int side : new int[] {-3, 3}) {
            plan.box(cx + side, 1, cz - 1, cx + side, 1, cz, "spruce_planks");
            plan.box(cx + side, 1, cz - 2, cx + side, 3, cz - 2, "stripped_spruce_log");
            plan.box(cx + side, 1, cz + 1, cx + side, 3, cz + 1, "stripped_spruce_log");
        }
        plan.box(cx - 2, 1, cz + 1, cx + 2, 1, cz + 1, "barrel[facing=south]");
        plan.put(cx - 2, 2, cz + 1, goods.left).put(cx, 2, cz + 1, goods.middle).put(cx + 2, 2, cz + 1, goods.right);
        plan.box(cx - 2, 1, cz - 1, cx - 1, 2, cz - 1, goods.shelf);
        String color = ROOFS[number % ROOFS.length];
        for (int x = -4; x <= 4; x++) {
            String wool = x % 2 == 0 ? color : "white_wool";
            plan.box(cx + x, 4, cz + 2, cx + x, 4, cz + 2, wool).box(cx + x, 4, cz - 3, cx + x, 4, cz - 3, wool);
            plan.put(cx + x, 5, cz + 1, wool).put(cx + x, 5, cz - 2, wool);
            plan.box(cx + x, 6, cz - 1, cx + x, 6, cz, wool);
        }
        plan.box(cx - 3, 4, cz - 2, cx - 3, 5, cz + 1, "spruce_planks").box(cx + 3, 4, cz - 2, cx + 3, 5, cz + 1, "spruce_planks");
        plan.box(cx - 4, 5, cz + 1, cx - 4, 5, cz + 1, "white_wool");
        plan.put(cx - 1, 5, cz, "lantern[hanging=true]").put(cx + 1, 5, cz, "lantern[hanging=true]");
        plan.actor(Plan.Figure.ELF, cx + 1, 1, cz, 0);
    }

    private static void carousel(Plan plan, int cx, int cz) {
        plan.disc(cx, 1, cz, 4.3, "smooth_quartz").disc(cx, 1, cz, 3.2, "red_concrete");
        plan.box(cx, 1, cz, cx, 7, cz, "gold_block");
        String[] horses = {"white_wool", "brown_wool", "light_gray_wool", "yellow_wool", "white_wool", "brown_wool"};
        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians(i * 60);
            int x = cx + (int) Math.round(Math.cos(angle) * 3);
            int z = cz + (int) Math.round(Math.sin(angle) * 3);
            plan.put(x, 2, z, "oak_fence").put(x, 3, z, horses[i]).box(x, 4, z, x, 5, z, "oak_fence");
        }
        for (int layer = 0; layer < 4; layer++) {
            double radius = 4.6 - layer * 1.3;
            int reach = (int) Math.ceil(radius);
            for (int x = -reach; x <= reach; x++) {
                for (int z = -reach; z <= reach; z++) {
                    if (Math.hypot(x, z) <= radius) {
                        int slice = (int) Math.floor((Math.atan2(z, x) + Math.PI) / (Math.PI / 6));
                        plan.put(cx + x, 6 + layer, cz + z, slice % 2 == 0 ? "red_wool" : "white_wool");
                    }
                }
            }
        }
        plan.put(cx, 10, cz, "gold_block").put(cx, 11, cz, "lantern");
    }

    private static void campfire(Plan plan, int cx, int cz) {
        plan.disc(cx, 0, cz, 3.5, "gravel").put(cx, 1, cz, "campfire[lit=true]");
        plan.box(cx - 1, 1, cz - 3, cx + 1, 1, cz - 3, "stripped_spruce_log[axis=x]");
        plan.box(cx - 1, 1, cz + 3, cx + 1, 1, cz + 3, "stripped_spruce_log[axis=x]");
        plan.box(cx - 3, 1, cz - 1, cx - 3, 1, cz + 1, "stripped_spruce_log[axis=z]");
        plan.box(cx + 3, 1, cz - 1, cx + 3, 1, cz + 1, "stripped_spruce_log[axis=z]");
    }
}
