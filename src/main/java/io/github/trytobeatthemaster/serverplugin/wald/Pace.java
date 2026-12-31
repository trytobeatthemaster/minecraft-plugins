package io.github.trytobeatthemaster.serverplugin.wald;

/** Wie schnell ein Förster arbeitet. Zeiten in Ticks, ein Minecraft-Tag hat 24000. */
final class Pace {

    static final long DAY = 24_000;
    /** Bäume am Tag im Schnitt, höchstens {@link #MAX_PER_DAY}. */
    static final int PER_DAY = 8;
    static final int MAX_PER_DAY = 10;
    /** Pause zwischen zwei Gängen, dazu kommen Weg und Arbeit. */
    static final int REST = 900;
    static final int REST_EXTRA = 700;
    /** So lange bleibt eine Stelle in Ruhe, nachdem zuletzt jemand dort geschlagen hat. */
    static final long SETTLE = DAY / 2;
    /** Erst ältere Stellen darf er nachholen, ohne dass ihn jemand hingehen sieht. */
    static final long OVERDUE = 3 * DAY / 2;
    /** So viel höchstens nach langer Abwesenheit. */
    private static final int MAX_OWED = 24;

    private Pace() {
    }

    /** Bäume, die er seit dem letzten geschafft hätte. */
    static int owed(long lastWork, long now) {
        return (int) Math.clamp((now - lastWork) * PER_DAY / DAY, 0, MAX_OWED);
    }

    /** Neuer Stand, wenn einer davon nachgeholt ist. */
    static long caughtUp(long lastWork, long now) {
        return Math.max(lastWork, now - MAX_OWED * DAY / PER_DAY) + DAY / PER_DAY;
    }

    /** Zeit des Tages, zu der er losgeht. */
    static boolean isWorkingHours(long timeOfDay) {
        return timeOfDay >= 500 && timeOfDay < 11_000;
    }
}
