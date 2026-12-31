package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.UUID;

/**
 * Eine Erinnerung.
 *
 * @param incident Nummer des Vorfalls. Dieselbe Tat hat bei allen dieselbe Nummer
 * @param who      wer es getan hat, null wenn niemand
 * @param player   who ist ein Spieler
 * @param whom     wen es betraf, null wenn niemanden
 * @param time     Dorfzeit
 * @param hearsay  0 selbst erlebt, sonst über so viele Ecken gehört
 * @param from     von wem gehört
 * @param count    so oft am selben Tag
 */
public record Memory(long incident, Topic topic, UUID who, boolean player, UUID whom, Point place, long time,
                     double weight, int hearsay, UUID from, int count, String note) {

    static final int MAX_HEARSAY = 3;
    static final int MAX_NOTE = 80;
    private static final double RETOLD = 0.6;
    private static final double MAX_WEIGHT = 100;

    public Memory {
        note = note == null ? "" : note.length() > MAX_NOTE ? note.substring(0, MAX_NOTE) : note;
    }

    /** Verblasst von selbst, gerechnet wird erst beim Lesen. */
    public double strength(long now) {
        return weight * Math.pow(0.5, days(now) / topic.halfLife());
    }

    public double days(long now) {
        return Math.max(0, now - time) / (double) VillageClock.DAY;
    }

    public boolean isNews(long now) {
        return topic.weight() >= Topic.NEWS && hearsay < MAX_HEARSAY && strength(now) >= Topic.NEWS;
    }

    /** So kommt sie beim Zuhörer an. */
    Memory retold(UUID teller) {
        return new Memory(incident, topic, who, player, whom, place, time, weight * RETOLD, hearsay + 1, teller, count, note);
    }

    Memory softened(String note) {
        return new Memory(incident, topic, who, player, whom, place, time, weight / 2, hearsay, from, count, note);
    }

    Memory again(Memory next) {
        // Wer nach der Entschuldigung noch einmal zuschlägt, muss sich noch einmal entschuldigen
        boolean keepNote = next.note.isEmpty() && topic.reason() != BondReason.SCHADEN;
        return new Memory(next.incident, topic, who, player, next.whom, next.place, next.time,
            Math.min(MAX_WEIGHT, weight + next.weight / 4), hearsay, from, count + 1, keepNote ? note : next.note);
    }
}
