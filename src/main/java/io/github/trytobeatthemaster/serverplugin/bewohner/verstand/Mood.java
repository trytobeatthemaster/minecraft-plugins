package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

/** Laune, gerechnet aus Bedürfnissen und frischen Erinnerungen. */
public enum Mood {
    BEDRUECKT("bedrückt", 0), BRUMMIG("brummig", 32), ZUFRIEDEN("zufrieden", 48), STRAHLT("strahlt", 72);

    private final String title;
    private final int from;

    Mood(String title, int from) {
        this.title = title;
        this.from = from;
    }

    static Mood of(double value) {
        Mood result = BEDRUECKT;
        for (Mood mood : values()) {
            if (value >= mood.from) {
                result = mood;
            }
        }
        return result;
    }

    public String title() {
        return title;
    }
}
