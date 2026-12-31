package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

/** Rauch, Flamme und Klänge. Alles leise und klein, damit es auch in einem vollen Raum nicht stört. */
final class Smoke {

    private static final int RING_PARTS = 16;
    private static final double COUGH_EVERY = 10;

    private Smoke() {
    }

    /** Ein Tick Ausatmen, am Anfang kräftig, am Ende nur noch ein Rest. */
    static void exhale(World world, Head head, float progress) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        float force = 1 - progress;
        int count = force > 0.6f ? 3 : force > 0.25f ? 2 : random.nextInt(2);
        for (int i = 0; i < count; i++) {
            Vector way = head.turn((float) random.nextGaussian() * 0.12f, (float) random.nextGaussian() * 0.1f, 1)
                .multiply(0.03 + 0.07 * force * random.nextDouble(0.7, 1.1));
            puff(world, head.mouth(), way);
        }
    }

    /** Ein Rauchring, der langsam größer wird. */
    static void ring(World world, Head head) {
        for (int i = 0; i < RING_PARTS; i++) {
            double angle = 2 * Math.PI * i / RING_PARTS;
            float left = (float) Math.cos(angle);
            float up = (float) Math.sin(angle);
            Vector start = head.point(left * 0.07f, 0.07f + up * 0.07f, 0.45f);
            puff(world, start, head.turn(left * 0.014f, up * 0.014f, 0.055f));
        }
        sound(world, head, Sound.BLOCK_BUBBLE_COLUMN_BUBBLE_POP, 0.25f, 0.7f);
    }

    private static void puff(World world, Vector at, Vector way) {
        // Anzahl 0 heißt: genau eins, das in diese Richtung fliegt
        world.spawnParticle(Particle.WHITE_SMOKE, at.getX(), at.getY(), at.getZ(), 0, way.getX(), way.getY(), way.getZ(), 1);
    }

    /** Feiner Faden von der Glut. */
    static void wisp(World world, Vector tip) {
        puff(world, tip, new Vector(0, 0.012, 0));
    }

    static void flame(World world, Vector tip) {
        world.spawnParticle(Particle.SMALL_FLAME, tip.getX(), tip.getY(), tip.getZ(), 0, 0, 0, 0, 0);
    }

    /** Husten: stoßweise, ticks ab Beginn. */
    static void cough(World world, Head head, int ticks) {
        coughSilently(world, head, ticks);
        if (ticks % COUGH_EVERY == 0) {
            sound(world, head, Sound.ENTITY_PANDA_PRE_SNEEZE, 0.5f, 0.75f + 0.1f * (ticks / 10));
        }
    }

    /** Nur der Rauch, wenn das Husten schon in der Stimme steckt. */
    static void coughSilently(World world, Head head, int ticks) {
        if (ticks % COUGH_EVERY != 0) {
            return;
        }
        for (int i = 0; i < 4; i++) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            puff(world, head.mouth(), head.turn((float) random.nextGaussian() * 0.03f, 0, 0.08f));
        }
    }

    static void strike(World world, Head head) {
        sound(world, head, Sound.ITEM_FLINTANDSTEEL_USE, 0.4f, 1.3f);
    }

    static void inhale(World world, Head head) {
        sound(world, head, Sound.BLOCK_CAMPFIRE_CRACKLE, 0.3f, 1.6f);
    }

    static void blow(World world, Head head) {
        sound(world, head, Sound.ENTITY_PLAYER_BREATH, 0.25f, 0.6f);
    }

    static void stamp(LivingEntity figure, Vector at) {
        World world = figure.getWorld();
        Location spot = at.toLocation(world);
        world.playSound(spot, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.NEUTRAL, 0.12f, 1.7f);
        world.playSound(spot, Sound.BLOCK_GRAVEL_STEP, SoundCategory.NEUTRAL, 0.4f, 0.9f);
        wisp(world, at);
    }

    private static void sound(World world, Head head, Sound sound, float volume, float pitch) {
        world.playSound(head.mouth().toLocation(world), sound, SoundCategory.NEUTRAL, volume, pitch);
    }
}
