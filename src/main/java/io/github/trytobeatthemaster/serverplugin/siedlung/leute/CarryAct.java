package io.github.trytobeatthemaster.serverplugin.siedlung.leute;

import io.github.trytobeatthemaster.serverplugin.auftrag.Action;
import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import io.github.trytobeatthemaster.serverplugin.auftrag.Spot;
import io.github.trytobeatthemaster.serverplugin.auftrag.Target;
import io.github.trytobeatthemaster.serverplugin.bewohner.Labour;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Route;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import io.github.trytobeatthemaster.serverplugin.siedlung.sammeln.Gathering;
import io.github.trytobeatthemaster.serverplugin.siedlung.sammeln.Work;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.World;

/** Sammelt sichtbar etwas ein oder trägt es zum Lager und legt es ab. Die Vorräte rechnet nur der Ort am Morgen. */
final class CarryAct implements Body.Act {

    /** Sammeln und Bringen für alle Bewohner. */
    static final Labour LABOUR = labour(null);

    static Labour labour(Gathering gathering) {
        return new Labour() {
            @Override
            public Set<Skill> skills() {
                return Set.of(Skill.COLLECT, Skill.BRING);
            }

            @Override
            public Body.Act begin(Action action, Resident resident) {
                return switch (action) {
                    case Action.Collect(String what, int amount, Target around) -> of(resident, what, around, true, gathering);
                    case Action.Bring(String what, int amount, Target to) -> of(resident, what, to, false, null);
                    default -> null;
                };
            }
        };
    }

    private static final double NEAR = 1.6;
    private static final int SPREAD = 3;
    private static final int WORK_TICKS = 11 * 20;
    private static final int DROP_TICKS = 2 * 20;
    private static final int SOUND_TICKS = 34;

    private final Resident resident;
    private final Stagehand hand;
    private final Route route;
    private final boolean collects;
    private final Location goal;
    private final Material tool;
    private final Material load;
    private final Sound sound;
    private Work job;
    private int started;
    private int doneAt = -1;
    private int soundAt;

    private CarryAct(Resident resident, Chore chore, Location goal, boolean collects, Work job) {
        this.job = job;
        this.resident = resident;
        this.goal = goal;
        this.collects = collects;
        hand = resident.hand();
        route = new Route(hand);
        tool = Material.matchMaterial(chore.tool());
        load = Material.matchMaterial(chore.load());
        sound = Registry.SOUNDS.get(NamespacedKey.minecraft(chore.sound()));
    }

    /** null, wenn es das nicht gibt oder der Ort nicht feststeht. */
    private static CarryAct of(Resident resident, String what, Target target, boolean collects, Gathering gathering) {
        Chore chore = Chore.of(what);
        if (chore == null || !(target instanceof Target.Place(String label, Spot spot))) {
            return null;
        }
        World world = Bukkit.getWorld(spot.world());
        if (world == null || world != resident.villager().getWorld()) {
            return null;
        }
        Location middle = new Location(world, spot.x(), spot.y(), spot.z());
        Work job = gathering == null ? null : gathering.reserved(resident.mind().id(), middle);
        return new CarryAct(resident, chore, job == null ? place(middle, collects) : middle, collects, job);
    }

    /** Bei der Arbeit steht nicht jeder am selben Fleck. */
    private static Location place(Location middle, boolean collects) {
        if (collects) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            for (int i = 0; i < 4; i++) {
                Location spot = Stage.ground(middle, middle.getX() + random.nextInt(-SPREAD, SPREAD + 1),
                    middle.getZ() + random.nextInt(-SPREAD, SPREAD + 1), 2);
                if (spot != null) {
                    return spot;
                }
            }
        }
        return middle;
    }

    @Override
    public Body.Status tick() {
        // Zur Arbeit kommt auch, wer noch weit weg ist
        if (!resident.near() && job == null) {
            return Body.Status.DONE;
        }
        int now = Bukkit.getCurrentTick();
        if (doneAt < 0) {
            hand.hold(collects ? tool : load);
            return switch (route.walk(goal, job == null ? NEAR : 0.65, Stagehand.STROLL)) {
                case RUNNING -> Body.Status.RUNNING;
                case THERE -> {
                    started = now;
                    doneAt = now + (job != null ? job.duration() : collects ? WORK_TICKS + resident.mind().id().hashCode() % 40 : DROP_TICKS);
                    hand.stand();
                    hand.pose(job == null ? Pose.RUNTER : Pose.GERADEAUS);
                    yield Body.Status.RUNNING;
                }
                case STUCK, UNREACHABLE -> {
                    if (job == null) {
                        yield Body.Status.failed(Reason.UNREACHABLE);
                    }
                    pretend();
                    doneAt = now + WORK_TICKS;
                    yield Body.Status.RUNNING;
                }
            };
        }
        hand.stand();
        if (now < doneAt) {
            work(now);
            return Body.Status.RUNNING;
        }
        if (!collects) {
            hand.sound(Sound.BLOCK_BARREL_CLOSE, 0.4f, 1);
        }
        return Body.Status.DONE;
    }

    private void work(int now) {
        hand.hold(collects ? tool : load);
        if (job != null) {
            if (job.tick(hand, now - started)) {
                return;
            }
            pretend();
        }
        if (collects && now >= soundAt) {
            soundAt = now + SOUND_TICKS + now % 11;
            if (sound != null) {
                hand.sound(sound, 0.35f, 0.9f + now % 5 * 0.05f);
            }
            hand.particles(Particle.ITEM, 4);
        }
    }

    private void pretend() {
        job.stop();
        job = null;
        hand.look(null);
        hand.pose(Pose.RUNTER);
    }

    @Override
    public void stop() {
        if (job != null) {
            job.stop();
        }
        hand.hold(null);
        hand.pose(Pose.GERADEAUS);
    }
}
