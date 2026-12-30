package io.github.trytobeatthemaster.serverplugin.weihnachten;

import java.util.Random;

/** Kleine Deko für die Landschaften. Bleibt in einem Umkreis von {@link #REACH} Blöcken, y = 1 steht auf dem Boden. */
final class Decor {

    static final int REACH = 3;
    private static final String[] CANDY = {
        "red_concrete", "lime_concrete", "yellow_concrete", "light_blue_concrete", "magenta_concrete", "orange_concrete"};

    private Decor() {
    }

    static Plan build(Zone zone, Random random) {
        Plan plan = new Plan();
        int roll = random.nextInt(100);
        switch (zone) {
            case CANDY -> {
                if (roll < 45) {
                    Parts.candyCane(plan, 0, 1, 0, 5 + random.nextInt(6), 1, 0);
                } else if (roll < 65) {
                    lollipop(plan, 3 + random.nextInt(3), random);
                } else if (roll < 88) {
                    gumdrop(plan, random);
                } else {
                    Parts.gift(plan, -1, 1, -1, 2 + random.nextInt(2), random);
                }
            }
            case GINGERBREAD -> {
                if (roll < 25) {
                    gingerbreadMan(plan, random);
                } else if (roll < 50) {
                    cookies(plan, random);
                } else if (roll < 72) {
                    lollipop(plan, 2 + random.nextInt(3), random);
                } else if (roll < 90) {
                    gumdrop(plan, random);
                } else {
                    Parts.candyCane(plan, 0, 1, 0, 4 + random.nextInt(3), 1, 0);
                }
            }
            case FROSTLIGHT -> {
                if (roll < 55) {
                    Parts.tree(plan, 0, 1, 0, 7 + random.nextInt(5), 2.3 + random.nextDouble() * 0.5, random);
                } else if (roll < 80) {
                    Parts.fir(plan, 0, 1, 0, 6 + random.nextInt(4));
                } else if (roll < 92) {
                    Parts.lamp(plan, 0, 1, 0);
                } else {
                    Parts.gift(plan, -1, 1, -1, 2, random);
                }
            }
            case NORTH_POLE -> {
                if (roll < 45) {
                    iceSpike(plan, random);
                } else if (roll < 65) {
                    Parts.fir(plan, 0, 1, 0, 5 + random.nextInt(4));
                } else if (roll < 85) {
                    Parts.snowman(plan, 0, 1, 0, "south");
                } else {
                    igloo(plan);
                }
            }
        }
        return plan;
    }

    private static void lollipop(Plan plan, int stick, Random random) {
        String first = CANDY[random.nextInt(CANDY.length)];
        plan.box(0, 1, 0, 0, stick, 0, "white_concrete");
        for (int x = -2; x <= 2; x++) {
            for (int y = -2; y <= 2; y++) {
                double distance = Math.hypot(x, y);
                if (distance <= 2.3) {
                    double turn = Math.atan2(y, x) / Math.PI * 2 + distance * 0.8 + 8;
                    plan.put(x, stick + 2 + y, 0, (int) Math.floor(turn) % 2 == 0 ? first : "white_concrete");
                }
            }
        }
    }

    private static void gumdrop(Plan plan, Random random) {
        String color = CANDY[random.nextInt(CANDY.length)];
        double radius = 1.3 + random.nextInt(2);
        plan.disc(0, 1, 0, radius, color).disc(0, 2, 0, radius - 0.3, color).disc(0, 3, 0, radius - 1.2, color);
        plan.put(0, radius > 2 ? 4 : 3, 0, "snow[layers=2]");
    }

    private static void gingerbreadMan(Plan plan, Random random) {
        String dough = "brown_terracotta";
        String button = CANDY[random.nextInt(CANDY.length)];
        plan.box(-2, 1, 0, -1, 2, 0, dough).box(1, 1, 0, 2, 2, 0, dough).box(-1, 3, 0, 1, 6, 0, dough);
        plan.box(-3, 5, 0, 3, 5, 0, dough).box(-1, 7, 0, 1, 9, 0, dough).put(0, 10, 0, dough);
        plan.put(-2, 8, 0, dough).put(2, 8, 0, dough);
        plan.put(-3, 5, 0, "white_concrete").put(3, 5, 0, "white_concrete").box(-2, 1, 0, -1, 1, 0, "white_concrete");
        plan.box(1, 1, 0, 2, 1, 0, "white_concrete").put(0, 4, 0, button).put(0, 6, 0, button);
        plan.put(-1, 9, 0, "black_concrete").put(1, 9, 0, "black_concrete").box(-1, 7, 0, 1, 7, 0, "white_concrete");
    }

    private static void cookies(Plan plan, Random random) {
        int count = 2 + random.nextInt(4);
        for (int i = 0; i < count; i++) {
            plan.disc(0, 1 + i, 0, i % 2 == 0 ? 2.3 : 1.6, i % 2 == 0 ? "terracotta" : "white_concrete");
        }
        plan.put(1, count, 0, "brown_concrete").put(-1, count, 1, "brown_concrete").put(0, count, -1, "brown_concrete");
    }

    private static void iceSpike(Plan plan, Random random) {
        int height = 5 + random.nextInt(9);
        double width = 1.2 + height / 9.0;
        for (int y = 0; y < height; y++) {
            plan.disc(0, 1 + y, 0, width * (1 - (double) y / height), y % 5 == 3 ? "blue_ice" : "packed_ice");
        }
    }

    private static void igloo(Plan plan) {
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                for (int y = 1; y <= 4; y++) {
                    double distance = Math.sqrt(x * x + z * z + (y - 1) * (y - 1));
                    if (distance > 2.5 && distance <= 3.5 && !(z > 0 && x == 0 && y <= 2)) {
                        plan.put(x, y, z, (x + y + z) % 4 == 0 ? "packed_ice" : "snow_block");
                    }
                }
            }
        }
        plan.put(0, 1, -2, "lantern").put(1, 1, -1, "red_carpet").put(0, 1, -1, "red_carpet").put(-1, 1, -1, "red_carpet");
    }
}
