package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

/** Ein Kind trippelt jemandem hinterher und tut unschuldig, sobald man sich umdreht. */
final class TrailAct implements Body.Act {

    private static final double SPEED = 0.6;
    private static final double LEASH = 24;
    /** Ungefähr das, was man auf dem Bildschirm sieht */
    private static final double IN_SIGHT = 0.75;

    private final Resident child;
    private final Choice choice;
    private final Scene scene;
    private final Stagehand hand;
    private final LivingEntity leader;
    private final Location start;
    private final int until;
    private boolean spoken;

    TrailAct(Resident child, Choice choice, Scene scene) {
        this.child = child;
        this.choice = choice;
        this.scene = scene;
        hand = child.hand();
        leader = Sights.visitor(child).orElse(null);
        start = child.villager().getLocation();
        until = Bukkit.getCurrentTick() + choice.deed().ticks();
    }

    @Override
    public Body.Status tick() {
        Location here = child.villager().getLocation();
        if (leader == null || !leader.isValid() || leader.getWorld() != here.getWorld()) {
            return Body.Status.failed(Reason.TARGET_GONE);
        }
        if (Bukkit.getCurrentTick() >= until || here.distance(start) > LEASH || leader.getLocation().distance(here) > LEASH) {
            return Body.Status.DONE;
        }
        if (watched(here)) {
            hand.stand();
            hand.look(null);
            hand.pose(Pose.HOCH);
            if (!spoken) {
                spoken = true;
                scene.voice().line(child.mind(), choice.deed()).ifPresent(line -> hand.say(child.mind().name(), line));
            }
            return Body.Status.RUNNING;
        }
        hand.pose(Pose.GERADEAUS);
        hand.lookAt(leader);
        Body.Status way = hand.approach(leader.getLocation(), 3, SPEED);
        // Wer fliegt oder springt, ist nur kurz unerreichbar
        return way == null || !way.finished() ? Body.Status.RUNNING : Body.Status.DONE;
    }

    private boolean watched(Location here) {
        Vector toChild = here.toVector().subtract(leader.getLocation().toVector()).setY(0);
        Vector view = leader.getLocation().getDirection().setY(0);
        return leader instanceof org.bukkit.entity.Player && toChild.lengthSquared() > 0.01 && view.lengthSquared() > 0.01
            && toChild.normalize().dot(view.normalize()) > IN_SIGHT;
    }
}
