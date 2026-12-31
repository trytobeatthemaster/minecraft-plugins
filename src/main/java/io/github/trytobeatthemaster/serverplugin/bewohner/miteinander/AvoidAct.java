package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

/** Geht jemandem aus dem Weg und schaut dann aus sicherem Abstand zurück. */
final class AvoidAct implements Body.Act {

    private static final double STEP = 7;
    private static final int LOOK_TICKS = 50;
    private static final int LONGEST = 8 * 20;

    private final Resident resident;
    private final LivingEntity from;
    private final double speed;
    private final Location goal;
    private final int begun = Bukkit.getCurrentTick();
    private int since = -1;

    AvoidAct(Resident resident, LivingEntity from, double speed) {
        this.resident = resident;
        this.from = from;
        this.speed = speed;
        Location here = resident.villager().getLocation();
        Vector away = here.toVector().subtract(from.getLocation().toVector()).setY(0);
        away = away.lengthSquared() < 0.01 ? new Vector(1, 0, 0) : away.normalize();
        Location found = null;
        // Steht dort eine Wand, dann eben schräg vorbei
        for (double turn : new double[] {0, 0.7, -0.7, 1.3, -1.3}) {
            Vector way = away.clone().rotateAroundY(turn).multiply(STEP);
            found = found != null ? found : Stage.ground(here, here.getX() + way.getX(), here.getZ() + way.getZ(), 3);
        }
        goal = found;
    }

    @Override
    public Body.Status tick() {
        int now = Bukkit.getCurrentTick();
        Stagehand hand = resident.hand();
        if (since < 0) {
            if (goal != null && now - begun < LONGEST && hand.walk(goal, 1.5, speed) == Stagehand.Walk.RUNNING) {
                return Body.Status.RUNNING;
            }
            since = now;
        }
        hand.stand();
        hand.lookAt(from);
        return now - since >= LOOK_TICKS ? Body.Status.DONE : Body.Status.RUNNING;
    }
}
