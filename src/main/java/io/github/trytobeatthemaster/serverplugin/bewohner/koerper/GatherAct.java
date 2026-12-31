package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Choice;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Gathering;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;

/**
 * Treffen zu zweit oder in der Runde: hinkommen, warten, mitmachen, einzeln wieder gehen. Spiele überschreiben nur
 * {@link #perform}.
 */
class GatherAct implements Body.Act {

    private static final double PAIR_NEAR = 2.2;
    private static final double SEAT_NEAR = 1.4;
    private static final double RADIUS = 2.6;

    final Resident resident;
    final Gathering gathering;
    final Scene scene;
    final Performance performance;
    private final boolean host;
    private Location seat;
    private boolean there;
    private boolean called;
    private int leaveAt = -1;

    GatherAct(Resident resident, Choice choice, Scene scene) {
        this.resident = resident;
        this.scene = scene;
        gathering = choice.gathering();
        performance = new Performance(resident.hand(), choice.deed().show(resident.mind()));
        host = resident.mind().id().equals(gathering.host());
    }

    @Override
    public Body.Status tick() {
        Stagehand hand = resident.hand();
        if (gathering.phase() == Gathering.Phase.VORBEI) {
            return leave();
        }
        if (!there) {
            Location goal = goal();
            if (host) {
                performance.carry();
            }
            Body.Status way = goal == null ? null
                : hand.approach(goal, gathering.deed().pair() ? PAIR_NEAR : SEAT_NEAR, Stagehand.STROLL);
            if (way != null) {
                return way;
            }
            there = true;
            hand.stand();
            gathering.arrived(resident.mind().id());
        }
        if (gathering.phase() == Gathering.Phase.TUN) {
            perform(Bukkit.getCurrentTick());
            return Body.Status.RUNNING;
        }
        lookAround();
        if (host && !called && !gathering.deed().pair()) {
            called = true;
            scene.voice().line(resident.mind(), gathering.deed())
                .ifPresent(line -> hand.say(resident.mind().name(), line));
        }
        return Body.Status.RUNNING;
    }

    /** Solange das Treffen läuft. */
    void perform(int now) {
        lookAround();
        performance.tick();
    }

    /** null: Er bleibt, wo er ist, der andere kommt zu ihm. */
    private Location goal() {
        if (gathering.deed().pair()) {
            Resident other = host ? partner() : null;
            return other == null ? null : other.villager().getLocation();
        }
        if (seat == null) {
            double angle = 2 * Math.PI * gathering.index(resident.mind().id()) / gathering.deed().max();
            Location middle = resident.location(gathering.place());
            seat = Stage.ground(middle, middle.getX() + RADIUS * Math.cos(angle), middle.getZ() + RADIUS * Math.sin(angle), 3);
            seat = seat == null ? middle : seat;
        }
        return seat;
    }

    final void lookAround() {
        UUID speaker = scene.talks().speaker(gathering);
        Resident other = speaker == null || speaker.equals(resident.mind().id()) ? partner() : scene.residents().apply(speaker);
        if (other != null) {
            resident.hand().lookAt(other.villager());
        }
    }

    /** Zu zweit der andere, in der Runde einfach der Nächste. */
    final Resident partner() {
        for (UUID id : gathering.members()) {
            if (!id.equals(resident.mind().id())) {
                return scene.residents().apply(id);
            }
        }
        return null;
    }

    private Body.Status leave() {
        if (!gathering.happened()) {
            return Body.Status.failed(Reason.TARGET_GONE);
        }
        int now = Bukkit.getCurrentTick();
        if (leaveAt < 0) {
            leaveAt = now + ThreadLocalRandom.current().nextInt(20, 100);
            resident.hand().stand();
            resident.hand().hold(null);
            resident.hand().pose(Pose.GERADEAUS);
        }
        return now >= leaveAt ? Body.Status.DONE : Body.Status.RUNNING;
    }
}
