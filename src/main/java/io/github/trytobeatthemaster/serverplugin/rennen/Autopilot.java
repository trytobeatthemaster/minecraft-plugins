package io.github.trytobeatthemaster.serverplugin.rennen;

/** Lenkt Schlitten von Computergegnern und von Spielern, die schon im Ziel sind. */
final class Autopilot {

    private Autopilot() {
    }

    /** lane: gewünschter Abstand zur Mitte, von -1 (links) bis 1 (rechts). */
    static SledPhysics.Controls drive(Track track, SledPhysics sled, double lane) {
        double ahead = sled.spot.s() + 6 + sled.speed * 7;
        double room = Math.min(track.halfWidth, track.limit(track.wrap((int) ahead))) - 1.8;
        double bend = track.bend((int) sled.spot.s() + 4, 16);
        // In Kurven nach innen ziehen
        double wanted = Math.clamp(lane * room * 0.6 + bend * 0.08, -room, room);
        Track.Point target = track.point(ahead, wanted);
        double yaw = Math.toDegrees(Math.atan2(-(target.x() - sled.x), target.z() - sled.z));
        // Engere Kurven driften, auf der Geraden loslassen und den Turbo mitnehmen
        boolean drift = Math.abs(bend) > (sled.drifting ? 12 : 30);
        return new SledPhysics.Controls(yaw, 1, drift);
    }
}
