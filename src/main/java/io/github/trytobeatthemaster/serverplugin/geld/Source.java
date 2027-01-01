package io.github.trytobeatthemaster.serverplugin.geld;

import io.github.trytobeatthemaster.serverplugin.weihnachten.Discoveries;

/** Womit man Taler verdient und wie viele es davon höchstens am Tag gibt. Kennungen stehen in der Datei, nie ändern. */
public enum Source {

    SALES("verkauf", "Verkaufen", 120, "Rohstoffe und Weihnachtliches abgeben"),
    FINDS("funde", "Entdeckungen", 90, "neue Weihnachtsbauten (" + Discoveries.PER_BUILDING + ") und Fundstücke ("
        + Discoveries.PER_TREASURE + ") finden"),
    DAILY("tagesgruss", "Tagesgruß", 20, "kommt von selbst, sobald du in Survival spielst"),
    STORY("geschichte", "Geschichte", 150, "bei den Kapiteln mitmachen"),
    EVENTS("ereignisse", "Ereignisse", 80, "mitmachen, wenn etwas los ist"),
    FAVORS("gefallen", "Gefallen", 24, "Bitten der Dorfbewohner erfüllen"),
    HELP("mithilfe", "Mithilfe", 24, "einem Ort beim Bauen helfen, am Lager neben der Glocke");

    private final String id;
    private final String title;
    private final long perDay;
    private final String how;

    Source(String id, String title, long perDay, String how) {
        this.id = id;
        this.title = title;
        this.perDay = perDay;
        this.how = how;
    }

    public String title() {
        return title;
    }

    public long perDay() {
        return perDay;
    }

    /** Was man dafür tun muss. */
    String how() {
        return how;
    }

    String id() {
        return id;
    }
}
