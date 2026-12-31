package io.github.trytobeatthemaster.serverplugin.rauchen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Location;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

class HeadTest {

    @Test
    void looksWhereTheFigureLooks() {
        for (float yaw = -180; yaw <= 180; yaw += 30) {
            for (float pitch = -80; pitch <= 80; pitch += 20) {
                Vector expected = new Location(null, 0, 0, 0, yaw, pitch).getDirection();
                assertEquals(0, new Head(new Vector(), yaw, pitch).direction().distance(expected), 1e-4, yaw + " " + pitch);
            }
        }
    }

    @Test
    void leftIsLeft() {
        // Blick nach Süden, links ist Osten
        assertTrue(new Head(new Vector(), 0, 0).turn(1, 0, 0).getX() > 0.99);
        assertTrue(new Head(new Vector(), 90, 0).turn(1, 0, 0).getZ() > 0.99);
    }

    @Test
    void localIsTheOppositeOfPoint() {
        Head head = new Head(new Vector(3, 70, -5), 130, -25);
        assertEquals(0, head.local(head.point(0.3f, -0.2f, 0.9f)).distance(0.3f, -0.2f, 0.9f), 1e-4);
    }

    @Test
    void villagersBlowSmokePastTheirNose() {
        assertTrue(new Head(new Vector(), 0, 0, true).mouth().getZ() > 0.352);
        assertTrue(new Head(new Vector(), 0, 0).mouth().getZ() < 0.3);
    }

    /** Beim Feuergeben liegt die Glut in jedem Abstand, der vorkommt, genau an der Zigarette des anderen. */
    @Test
    void embersTouch() {
        float length = 0.277f;
        for (double distance = 1.2; distance <= 1.6; distance += 0.05) {
            for (double height : new double[] {-0.5, 0, 0.5}) {
                Head giver = new Head(new Vector(0, 70, 0), 0, 0);
                Head taker = new Head(new Vector(0, 70 + height, distance), 180, Act.ACCEPT.pitch(0));
                var end = Cigarette.Pose.MOUTH.along(length);
                Vector other = taker.point(end.x, end.y, end.z);
                Cigarette.Pose pose = Cigarette.Pose.reaching(giver.local(other), length);
                var tip = pose.along(length);
                assertEquals(0, giver.point(tip.x, tip.y, tip.z).distance(other), 1e-4, distance + " " + height);
                // Der Filter bleibt vor dem Bauch, die eigene Glut zeigt vom Körper weg
                assertTrue(pose.along(0).z > 0.25 && tip.z > pose.along(0).z + 0.1, distance + " " + pose);
            }
        }
    }

    @Test
    void cigaretteSticksOutOfTheFace() {
        // Das Gesicht liegt 0,234 vor dem Hals, die Nase reicht bis 0,06 zur Seite
        var filter = Cigarette.Pose.MOUTH.along(0);
        var tip = Cigarette.Pose.MOUTH.along(0.27f);
        assertTrue(filter.z < 0.234 && tip.z > 0.45, filter + " " + tip);
        assertTrue(filter.x - 0.021 > 0.0586, filter.toString());
        assertTrue(tip.y > 0 && tip.y < filter.y, tip.toString());
        // In der Hand zeigt die Glut nach oben, am Boden liegt sie flach
        assertTrue(Cigarette.Pose.HAND.along(0.27f).y > Cigarette.Pose.HAND.along(0).y + 0.15);
        assertEquals(Cigarette.Pose.GROUND.along(0).y, Cigarette.Pose.GROUND.along(0.27f).y, 1e-5);
    }
}
