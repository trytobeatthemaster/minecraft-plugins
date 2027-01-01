package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/** Gemeinsames Lager eines Orts. */
public final class Store {

    static final int BASE = 30;
    private static final int MOST = 120;

    private int[] amounts = new int[Good.values().length];
    /** Zusätzlicher Platz je Gut durch Lagerhäuser */
    private int extra;

    public int get(Good good) {
        return amounts[good.ordinal()];
    }

    /** Nahrung und Brot dürfen doppelt so hoch liegen. */
    public int room(Good good) {
        return Math.min(MOST, BASE + extra) * (good.food() ? 2 : 1);
    }

    public double level(Good good) {
        return get(good) / (double) room(good);
    }

    /** Was nicht mehr hineinpasst, bleibt draußen. Liefert, was wirklich ankam. */
    int add(Good good, int amount) {
        int fits = Math.clamp(room(good) - get(good), 0, Math.max(0, amount));
        amounts[good.ordinal()] += fits;
        return fits;
    }

    /** Nimmt höchstens, was da ist. */
    int take(Good good, int amount) {
        int taken = Math.clamp(amount, 0, get(good));
        amounts[good.ordinal()] -= taken;
        return taken;
    }

    void enlarge(int extra) {
        this.extra = extra;
    }

    void repair() {
        int[] known = amounts == null ? new int[0] : amounts;
        amounts = new int[Good.values().length];
        for (int i = 0; i < Math.min(known.length, amounts.length); i++) {
            amounts[i] = Math.max(0, known[i]);
        }
    }
}
