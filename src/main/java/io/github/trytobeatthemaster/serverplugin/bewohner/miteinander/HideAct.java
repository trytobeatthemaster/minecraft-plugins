package io.github.trytobeatthemaster.serverplugin.bewohner.miteinander;

import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Reason;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Pose;
import io.github.trytobeatthemaster.serverplugin.kreaturen.Stage;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;

/**
 * Ein Kind versteckt sich wirklich und verrät sich durch Kichern. Endet gut, wenn der Richtige es findet. Sucht länger
 * niemand oder wird es Abend, kommt es von allein heraus.
 */
final class HideAct implements Body.Act {

    private static final double FOUND = 3.5;
    private static final double HEARD = 22;
    private static final int GIGGLE_TICKS = 6 * 20;
    private static final int TRIES = 14;
    /** Weiter weg sucht der Spieler nicht mehr */
    private static final double SOUGHT = 80;
    private static final int BORED_TICKS = 60 * 20;
    private static final double MIN = 12;
    private static final double MAX = 28;

    private final Kit kit;
    private final Resident child;
    private final UUID seeker;
    private Location spot;
    private boolean hidden;
    private int nextGiggle;
    private int soughtAt = Bukkit.getCurrentTick();

    /** @param around von hier aus sucht es sich ein Versteck */
    HideAct(Kit kit, Resident child, UUID seeker, Location around) {
        this.kit = kit;
        this.child = child;
        this.seeker = seeker;
        spot = choose(around);
    }

    /** Am liebsten dort, wo etwas daneben steht: hinter Bäumen, an Wänden, in Ecken. */
    private Location choose(Location around) {
        Location best = null;
        int bestCover = -1;
        for (int i = 0; i < TRIES; i++) {
            double angle = kit.random().nextDouble() * 2 * Math.PI;
            double far = MIN + kit.random().nextDouble() * (MAX - MIN);
            Location found = Stage.ground(around, around.getX() + Math.cos(angle) * far, around.getZ() + Math.sin(angle) * far, 5);
            int cover = found == null ? -1 : cover(found.getBlock());
            if (cover > bestCover) {
                best = found;
                bestCover = cover;
            }
        }
        return best;
    }

    private static int cover(Block block) {
        int cover = 0;
        for (BlockFace face : new BlockFace[] {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
            cover += block.getRelative(face).isSolid() ? 1 : 0;
        }
        return cover;
    }

    @Override
    public Body.Status tick() {
        Villager villager = child.villager();
        Player player = kit.playing(seeker);
        double distance = player == null ? Double.POSITIVE_INFINITY : Kit.distance(child, player);
        if (hidden && distance <= FOUND && villager.hasLineOfSight(player)) {
            return Body.Status.DONE;
        }
        int now = Bukkit.getCurrentTick();
        if (distance <= SOUGHT) {
            soughtAt = now;
        }
        if (now - soughtAt > BORED_TICKS || villager.getWorld().getTime() >= Company.BEDTIME) {
            return Body.Status.failed(Reason.TIME_UP);
        }
        if (!hidden) {
            hidden = spot == null || switch (child.hand().walk(spot, 1.2, Stagehand.HURRY)) {
                case RUNNING -> false;
                // Kommt es nicht hin, versteckt es sich eben hier
                case THERE, STUCK, UNREACHABLE -> true;
            };
            return Body.Status.RUNNING;
        }
        child.hand().stand();
        child.hand().pose(Pose.RUNTER);
        if (distance <= HEARD && now >= nextGiggle) {
            nextGiggle = now + GIGGLE_TICKS;
            child.hand().sound(Sound.ENTITY_VILLAGER_CELEBRATE, 0.9f, 1.9f);
            villager.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, villager.getLocation().add(0, 1.4, 0), 6, 0.3, 0.4, 0.3, 0);
            kit.murmur(child, "kind.kichern", player);
        }
        return Body.Status.RUNNING;
    }
}
