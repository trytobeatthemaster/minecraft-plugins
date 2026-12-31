package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/** Block in der Survival-Welt. */
public record Point(int x, int y, int z) {

    public double distance(Point other) {
        return Math.sqrt(Math.pow(x - other.x, 2) + Math.pow(y - other.y, 2) + Math.pow(z - other.z, 2));
    }

    @Override
    public String toString() {
        return x + " " + y + " " + z;
    }
}
