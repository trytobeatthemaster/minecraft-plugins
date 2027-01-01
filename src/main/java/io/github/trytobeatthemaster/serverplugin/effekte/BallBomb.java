package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * Kugelbombe: liegt mit brennender Lunte da, zählt von 10 herunter und geht dann als riesiges Feuerwerk hoch.
 * In einem Haus füllt sie den Raum mit Funken und schießt zusätzlich Raketen über das Dach. Kaputt geht nichts.
 */
final class BallBomb extends Effect {

    private static final int COUNT = 10;
    private static final int SECOND = 20;
    private static final int BANG = COUNT * SECOND;
    private static final int AFTERGLOW_TICKS = 200;
    private static final int LINGER_TICKS = 60;
    private static final double MIDDLE = 0.45;
    private static final double REACH = 20;
    /** Abstand zu Wänden, damit die Funken nicht im Block starten. */
    private static final double WALL_GAP = 0.6;
    private static final double MAX_DROP = 16;
    /** Der Knall kommt in Wellen: Alles in einem Tick wären mehr Funken, als ein Client auf einmal zeigt. */
    private static final int WAVES = 8;
    private static final int WAVE_TICKS = 5;
    /** Eine Rakete wird zur Seite mit jedem Tick um diesen Faktor schneller. */
    private static final double ROCKET_PUSH = 1.15;
    private static final double SKY_WIDTH = 40;
    private static final Color[] FLASHES = {Color.WHITE, Color.YELLOW, Color.AQUA, Color.FUCHSIA, Color.LIME};

    private final Location middle;
    private TextDisplay number;

    BallBomb(Stage stage) {
        super(stage);
        middle = stage.at(0, MIDDLE, 0);
    }

    /** Der Boden unter diesem Punkt, damit die Bombe nie in der Luft hängt. */
    static Location floorBelow(Location spot) {
        RayTraceResult hit = spot.getWorld().rayTraceBlocks(spot, new Vector(0, -1, 0), MAX_DROP,
            FluidCollisionMode.NEVER, true);
        Location floor = spot.clone();
        if (hit != null) {
            floor.setY(hit.getHitPosition().getY());
        }
        return floor;
    }

    private void build() {
        Location base = stage.at(0, 0, 0);
        // Drei gekreuzte Quader und ein Kern wirken zusammen rund
        box(base, Material.RED_CONCRETE, 0, MIDDLE, 0, 0.72, 0.72, 0.72, 0);
        box(base, Material.RED_CONCRETE, 0, MIDDLE, 0, 0.9, 0.5, 0.5, 0);
        box(base, Material.RED_CONCRETE, 0, MIDDLE, 0, 0.5, 0.9, 0.5, 0);
        box(base, Material.RED_CONCRETE, 0, MIDDLE, 0, 0.5, 0.5, 0.9, 0);
        box(base, Material.GOLD_BLOCK, 0, MIDDLE, 0, 0.76, 0.14, 0.76, 0);
        box(base, Material.BLACK_CONCRETE, 0, 0.94, 0, 0.22, 0.1, 0.22, 0);
        box(base, Material.WHITE_WOOL, 0, 1.06, 0, 0.06, 0.2, 0.06, 0);
        number = label(stage.at(0, 1.5, 0));
        sound(middle, Sound.ENTITY_TNT_PRIMED, 2, 0.8);
    }

    @Override
    protected boolean tick(int tick) {
        if (tick == 0) {
            build();
        }
        if (tick < BANG) {
            countDown(tick);
            return true;
        }
        int time = tick - BANG;
        if (time == 0) {
            super.end(); // Kugel und Zahl sind weg
        }
        if (time < WAVES * WAVE_TICKS && time % WAVE_TICKS == 0) {
            explode(time / WAVE_TICKS);
        }
        int last = time - AFTERGLOW_TICKS;
        if (time > 0 && last < 0) {
            glow(time);
        } else if (last >= 0 && last < WAVES * WAVE_TICKS && last % WAVE_TICKS == 0) {
            finish(last / WAVE_TICKS);
        }
        return last < WAVES * WAVE_TICKS + LINGER_TICKS;
    }

    private void countDown(int tick) {
        int left = COUNT - tick / SECOND;
        Location fuse = stage.at(0, 1.18, 0);
        puff(Particle.FIREWORK, fuse, 1, 0.02, 0.04);
        if (tick % 4 == 0) {
            puff(Particle.SMOKE, fuse, 2, 0.03, 0.01);
        }
        if (tick % SECOND == 0) {
            boolean last = left <= 3;
            number.text(Component.text(left, last ? NamedTextColor.RED : left <= 6 ? NamedTextColor.GOLD : NamedTextColor.YELLOW,
                TextDecoration.BOLD));
            scale(number, last ? 6 : 4);
            sound(middle, Sound.BLOCK_NOTE_BLOCK_PLING, 3, 0.7 + (COUNT - left) * 0.12);
            puff(Particle.FIREWORK, middle, last ? 30 : 10, 0.3, 0.12);
        } else if (left <= 3 && tick % (SECOND / 4) == 0) {
            sound(middle, Sound.BLOCK_NOTE_BLOCK_HAT, 2, 1.8);
        }
    }

    /** Eine Druckwelle des großen Knalls, jede greift weiter als die vorige. */
    private void explode(int wave) {
        if (wave % 4 == 0) {
            for (Color color : FLASHES) {
                colored(Particle.FLASH, middle, 1, 1, color);
            }
        }
        puff(Particle.EXPLOSION_EMITTER, wave == 0 ? middle : inside(), 1, 0, 0);
        sound(middle, Sound.ENTITY_GENERIC_EXPLODE, 12, 0.5 + wave * 0.05);
        sound(middle, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 12, 0.6);
        // END_ROD fliegt durch Wände, so sieht man die Kugel auch von draußen
        double size = 16 + wave * 2;
        FireworkShow.sphere(middle, Particle.END_ROD, 260, size);
        FireworkShow.sphere(middle, Particle.END_ROD, 120, size / 2);
        puff(Particle.FIREWORK, middle, 400, 0.3, 0.5 + wave * 0.07);
        for (int i = 0; i < 12; i++) {
            burst();
        }
        for (int i = 0; i < 8; i++) {
            skyRocket((i + wave / 2.0) * Math.PI / 4, 12 + wave * 4, 22 + wave * 3);
        }
    }

    /** Nach dem großen Knall prasselt es noch zehn Sekunden weiter. */
    private void glow(int time) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        burst();
        if (time % 4 == 0) {
            for (int i = 0; i < 4; i++) {
                puff(Particle.FIREWORK, inside(), 40, 0.2, 0.25);
            }
        }
        if (time % 5 == 0) {
            for (int i = 0; i < 4; i++) {
                skyRocket(random.nextDouble(2 * Math.PI), random.nextDouble(SKY_WIDTH), random.nextInt(20, 46));
            }
        }
        if (time % 10 == 0) {
            sound(middle, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 8, random.nextDouble(0.8, 1.3));
        }
    }

    /** Zum Schluss knallt es noch einmal, wieder in Wellen. */
    private void finish(int wave) {
        FireworkShow.sphere(middle, Particle.END_ROD, 260, 22 + wave * 2);
        if (wave == 0) {
            colored(Particle.FLASH, middle, 1, 0, Color.WHITE);
        }
        sound(middle, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 12, 0.8);
        for (int i = 0; i < 8; i++) {
            burst();
        }
    }

    /** Eine Rakete, die fast sofort im Raum platzt. */
    private void burst() {
        FireworkShow.launchRocket(inside(), new Vector(), 2);
    }

    /** Startet auf dem Dach, im Freien neben der Bombe, und platzt ungefähr width Blöcke weiter in dieser Richtung. */
    private void skyRocket(double angle, double width, int fuse) {
        double drift = width * (ROCKET_PUSH - 1) / (Math.pow(ROCKET_PUSH, fuse) - 1);
        FireworkShow.launchRocket(stage.ground(0, 0),
            new Vector(Math.cos(angle) * drift, 0.1, Math.sin(angle) * drift), fuse);
    }

    /** Zufälliger Punkt rund um die Bombe, aber nie hinter einer Wand. */
    private Location inside() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vector direction = new Vector(random.nextGaussian(), Math.abs(random.nextGaussian()) + 0.1, random.nextGaussian())
            .normalize();
        double distance = random.nextDouble(1.5, REACH);
        RayTraceResult hit = stage.world().rayTraceBlocks(middle, direction, distance + WALL_GAP,
            FluidCollisionMode.NEVER, true);
        if (hit != null) {
            distance = Math.max(0, hit.getHitPosition().distance(middle.toVector()) - WALL_GAP);
        }
        return middle.clone().add(direction.multiply(distance));
    }
}
