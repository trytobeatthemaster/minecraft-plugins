package io.github.trytobeatthemaster.serverplugin.rennen;

import java.util.Comparator;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;

/** Ein Teilnehmer mit seinem Stand im Rennen. Bei Computergegnern ist player null. */
class Racer {

    /** Wer im Ziel ist, liegt vorn, sortiert nach gewerteter Zeit. Danach zählt die Strecke. */
    static final Comparator<Racer> ORDER = Comparator
        .comparing((Racer racer) -> !racer.isFinished())
        .thenComparing((a, b) -> a.isFinished()
            ? Integer.compare(a.finalTicks(), b.finalTicks())
            : Double.compare(b.progress, a.progress));

    final Player player;
    final String name;
    Scoreboard previousBoard;
    BossBar bar;
    /** Gefahrene Blöcke seit der Startlinie. Rückwärts zählt wieder herunter, Abkürzen bringt also nichts. */
    double progress;
    Track.Spot spot;
    int lap;
    int place = 1;
    int finishTicks = -1;
    int backwards;

    Racer(Player player, String name) {
        this.player = player;
        this.name = name;
    }

    void placeAt(Track track, double newProgress) {
        progress = newProgress;
        Track.Point point = track.point(newProgress, 0);
        spot = track.locate(point.x(), point.z(), track.wrap((int) Math.round(newProgress)));
    }

    void moveTo(Track track, Track.Spot now) {
        double moved = track.delta(spot.s(), now.s());
        progress += moved;
        spot = now;
        backwards = moved < -0.05 ? backwards + 1 : moved > 0.05 ? 0 : backwards;
    }

    boolean isHuman() {
        return player != null;
    }

    boolean isFinished() {
        return finishTicks >= 0;
    }

    int finalTicks() {
        return finishTicks - bonusTicks();
    }

    /** Zeitgutschrift in Ticks. */
    int bonusTicks() {
        return 0;
    }
}
