package io.github.trytobeatthemaster.serverplugin.rauchen;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Der Kopf einer Figur. Dorfbewohner und Spieler drehen ihn um denselben Punkt am Hals, deshalb passt eine Rechnung
 * für beide. Seite ist links positiv, wie bei Anzeigen mit Drehung 0.
 */
record Head(Vector neck, float yaw, float pitch) {

    /** Der Hals liegt so weit unter den Augen, auch beim Schleichen. */
    private static final double NECK_BELOW_EYES = 0.214;
    private static final float MOUTH_UP = 0.07f;
    private static final float MOUTH_FORWARD = 0.27f;

    static Head of(LivingEntity figure) {
        Location eyes = figure.getEyeLocation();
        return new Head(eyes.toVector().subtract(new Vector(0, NECK_BELOW_EYES, 0)), eyes.getYaw(), eyes.getPitch());
    }

    /** Richtung aus Sicht des Kopfes in der Welt. */
    Vector turn(float left, float up, float forward) {
        Vector3f turned = new Quaternionf().rotateY((float) -Math.toRadians(yaw)).rotateX((float) Math.toRadians(pitch))
            .transform(new Vector3f(left, up, forward));
        return new Vector(turned.x, turned.y, turned.z);
    }

    Vector point(float left, float up, float forward) {
        return neck.clone().add(turn(left, up, forward));
    }

    Vector mouth() {
        return point(0, MOUTH_UP, MOUTH_FORWARD);
    }

    Vector direction() {
        return turn(0, 0, 1);
    }
}
