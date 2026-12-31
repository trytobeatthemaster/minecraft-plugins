package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Vector;

/** Ein Drache aus Schnee und Eis schlängelt sich durch die Luft und speit Schneesturm. */
final class IceDragon extends Effect {

    private static final int DURATION = 640;
    private static final int SEGMENTS = 24;
    private static final double LAG = 1.5;
    private static final int GLIDE = 2;
    private static final int BREATH_EVERY = 110;
    private static final int BREATH_TICKS = 35;

    private final List<BlockDisplay> head = new ArrayList<>();
    private final List<BlockDisplay> body = new ArrayList<>();
    private final BlockDisplay[] wings = new BlockDisplay[2];

    IceDragon(Stage stage) {
        super(stage);
    }

    /** Eine liegende Acht mit Auf und Ab. Am Anfang steigt er aus dem Boden auf. */
    private Location path(double time) {
        double rise = Math.clamp(time / 70, 0, 1);
        return stage.at(17 * Math.sin(time * 0.032), -3 + rise * (15 + 4 * Math.sin(time * 0.047)),
            22 + 12 * Math.sin(time * 0.064));
    }

    private Location heading(double time) {
        Location at = path(time);
        Vector direction = path(time + 0.5).subtract(path(time - 0.5)).toVector();
        return direction.lengthSquared() > 1e-6 ? at.setDirection(direction) : at;
    }

    private void build() {
        Location start = heading(0);
        head.add(box(start, Material.PACKED_ICE, 0, 0, 0.3, 1.7, 1.4, 1.8, GLIDE));
        head.add(box(start, Material.SNOW_BLOCK, 0, -0.2, 1.6, 1.1, 0.7, 1.1, GLIDE));
        head.add(box(start, Material.BLUE_ICE, 0, -0.75, 1.3, 0.9, 0.25, 1.3, GLIDE));
        for (int side = -1; side <= 1; side += 2) {
            head.add(box(start, Material.SEA_LANTERN, side * 0.72, 0.35, 0.95, 0.35, 0.35, 0.4, GLIDE));
            head.add(box(start, Material.BLUE_ICE, side * 0.55, 1.05, -0.4, 0.25, 0.8, 0.25, GLIDE));
            head.add(box(start, Material.BLUE_ICE, side * 0.55, 1.4, -0.75, 0.2, 0.25, 0.8, GLIDE));
        }
        for (int i = 0; i < SEGMENTS; i++) {
            double size = 1.4 * (1 - (double) i / SEGMENTS) + 0.3;
            body.add(cube(start, i % 3 == 2 ? Material.LIGHT_BLUE_CONCRETE : Material.SNOW_BLOCK, size, GLIDE));
        }
        for (int i = 0; i < 2; i++) {
            wings[i] = box(start, Material.LIGHT_BLUE_STAINED_GLASS, (i == 0 ? -1 : 1) * 2.4, 0.4, 0, 3.6, 0.12, 1.8, GLIDE);
        }
        sound(start, Sound.ENTITY_ENDER_DRAGON_GROWL, 3, 1.4);
    }

    @Override
    protected boolean tick(int tick) {
        if (tick == 0) {
            build();
        }
        Location front = heading(tick);
        if (tick % GLIDE == 0) {
            head.forEach(part -> part.teleport(front));
            for (int i = 0; i < SEGMENTS; i++) {
                body.get(i).teleport(heading(tick - (i + 1) * LAG));
            }
            flap(tick, heading(tick - 4 * LAG));
        }
        Location tail = path(tick - SEGMENTS * LAG);
        puff(Particle.SNOWFLAKE, tail, 6, 0.4, 0.02);
        puff(Particle.SNOWFLAKE, path(tick - ThreadLocalRandom.current().nextDouble(SEGMENTS * LAG)), 3, 0.8, 0.01);
        puff(Particle.END_ROD, tail, 1, 0.2, 0.01);
        if (tick > 80 && tick % BREATH_EVERY < BREATH_TICKS) {
            breathe(front, tick % BREATH_EVERY == 0);
        }
        return tick < DURATION;
    }

    private void flap(int tick, Location shoulders) {
        float angle = (float) (Math.sin(tick * 0.28) * 0.6);
        for (int i = 0; i < 2; i++) {
            int side = i == 0 ? -1 : 1;
            var transformation = wings[i].getTransformation();
            transformation.getLeftRotation().identity().rotateZ(side * angle);
            // Drehen um die Schulter, nicht um die Ecke des Flügels
            var corner = new org.joml.Vector3f(side < 0 ? -4.2f : 0.6f, -0.06f, -0.9f);
            transformation.getLeftRotation().transform(corner);
            transformation.getTranslation().set(corner.x, corner.y + 0.4f, corner.z);
            wings[i].setInterpolationDelay(0);
            wings[i].setInterpolationDuration(GLIDE);
            wings[i].setTransformation(transformation);
            wings[i].teleport(shoulders);
        }
        if (tick % 22 == 0) {
            sound(shoulders, Sound.ENTITY_ENDER_DRAGON_FLAP, 1.5, 1.3);
        }
    }

    private void breathe(Location front, boolean first) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Vector direction = front.getDirection();
        Location mouth = front.clone().add(direction.clone().multiply(2.4));
        for (int i = 0; i < 14; i++) {
            Vector jitter = new Vector(random.nextGaussian(), random.nextGaussian() - 1.5, random.nextGaussian()).multiply(0.12);
            fling(i % 5 == 0 ? Particle.CLOUD : Particle.SNOWFLAKE, mouth,
                direction.clone().add(jitter).multiply(random.nextDouble(0.8, 1.6)));
        }
        if (first) {
            sound(mouth, Sound.ENTITY_BREEZE_SHOOT, 3, 0.6);
        }
    }

    /** Zerfällt am Ende in einen Schneeschauer. */
    @Override
    void end() {
        for (BlockDisplay part : body) {
            puff(Particle.SNOWFLAKE, part.getLocation(), 15, 0.5, 0.08);
            puff(Particle.ITEM_SNOWBALL, part.getLocation(), 6, 0.5, 0);
        }
        super.end();
    }
}
