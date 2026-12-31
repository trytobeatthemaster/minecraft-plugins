package io.github.trytobeatthemaster.serverplugin.geld;

/** Womit man Taler verdient und wie viele es davon höchstens am Tag gibt. Kennungen stehen in der Datei, nie ändern. */
public enum Source {

    SALES("verkauf", "Verkaufen", 120),
    FINDS("funde", "Entdeckungen", 90),
    DAILY("tagesgruss", "Tagesgruß", 20),
    STORY("geschichte", "Geschichte", 150),
    EVENTS("ereignisse", "Ereignisse", 80);

    private final String id;
    private final String title;
    private final long perDay;

    Source(String id, String title, long perDay) {
        this.id = id;
        this.title = title;
        this.perDay = perDay;
    }

    public String title() {
        return title;
    }

    public long perDay() {
        return perDay;
    }

    String id() {
        return id;
    }
}
