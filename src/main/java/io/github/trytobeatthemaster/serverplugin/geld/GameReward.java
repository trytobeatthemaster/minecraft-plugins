package io.github.trytobeatthemaster.serverplugin.geld;

/** Was eine zu Ende gespielte Runde einbringt. Nur für Leute, die wirklich mitgespielt haben. */
public final class GameReward {

    private static final long ALONE = 5;
    private static final long TAKING_PART = 10;
    private static final long[] PLACES = {10, 6, 3};

    private GameReward() {
    }

    /** players: Menschen, die am Ende noch dabei sind. Computergegner zählen nicht. */
    public static long amount(int place, int players) {
        if (players < 2) {
            return ALONE;
        }
        return TAKING_PART + (place <= PLACES.length ? PLACES[place - 1] : 0);
    }
}
