package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.Arrays;

/** Stand aller Bedürfnisse. */
public final class Needs {

    private static final double START = 70;
    private static final double COLD_PER_DAY = 180;
    private static final double INDOORS_PER_DAY = 100;
    private static final double SLEEP_PER_DAY = 220;
    private static final double DOZE_PER_DAY = 160;

    private double[] values = start(new double[0]);

    /** Lage, während Zeit vergeht. */
    public enum Lodging {
        INDOORS, OUTDOORS, COLD, ASLEEP,
        /** Nachts ohne Bett. Ganz ohne Schlaf geht es nicht, sonst arbeitet er bald gar nicht mehr */
        DOZING
    }

    public double get(Need need) {
        return values[need.ordinal()];
    }

    /** 0 bis 1. */
    public double lack(Need need) {
        return 1 - get(need) / 100;
    }

    public void add(Need need, double amount) {
        values[need.ordinal()] = Math.clamp(get(need) + amount, 0, 100);
    }

    public Need worst() {
        Need worst = Need.SATT;
        for (Need need : Need.values()) {
            if (get(need) < get(worst)) {
                worst = need;
            }
        }
        return worst;
    }

    public double average() {
        return Arrays.stream(values).average().orElse(START);
    }

    public void pass(double days, Traits traits, Lodging lodging) {
        for (Need need : Need.values()) {
            double loss = switch (need) {
                case GESELLSCHAFT -> need.perDay() + 10 * traits.get(Trait.GESELLIG);
                case WARM -> switch (lodging) {
                    case COLD -> COLD_PER_DAY;
                    case OUTDOORS, DOZING -> need.perDay();
                    case INDOORS, ASLEEP -> -INDOORS_PER_DAY;
                };
                case RUHE -> lodging == Lodging.ASLEEP ? -SLEEP_PER_DAY : lodging == Lodging.DOZING ? -DOZE_PER_DAY : need.perDay();
                // Im Schlaf vergeht das übrige langsamer, sonst wachen alle ausgehungert auf
                default -> lodging == Lodging.ASLEEP && need.perDay() > 0 ? need.perDay() / 3 : need.perDay();
            };
            add(need, -loss * days);
        }
    }

    /** Nach dem Laden: neue Bedürfnisse bekommen Startwerte, unmögliche Zahlen werden gerade gerückt. */
    void repair() {
        values = start(values == null ? new double[0] : values);
    }

    private static double[] start(double[] known) {
        double[] values = new double[Need.values().length];
        for (int i = 0; i < values.length; i++) {
            values[i] = i < known.length && Double.isFinite(known[i]) ? Math.clamp(known[i], 0, 100) : START;
        }
        return values;
    }
}
