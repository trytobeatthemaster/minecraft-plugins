package io.github.trytobeatthemaster.serverplugin.weihnachten.strukturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Parts;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Plan;
import java.util.Random;

/** Berg aus riesigen Geschenken, eines davon ist hohl. */
public final class GiftPile {

    private GiftPile() {
    }

    public static void build(Plan plan, Random random) {
        plan.disc(0, 0, 0, 12.4, "snow_block");
        Parts.gift(plan, -2, 1, -2, 5, random);
        Parts.gift(plan, -8, 1, -3, 5, random);
        Parts.gift(plan, 4, 1, -5, 5, random);
        Parts.gift(plan, -4, 1, -8, 5, random);
        Parts.gift(plan, 4, 1, 2, 3, random);
        Parts.gift(plan, -6, 1, 4, 4, random);
        Parts.gift(plan, -1, 6, -3, 4, random);
        Parts.gift(plan, -6, 6, -6, 3, random);
        Parts.gift(plan, 4, 6, -4, 3, random);
        Parts.gift(plan, 0, 10, -2, 3, random);
        // Hohles Geschenk mit Eingang vorn
        plan.box(-1, 1, -1, 1, 4, 1, "air").box(0, 1, 2, 0, 2, 2, "air").box(-1, 0, -1, 1, 0, 1, "red_wool");
        plan.loot(0, 1, -1, "south").put(-1, 4, -1, "shroomlight").put(1, 4, 1, "shroomlight");
        plan.sign(2, 1, 4, 0, "Wenn es knurrt:", "nicht schütteln,", "sondern", "schleichen");
        Parts.scatterGifts(plan, 1, 7, 11, 10, 2, random);
        Parts.candyCane(plan, -3, 1, 9, 6, 1, 0);
        Parts.candyCane(plan, 3, 1, 9, 6, -1, 0);
    }
}
