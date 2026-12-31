package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.util.Vector;

/** Verstecken: Der Gastgeber zählt und sucht dann der Reihe nach. Kichern verrät die anderen, auch Spielern. */
final class HideAct extends GatherAct {

    private static final int COUNTING = 10 * 20;
    private static final int GIGGLE = 60;
    private static final int TRIES = 30;
    private static final double SPEED = 0.7;

    /** Beim Suchenden: wen er schon hat */
    private final Set<UUID> found = new HashSet<>();
    private Location hideout;
    private int tries;
    private boolean hidden;
    private boolean caught;
    private boolean called;
    private int giggleAt;

    HideAct(Resident resident, Choice choice, Scene scene) {
        super(resident, choice, scene);
    }

    @Override
    void perform(int now) {
        if (resident.mind().id().equals(gathering.host())) {
            seek(now);
        } else {
            hide(now);
        }
    }

    private void seek(int now) {
        Stagehand hand = resident.hand();
        if (now - gathering.turnAt() < COUNTING) {
            hand.look(null);
            hand.pose(Pose.RUNTER);
            hand.stand();
            return;
        }
        if (!called) {
            called = true;
            hand.pose(Pose.GERADEAUS);
            hand.say(resident.mind().name(), "Neun, zehn, ich komme!");
        }
        Resident next = gathering.members().stream().filter(id -> !id.equals(resident.mind().id()) && !found.contains(id))
            .map(scene.residents()::apply).filter(other -> other != null
                && other.villager().getWorld() == resident.villager().getWorld()).findFirst().orElse(null);
        if (next == null) {
            gathering.finish();
            return;
        }
        hand.lookAt(next.villager());
        Body.Status way = hand.approach(next.villager().getLocation(), 2, Stagehand.STROLL);
        if (way == null) {
            found.add(next.mind().id());
            hand.say(resident.mind().name(), "Gefunden! " + next.mind().name() + " hat gekichert.");
            hand.sound(Sound.ENTITY_VILLAGER_YES, 0.5f, 1.4f);
        } else if (way.finished()) {
            // So gut war noch nie einer versteckt
            found.add(next.mind().id());
        }
    }

    private void hide(int now) {
        Stagehand hand = resident.hand();
        Resident seeker = scene.residents().apply(gathering.host());
        if (seeker == null) {
            return;
        }
        if (caught || hidden && now - gathering.turnAt() > COUNTING
            && seeker.villager().getLocation().distance(resident.villager().getLocation()) < 2.6) {
            caught = true;
            hand.lookAt(seeker.villager());
            hand.pose(Pose.GERADEAUS);
            hand.approach(seeker.villager().getLocation(), 3, Stagehand.STROLL);
            return;
        }
        if (hideout == null) {
            search();
        } else if (!hidden) {
            hidden = hand.approach(hideout, 1, SPEED) != Body.Status.RUNNING;
        } else {
            hand.stand();
            hand.pose(Pose.RUNTER);
            if (now >= giggleAt) {
                giggleAt = now + GIGGLE + ThreadLocalRandom.current().nextInt(GIGGLE);
                hand.particles(Particle.NOTE, 1, resident.villager().getEyeLocation().add(0, 0.6, 0));
                hand.sound(Sound.ENTITY_VILLAGER_CELEBRATE, 0.25f, 1.9f);
            }
        }
    }

    /** Ein Platz, den man von der Mitte aus nicht sieht. Findet sich keiner, tut es der letzte. */
    private void search() {
        Location middle = resident.location(gathering.place());
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double angle = random.nextDouble(2 * Math.PI);
        double distance = random.nextDouble(6, 14);
        Location spot = Stage.ground(middle, middle.getX() + distance * Math.cos(angle), middle.getZ() + distance * Math.sin(angle), 3);
        if (spot == null) {
            return;
        }
        Vector way = spot.toVector().subtract(middle.toVector());
        boolean covered = middle.getWorld().rayTraceBlocks(middle.clone().add(0, 1, 0), way, way.length(),
            FluidCollisionMode.NEVER, true) != null;
        if (covered || ++tries >= TRIES) {
            hideout = spot;
        }
    }
}
