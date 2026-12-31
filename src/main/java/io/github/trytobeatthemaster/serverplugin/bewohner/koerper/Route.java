package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand.Walk;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Director;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;

/**
 * Ein Weg, der nicht beim ersten Hindernis aufgibt: weite Strecken in Etappen, vor einer Sackgasse kurz umsehen, dann
 * außen herum.
 */
public final class Route {

    /** Weiter als das findet eine einzelne Wegsuche schlecht. */
    private static final double LEG = 36;
    private static final double LEG_LENGTH = 26;
    private static final double LEG_REACHED = 3;
    /**
     * Umwege nacheinander: 0 dasselbe noch einmal, sonst zur einen oder zur anderen Seite. Erst ein Stück an der Wand
     * entlang, dann den ganzen Weg zurück und auf der anderen Seite ebenso weit.
     */
    private static final int[] DETOURS = {0, 1, 1, -1, -1, -1, -1};
    /** Quer zum Ziel und etwas zurück, sonst läge der Umweg hinter der Wand */
    private static final double DETOUR_TURN = 1.75;
    private static final double DETOUR_LENGTH = 12;
    private static final double PROGRESS = 8;
    private static final int THINK_TICKS = 25;
    /** Steht das Ziel in einer Wand oder auf einem Tisch, reicht davor */
    private static final double BESIDE = 2.5;
    /** Ab diesem Höhenunterschied ist er ein Stockwerk zu tief und nicht da */
    private static final double STOREY = 3;
    private static final double EXACT = 0.3;

    private final Stagehand hand;
    private Location goal;
    /** Zwischenziel, null auf direktem Weg */
    private Location via;
    /** Kleinster Abstand zum Ziel, bei dem es nicht weiterging */
    private double failedAt = Double.MAX_VALUE;
    private final int side = ThreadLocalRandom.current().nextBoolean() ? 1 : -1;
    private int tries;
    private int thinkUntil;

    public Route(Stagehand hand) {
        this.hand = hand;
    }

    /** In jedem Takt aufrufen. Das Ziel darf sich bewegen. UNREACHABLE erst, wenn auch die Umwege nichts brachten. */
    public Walk walk(Location goal, double near, double speed) {
        Location here = hand.villager().getLocation();
        if (goal.getWorld() != here.getWorld()) {
            return Walk.UNREACHABLE;
        }
        if (this.goal == null || this.goal.distanceSquared(goal) > PROGRESS * PROGRESS) {
            restart();
            this.goal = goal.clone();
        }
        double distance = Director.flatDistance(here, goal);
        boolean level = Math.abs(goal.getY() - here.getY()) < STOREY;
        if (distance <= near && level) {
            restart();
            return hand.walk(goal, near, speed);
        }
        int now = Bukkit.getCurrentTick();
        if (now < thinkUntil) {
            hand.stand();
            hand.pose(Pose.UMSCHAUEN);
            return Walk.RUNNING;
        }
        if (via == null && distance > LEG) {
            via = legTowards(goal, here, distance);
        }
        if (tries > 0 && distance < failedAt - PROGRESS / 2) {
            // Der Umweg hat ihn wirklich näher gebracht
            tries = 0;
            failedAt = Double.MAX_VALUE;
        }
        return switch (hand.walk(via == null ? goal : via, via == null ? level ? near : EXACT : LEG_REACHED, speed)) {
            case RUNNING -> Walk.RUNNING;
            case THERE -> {
                boolean arrived = via == null;
                via = null;
                yield arrived ? Walk.THERE : Walk.RUNNING;
            }
            case STUCK, UNREACHABLE -> rethink(goal, here, distance <= near + BESIDE, level, distance, now);
        };
    }

    public void restart() {
        goal = null;
        via = null;
        tries = 0;
        failedAt = Double.MAX_VALUE;
        thinkUntil = 0;
    }

    private Walk rethink(Location goal, Location here, boolean beside, boolean level, double distance, int now) {
        hand.stand();
        if (beside && level) {
            restart();
            return Walk.THERE;
        }
        // Genau darüber oder darunter hilft kein Umweg, eine Treppe hätte die Wegsuche gefunden
        if (tries == DETOURS.length || beside && tries > 0) {
            restart();
            return Walk.UNREACHABLE;
        }
        int turn = side * DETOURS[tries++];
        failedAt = Math.min(failedAt, distance);
        thinkUntil = now + THINK_TICKS;
        via = null;
        if (turn != 0) {
            double angle = Math.atan2(goal.getZ() - here.getZ(), goal.getX() - here.getX()) + turn * DETOUR_TURN;
            via = Stage.ground(here, here.getX() + Math.cos(angle) * DETOUR_LENGTH, here.getZ() + Math.sin(angle) * DETOUR_LENGTH, 6);
        }
        return Walk.RUNNING;
    }

    /** null, wenn es dort keinen Boden gibt oder nichts geladen ist. Dann muss es der direkte Weg tun. */
    private static Location legTowards(Location goal, Location here, double distance) {
        for (double length = LEG_LENGTH; length > 10; length -= 8) {
            double share = length / distance;
            Location spot = Stage.ground(here, here.getX() + (goal.getX() - here.getX()) * share,
                here.getZ() + (goal.getZ() - here.getZ()) * share, 10);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }
}
