package io.github.trytobeatthemaster.serverplugin.bewohner.verstand;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Treffen im Alltag: einladen, sammeln, tun, auseinandergehen. Kein Ereignis, es gibt weder Wertung noch Belohnung.
 * Alles mit Phasen und Zielen gehört in kreaturen/gruppe.
 */
public final class Gathering {

    public enum Phase { SAMMELN, TUN, VORBEI }

    /** So lange wird auf Nachzügler gewartet. */
    static final int PATIENCE = 38 * 20;
    private static final int CALLING = 8 * 20;

    private final Deed deed;
    private final Point place;
    private final UUID invited;
    private final Map<UUID, Boolean> members = new LinkedHashMap<>();
    private Phase phase = Phase.SAMMELN;
    private long since;
    private boolean happened;
    private UUID turn;
    private long turnAt;

    /** @param invited wenn nur eine Person gemeint ist, sonst null */
    Gathering(Deed deed, Point place, UUID host, UUID invited, long now) {
        this.deed = deed;
        this.place = place;
        this.invited = invited;
        this.since = now;
        members.put(host, false);
    }

    boolean welcomes(UUID id) {
        return phase == Phase.SAMMELN && members.size() < deed.max() && !members.containsKey(id)
            && (invited == null || invited.equals(id));
    }

    void join(UUID id) {
        members.putIfAbsent(id, false);
    }

    /** Ist angekommen. */
    public void arrived(UUID id) {
        members.replace(id, true);
    }

    /** Geht, egal warum. Fällt der Gastgeber aus, übernimmt der Nächste. */
    public void leave(UUID id) {
        members.remove(id);
        if (members.size() < deed.min() && (phase == Phase.TUN || members.isEmpty())) {
            phase = Phase.VORBEI;
        }
    }

    /** true, wenn es genau jetzt losgeht. */
    boolean tick(long now) {
        if (phase == Phase.SAMMELN) {
            long here = members.values().stream().filter(arrived -> arrived).count();
            boolean complete = here == members.size() && here >= deed.min() && (deed.pair() || now - since >= CALLING);
            if (complete || now - since >= PATIENCE && here >= deed.min()) {
                // Wer noch unterwegs ist, hat es verpasst
                members.values().removeIf(arrived -> !arrived);
                phase = Phase.TUN;
                since = now;
                happened = true;
                return true;
            }
            // Zu zweit wartet niemand lange auf eine Antwort
            if (now - since >= PATIENCE || deed.pair() && members.size() < 2 && now - since >= CALLING) {
                phase = Phase.VORBEI;
            }
        } else if (phase == Phase.TUN && now - since >= deed.ticks()) {
            phase = Phase.VORBEI;
        }
        return false;
    }

    void cancel() {
        phase = Phase.VORBEI;
    }

    /** Alles getan, bevor die Zeit um ist. */
    public void finish() {
        phase = Phase.VORBEI;
    }

    /** Bei Spielen: Ab jetzt ist diese Person dran. */
    public void turn(UUID id, long now) {
        turn = id;
        turnAt = now;
    }

    /** Wer dran ist, anfangs der Gastgeber. Geht der Letzte, übernimmt wieder der Gastgeber. */
    public UUID turn() {
        return turn != null && members.containsKey(turn) ? turn : host();
    }

    public long turnAt() {
        return Math.max(turnAt, since);
    }

    public Deed deed() {
        return deed;
    }

    public Point place() {
        return place;
    }

    public Phase phase() {
        return phase;
    }

    /** Kam zustande. */
    public boolean happened() {
        return happened;
    }

    public UUID host() {
        return members.isEmpty() ? null : members.keySet().iterator().next();
    }

    public List<UUID> members() {
        return List.copyOf(members.keySet());
    }

    public int index(UUID id) {
        return members().indexOf(id);
    }
}
