package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

/** Richtung und Entfernung, so wie man sie jemandem erklärt. */
final class Compass {

    private static final String[] DIRECTIONS = {"Osten", "Südosten", "Süden", "Südwesten", "Westen", "Nordwesten", "Norden", "Nordosten"};
    private static final double HERE = 7;

    private Compass() {
    }

    /** @param x nach Osten, z nach Süden */
    static String describe(double x, double z) {
        double distance = Math.hypot(x, z);
        if (distance < HERE) {
            return "Steht doch gleich hier";
        }
        long steps = distance < 30 ? Math.round(distance / 5) * 5 : Math.round(distance / 10) * 10;
        int index = Math.floorMod(Math.round(Math.atan2(z, x) / (Math.PI / 4)), 8);
        return "Etwa " + steps + " Schritte nach " + DIRECTIONS[index];
    }
}
