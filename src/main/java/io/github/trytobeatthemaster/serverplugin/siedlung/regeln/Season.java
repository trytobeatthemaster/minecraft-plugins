package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/** Viertel des Dorfjahrs, je neun Dorftage. */
public enum Season {
    TAUWETTER("Tauwetter"), FROST("Frostzeit"), LICHTER("Lichterzeit"), STILLE("Stille Zeit");

    static final int YEAR = 36;
    private static final int LENGTH = YEAR / 4;

    private final String title;

    Season(String title) {
        this.title = title;
    }

    public String title() {
        return title;
    }

    public static Season at(long day) {
        return values()[(int) (Math.floorMod(day, YEAR) / LENGTH)];
    }
}
