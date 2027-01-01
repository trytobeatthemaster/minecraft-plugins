package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;

/** Ein sichtbarer Gang. Fällt die Stelle aus, spielt der Bewohner den Rest wie bisher. */
public abstract class Work {

    final Point site;
    final Location stand;
    Runnable onStop;
    private boolean stopped;

    Work(Point site, Location stand) {
        this.site = site;
        this.stand = stand;
    }

    public int duration() {
        return 240;
    }

    public boolean tick(Stagehand hand, int elapsed) {
        return !stopped && loaded(stand) && hand.villager().getWorld() == stand.getWorld()
            && hand.villager().getLocation().distanceSquared(stand) <= 9 && step(hand, elapsed);
    }

    abstract boolean step(Stagehand hand, int elapsed);

    public final void stop() {
        if (!stopped) {
            stopped = true;
            onStop.run();
            end();
        }
    }

    void end() {
    }

    static boolean loaded(Location spot) {
        return spot.getWorld().isChunkLoaded(spot.getBlockX() >> 4, spot.getBlockZ() >> 4);
    }

    static boolean loaded(World world, int x, int z, int range) {
        for (int cx = x - range >> 4; cx <= x + range >> 4; cx++) {
            for (int cz = z - range >> 4; cz <= z + range >> 4; cz++) {
                if (!world.isChunkLoaded(cx, cz)) {
                    return false;
                }
            }
        }
        return true;
    }

    static void hit(Stagehand hand, Block block, Sound sound) {
        Location at = block.getLocation().add(0.5, 0.5, 0.5);
        hand.look(() -> at);
        World world = block.getWorld();
        world.spawnParticle(Particle.BLOCK, at, 12, 0.25, 0.25, 0.25, 0, block.getBlockData());
        world.playSound(at, sound, 0.6f, 1);
    }
}
