package io.github.trytobeatthemaster.serverplugin.rauchen;

/**
 * Ein Schritt der Raucherpause.
 *
 * @param at     Tick ab Beginn der Pause
 * @param who    0 oder 1
 * @param ticks  Dauer
 * @param saying nur bei {@link Act#TALK}, sonst null
 */
record Beat(int at, int who, Act act, int ticks, Saying saying) {

    int end() {
        return at + ticks;
    }

    boolean covers(int tick) {
        return tick >= at && tick < end();
    }
}
