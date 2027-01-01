package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Ein laufender Effekt. Verändert nie echte Blöcke und räumt seine Entities am Ende selbst weg. */
abstract class Effect {

    protected final Stage stage;
    private final List<Entity> props = new ArrayList<>();
    private int tick;

    Effect(Stage stage) {
        this.stage = stage;
    }

    /** Ein Tick, gezählt ab 0. Liefert false, wenn der Effekt fertig ist. */
    protected abstract boolean tick(int tick);

    final boolean advance() {
        return tick(tick++);
    }

    /** Wird immer genau einmal aufgerufen, auch bei Abbruch und beim Abschalten des Plugins. */
    void end() {
        props.forEach(Entity::remove);
        props.clear();
    }

    /** Leuchtender Quader, um den Punkt (x, y, z) im Koordinatensystem der Entity zentriert. */
    protected BlockDisplay box(Location location, Material material, double x, double y, double z,
                               double width, double height, double depth, int glide) {
        BlockDisplay display = location.getWorld().spawn(location, BlockDisplay.class, created -> {
            created.setBlock(material.createBlockData());
            created.setTransformation(new Transformation(
                new Vector3f((float) (x - width / 2), (float) (y - height / 2), (float) (z - depth / 2)),
                new Quaternionf(), new Vector3f((float) width, (float) height, (float) depth), new Quaternionf()));
            created.setBrightness(new Display.Brightness(15, 15));
            created.setViewRange(3);
            created.setTeleportDuration(glide);
            created.setPersistent(false);
        });
        props.add(display);
        return display;
    }

    protected BlockDisplay cube(Location location, Material material, double size, int glide) {
        return box(location, material, 0, 0, 0, size, size, size, glide);
    }

    /** Schwebender Text, der sich immer zum Betrachter dreht und auch durch Wände zu sehen ist. */
    protected TextDisplay label(Location location) {
        TextDisplay display = location.getWorld().spawn(location, TextDisplay.class, created -> {
            created.setBillboard(Display.Billboard.CENTER);
            created.setBrightness(new Display.Brightness(15, 15));
            created.setSeeThrough(true);
            created.setViewRange(3);
            created.setPersistent(false);
        });
        props.add(display);
        return display;
    }

    protected static void scale(Display display, double size) {
        display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f((float) size),
            new Quaternionf()));
    }

    /** Wolke aus Partikeln, auch aus der Ferne sichtbar. */
    protected static void puff(Particle particle, Location at, int count, double spread, double speed) {
        at.getWorld().spawnParticle(particle, at.getX(), at.getY(), at.getZ(), count, spread, spread, spread, speed,
            null, true);
    }

    /** Ein einzelnes Partikel, das in eine Richtung fliegt. */
    protected static void fling(Particle particle, Location at, Vector velocity) {
        at.getWorld().spawnParticle(particle, at.getX(), at.getY(), at.getZ(), 0,
            velocity.getX(), velocity.getY(), velocity.getZ(), 1, null, true);
    }

    protected static <T> void colored(Particle particle, Location at, int count, double spread, T data) {
        at.getWorld().spawnParticle(particle, at.getX(), at.getY(), at.getZ(), count, spread, spread, spread, 0,
            data, true);
    }

    protected static void sound(Location at, Sound sound, double volume, double pitch) {
        at.getWorld().playSound(at, sound, SoundCategory.AMBIENT, (float) volume, (float) pitch);
    }
}
