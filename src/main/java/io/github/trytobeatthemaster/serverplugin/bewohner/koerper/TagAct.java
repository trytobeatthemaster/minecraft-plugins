package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import java.util.Comparator;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Sound;

/** Fangen: Einer ist dran, wer berührt wird, ist der Nächste. */
final class TagAct extends GatherAct {

    private static final double TOUCH = 1.4;
    private static final double SCARED = 7;
    private static final double FIELD = 10;
    private static final int HEAD_START = 40;
    private static final double SPEED = 0.7;

    private UUID caughtBy;
    private Location escape;

    TagAct(Resident resident, Choice choice, Scene scene) {
        super(resident, choice, scene);
    }

    @Override
    void perform(int now) {
        Stagehand hand = resident.hand();
        Resident hunter = scene.residents().apply(gathering.turn());
        if (hunter == null) {
            hand.stand();
        } else if (hunter == resident) {
            hunt(hand, now);
        } else {
            flee(hand, hunter);
        }
    }

    private void hunt(Stagehand hand, int now) {
        Location here = resident.villager().getLocation();
        Resident prey = gathering.members().stream().filter(id -> !id.equals(resident.mind().id()))
            // Wer einen gerade gefangen hat, ist nicht gleich wieder dran
            .filter(id -> gathering.members().size() == 2 || !id.equals(caughtBy)).map(scene.residents()::apply)
            .filter(other -> other != null && other.villager().getWorld() == here.getWorld())
            .min(Comparator.comparingDouble(other -> other.villager().getLocation().distanceSquared(here))).orElse(null);
        if (prey == null) {
            return;
        }
        hand.lookAt(prey.villager());
        if (now - gathering.turnAt() < HEAD_START) {
            hand.stand();
            hand.hop();
        } else if (hand.approach(prey.villager().getLocation(), TOUCH, SPEED) == null) {
            gathering.turn(prey.mind().id(), now);
            prey.hand().sound(Sound.ENTITY_VILLAGER_NO, 0.4f, 1.5f);
            hand.sound(Sound.ENTITY_VILLAGER_CELEBRATE, 0.4f, 1.6f);
            hand.say(resident.mind().name(), "Du bist!");
        }
    }

    private void flee(Stagehand hand, Resident hunter) {
        caughtBy = gathering.turn();
        Location here = resident.villager().getLocation();
        Location danger = hunter.villager().getLocation();
        Location middle = resident.location(gathering.place());
        if (escape != null) {
            if (hand.approach(escape, 1.5, SPEED) == Body.Status.RUNNING) {
                return;
            }
            escape = null;
        } else if (danger.getWorld() == here.getWorld() && danger.distance(here) < SCARED) {
            double angle = Math.atan2(here.getZ() - danger.getZ(), here.getX() - danger.getX())
                + ThreadLocalRandom.current().nextDouble(-1, 1);
            Location spot = Stage.ground(here, here.getX() + 6 * Math.cos(angle), here.getZ() + 6 * Math.sin(angle), 2);
            // Am Rand des Platzes schlägt man einen Haken zurück zur Mitte
            escape = spot != null && spot.distance(middle) <= FIELD ? spot : middle;
            return;
        }
        hand.lookAt(hunter.villager());
        hand.pose(Pose.GERADEAUS);
        hand.stand();
    }
}
