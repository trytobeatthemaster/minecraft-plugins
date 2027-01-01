package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import java.util.ArrayList;
import java.util.List;

/** Sucht in fester Reihenfolge rund um die Glocke. Jeder Aufruf prüft nur eine Spalte. */
public final class Sites {

    public enum Kind {
        PIT(9, 7, 6, 40, 90), GROVE(19, 13, 4, 45, 85);

        final int width;
        final int depth;
        final int margin;
        final int near;
        final int far;

        Kind(int width, int depth, int margin, int near, int far) {
            this.width = width;
            this.depth = depth;
            this.margin = margin;
            this.near = near;
            this.far = far;
        }
    }

    public interface Ground {
        boolean free(int x, int z, int margin);
    }

    private final Kind kind;
    private final int bellX;
    private final int bellZ;
    private int turn;
    private Area candidate;
    private int column;

    public Sites(Kind kind, int bellX, int bellZ) {
        this.kind = kind;
        this.bellX = bellX;
        this.bellZ = bellZ;
    }

    public Area next(Ground ground, Area other) {
        if (candidate == null) {
            // Eine Runde über alle Spalten im Quadrat, benachbarte Versuche liegen weit auseinander.
            turn = (turn + 7919) % (181 * 181);
            int dx = turn % 181 - 90;
            int dz = turn / 181 - 90;
            double radius = Math.hypot(dx, dz);
            if (radius < kind.near || radius > kind.far) {
                return null;
            }
            // Zwischen Straßen passt die Schonung oft nur hochkant
            boolean upright = kind == Kind.GROVE && (dx + dz & 1) == 0;
            int width = upright ? kind.depth : kind.width;
            int depth = upright ? kind.width : kind.depth;
            candidate = Area.of(bellX + dx - width / 2, bellZ + dz - depth / 2, width, depth);
            // Ein Chunk speichert den ganzen Abbaustand zusammen mit den Blöcken.
            if (kind == Kind.PIT && (candidate.minX() >> 4 != candidate.maxX() >> 4 || candidate.minZ() >> 4 != candidate.maxZ() >> 4)) {
                candidate = null;
                return null;
            }
            column = 0;
        }
        int x = candidate.minX() + column % candidate.width();
        int z = candidate.minZ() + column / candidate.width();
        double distance = Math.hypot(x - bellX, z - bellZ);
        if (distance < kind.near || distance > kind.far || other != null && candidate.grown(6).meets(other)
            || !ground.free(x, z, kind.margin)) {
            candidate = null;
        } else if (++column == candidate.width() * candidate.depth()) {
            Area found = candidate;
            candidate = null;
            return found;
        }
        return null;
    }

    static List<Point> seedlings(Area grove) {
        List<Point> all = new ArrayList<>();
        for (int x = grove.minX(); x <= grove.maxX(); x += 6) {
            for (int z = grove.minZ(); z <= grove.maxZ(); z += 6) {
                all.add(new Point(x, z));
            }
        }
        return all;
    }
}
