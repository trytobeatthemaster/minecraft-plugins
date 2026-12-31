package io.github.trytobeatthemaster.serverplugin.rauchen;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Sichtbare Zigarette aus drei winzigen Blockanzeigen: Filter, Papier und Glut. Folgt dem Kopf. */
final class Cigarette {

    /** Wo sie ist: Ansatzpunkt relativ zum Hals und Richtung, in die sie zeigt. */
    enum Pose {
        /** Im Mundwinkel, neben der Nase der Dorfbewohner, leicht nach außen und unten */
        MOUTH(0.1f, 0.075f, 0.225f, 12, 8),
        /** Vor den verschränkten Armen, Glut nach oben */
        HAND(0.13f, -0.3f, 0.36f, 10, -50),
        /** Liegt vor den Füßen */
        GROUND(0.12f, -1.38f, 0.42f, 70, 0);

        final Vector3f base;
        final Quaternionf turn;

        Pose(float left, float up, float forward, float outward, float down) {
            base = new Vector3f(left, up, forward);
            turn = new Quaternionf().rotateY((float) Math.toRadians(outward)).rotateX((float) Math.toRadians(down));
        }

        /** Punkt auf der Zigarette, along ab dem Filter gemessen. */
        Vector3f along(float along) {
            return turn.transform(new Vector3f(0, 0, along)).add(base);
        }
    }

    private static final float THICK = 0.042f;
    private static final float FILTER = 0.075f;
    private static final float PAPER = 0.18f;
    private static final float EMBER = 0.022f;
    private static final int MOVE_TICKS = 6;

    private final BlockDisplay filter;
    private final BlockDisplay paper;
    private final BlockDisplay ember;
    private Pose pose = Pose.MOUTH;
    /** Wie viel noch übrig ist, 1 ist frisch */
    private float rest;
    private float glow = -1;

    Cigarette(World world, Head head, NamespacedKey marker, float rest) {
        this.rest = rest;
        filter = part(world, head, marker, Material.ORANGE_TERRACOTTA);
        paper = part(world, head, marker, Material.WHITE_CONCRETE);
        ember = part(world, head, marker, Material.GRAY_CONCRETE);
        shape(0);
    }

    private static BlockDisplay part(World world, Head head, NamespacedKey marker, Material material) {
        return world.spawn(place(world, head, Pose.MOUTH), BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.getPersistentDataContainer().set(marker, PersistentDataType.BOOLEAN, true);
            display.setBlock(material.createBlockData());
            display.setViewRange(0.4f);
            display.setTeleportDuration(3);
        });
    }

    private static Location place(World world, Head head, Pose pose) {
        // Nur im Mund nickt sie mit
        return head.neck().toLocation(world, head.yaw(), pose == Pose.MOUTH ? head.pitch() : 0);
    }

    private List<BlockDisplay> parts() {
        return List.of(filter, paper, ember);
    }

    void follow(World world, Head head) {
        Location place = place(world, head, pose);
        parts().forEach(part -> part.teleport(place));
    }

    void move(Pose to) {
        if (pose != to) {
            pose = to;
            shape(MOVE_TICKS);
        }
    }

    void burn(float left) {
        if (rest != left) {
            rest = left;
            shape(MOVE_TICKS);
        }
    }

    private void shape(int ticks) {
        float length = length();
        box(filter, 0, FILTER, ticks);
        box(paper, FILTER, length - FILTER, ticks);
        box(ember, length, EMBER, ticks);
    }

    private float length() {
        return FILTER + PAPER * Math.max(0.15f, rest);
    }

    private void box(BlockDisplay part, float from, float length, int ticks) {
        Vector3f corner = pose.turn.transform(new Vector3f(-THICK / 2, -THICK / 2, from)).add(pose.base);
        part.setInterpolationDelay(0);
        part.setInterpolationDuration(ticks);
        part.setTransformation(new Transformation(corner, new Quaternionf(pose.turn), new Vector3f(THICK, THICK, length),
            new Quaternionf()));
    }

    /** Glut von 0, das ist Asche, bis 1. */
    void glow(float strength) {
        // In Stufen, sonst ginge jeden Tick ein Paket hinaus
        float step = Math.round(strength * 5) / 5f;
        if (step == glow) {
            return;
        }
        glow = step;
        ember.setBlock((step == 0 ? Material.GRAY_CONCRETE : step < 0.5f ? Material.MAGMA_BLOCK : Material.SHROOMLIGHT)
            .createBlockData());
        ember.setBrightness(step == 0 ? null : new Display.Brightness(Math.round(6 + 9 * step), 0));
    }

    /** Wo die Glut in der Welt ist. */
    Vector tip(Head head) {
        Vector3f end = pose.along(length() + EMBER);
        Head frame = pose == Pose.MOUTH ? head : new Head(head.neck(), head.yaw(), 0);
        return frame.point(end.x, end.y, end.z);
    }

    void remove() {
        parts().forEach(Entity::remove);
    }
}
