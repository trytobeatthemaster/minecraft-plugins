package io.github.trytobeatthemaster.serverplugin.siedlung.regeln;

/** Aufgabe im Dorf. Der Vanilla-Beruf regelt nur den Handel und ist davon unabhängig. */
public enum Job {
    BAUER("Bäuerin", "Bauer", Good.NAHRUNG), FISCHER("Fischerin", "Fischer", Good.NAHRUNG),
    HIRTE("Schäferin", "Schäfer", Good.WOLLE), HOLZ("Holzfällerin", "Holzfäller", Good.HOLZ),
    STEIN("Steinhauerin", "Steinhauer", Good.STEIN), METALL("Bergfrau", "Bergmann", Good.METALL),
    BAECKER("Bäckerin", "Bäcker", null), SCHMIED("Schmiedin", "Schmied", null), HAENDLER("Händlerin", "Händler", null),
    /** Laden oder Werkstatt. Daneben trägt er herbei, was gerade fehlt, wie jemand ohne feste Aufgabe */
    HANDWERK("Handwerkerin", "Handwerker", null);

    private final String female;
    private final String male;
    private final Good good;

    Job(String female, String male, Good good) {
        this.female = female;
        this.male = male;
        this.good = good;
    }

    /** Rohstoff, den diese Aufgabe bringt, sonst null. */
    public Good good() {
        return good;
    }

    public String title(boolean female) {
        return female ? this.female : male;
    }
}
