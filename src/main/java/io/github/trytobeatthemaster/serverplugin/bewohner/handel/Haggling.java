package io.github.trytobeatthemaster.serverplugin.bewohner.handel;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Dice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Standing;
import java.util.UUID;

/** Was etwas kostet und wie weit jemand nachgibt. */
public final class Haggling {

    /** Wesen, Freundschaft und gutes Wort zusammen kommen nie darunter */
    static final int LOWEST_PERCENT = 85;
    /** So viel lässt er sich mit einem guten Wort herunterhandeln, in Talern */
    private static final int WORD = 1;

    private Haggling() {
    }

    /** Ohne Nachlass. 0, wenn es nichts zu verkaufen gibt. */
    static int list(int base, Supply supply) {
        return supply == Supply.LEER ? 0 : Math.max(1, Math.round(base * supply.percent() / 100f));
    }

    static int price(int base, Supply supply, Standing standing, boolean word) {
        return price(base, supply, standing, word, 0);
    }

    static int price(int base, Supply supply, Standing standing, boolean word, int generous) {
        int list = list(base, supply);
        int percent = 100 - discount(standing) - 5 * Integer.signum(generous);
        int price = Math.min(share(list, percent), list * 105 / 100);
        if (word && standing.atLeast(Standing.FREMD)) {
            price -= WORD;
        }
        return Math.max(price, share(list, LOWEST_PERCENT));
    }

    /** Das Wenigste, wofür es das jemals gibt. */
    public static int cheapest(Wares.Ware ware) {
        return price(ware.price(), Supply.REICHLICH, Standing.ENG_BEFREUNDET, true, 2);
    }

    private static int discount(Standing standing) {
        return switch (standing) {
            case BEFREUNDET -> 5;
            case ENG_BEFREUNDET -> 10;
            default -> 0;
        };
    }

    /** Aufgerundet, und zwar ohne Rundungsfehler. */
    private static int share(int price, int percent) {
        return Math.ceilDiv(price * percent, 100);
    }

    /**
     * Ob ein gutes Wort heute hilft. Das steht schon vorher fest, Drängeln ändert nichts.
     *
     * @param generous von -2 bis 2
     */
    static boolean softens(UUID villager, int generous, UUID player, Standing standing, int day) {
        double chance = 0.4 + 0.1 * generous + (standing.atLeast(Standing.BEFREUNDET) ? 0.15 : standing.atLeast(Standing.BEKANNT) ? 0.05 : 0);
        return standing.atLeast(Standing.FREMD) && Dice.roll(villager, "nachgeben " + player, day) < Math.clamp(chance, 0.25, 0.7);
    }
}
