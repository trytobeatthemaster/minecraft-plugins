package io.github.trytobeatthemaster.serverplugin.hausbau.bild;

import io.github.trytobeatthemaster.serverplugin.hausbau.bild.BlockModels.Face;
import io.github.trytobeatthemaster.serverplugin.hausbau.bild.BlockModels.Model;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;

/** Zeichnet eine {@link Scene} schräg von oben, mit echten Formen, Texturen, Schatten und Lampenlicht. */
final class Camera {

    /** Licht der Tageszeit: Sonne, Himmel und Lampen, je Rot, Grün, Blau. */
    enum Hour {
        TAG(new double[] {0.80, 0.72, 0.60}, new double[] {0.38, 0.44, 0.52}, new double[] {0.55, 0.40, 0.22}, 0xaecbe6, 0xdfeaf3),
        ABEND(new double[] {0.10, 0.12, 0.20}, new double[] {0.24, 0.29, 0.44}, new double[] {1.15, 0.80, 0.42}, 0x1d2740, 0x3a4766);

        final double[] sun;
        final double[] sky;
        final double[] lamp;
        final int top;
        final int bottom;

        Hour(double[] sun, double[] sky, double[] lamp, int top, int bottom) {
            this.sun = sun;
            this.sky = sky;
            this.lamp = lamp;
            this.top = top;
            this.bottom = bottom;
        }
    }

    private static final int FINE = 2;

    private final Scene scene;
    private final Model[] models;
    private final boolean[] cube;
    private final double[] right;
    private final double[] up;
    private final double[] away;
    private final double scale;
    private final double left;
    private final double top;
    private final int width;
    private final int height;
    private final float[] distance;
    private final int[] color;
    private final float[] spot;
    private final float[] facing;

    /**
     * @param yaw   Blickrichtung in Grad: 0 schaut nach Norden auf die Vorderseite, 45 nach Nordwesten
     * @param pitch Neigung nach unten
     * @param scale Pixel je Block
     */
    Camera(Scene scene, BlockModels source, double yaw, double pitch, double scale) {
        this.scene = scene;
        this.scale = scale * FINE;
        models = scene.palette.stream().map(state -> state.equals("air") ? null : source.model(state)).toArray(Model[]::new);
        cube = new boolean[models.length];
        for (int i = 1; i < models.length; i++) {
            cube[i] = models[i].cube();
        }
        double a = Math.toRadians(yaw);
        double b = Math.toRadians(pitch);
        away = new double[] {-Math.sin(a) * Math.cos(b), -Math.sin(b), -Math.cos(a) * Math.cos(b)};
        right = new double[] {Math.cos(a), 0, -Math.sin(a)};
        up = new double[] {-Math.sin(a) * Math.sin(b), Math.cos(b), -Math.cos(a) * Math.sin(b)};
        double[] bounds = {1e9, -1e9, 1e9, -1e9};
        for (int y = 0; y < scene.height; y++) {
            for (int z = 0; z < scene.depth; z++) {
                for (int x = 0; x < scene.width; x++) {
                    if (scene.id(x, y, z) != 0) {
                        double h = dot(right, x + 0.5, y + 0.5, z + 0.5);
                        double v = dot(up, x + 0.5, y + 0.5, z + 0.5);
                        bounds[0] = Math.min(bounds[0], h - 1.5);
                        bounds[1] = Math.max(bounds[1], h + 1.5);
                        bounds[2] = Math.min(bounds[2], v - 1.5);
                        bounds[3] = Math.max(bounds[3], v + 1.5);
                    }
                }
            }
        }
        left = bounds[0];
        top = bounds[3];
        width = (int) Math.ceil((bounds[1] - bounds[0]) * scale) * FINE;
        height = (int) Math.ceil((bounds[3] - bounds[2]) * scale) * FINE;
        distance = new float[width * height];
        color = new int[width * height];
        spot = new float[width * height * 3];
        facing = new float[width * height * 3];
        Arrays.fill(distance, Float.MAX_VALUE);
        rasterize();
    }

    private static double dot(double[] axis, double x, double y, double z) {
        return axis[0] * x + axis[1] * y + axis[2] * z;
    }

    // ------------------------------------------------------------------- Flächen

    private void rasterize() {
        int[][] sides = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int y = 0; y < scene.height; y++) {
            for (int z = 0; z < scene.depth; z++) {
                for (int x = 0; x < scene.width; x++) {
                    int id = scene.id(x, y, z);
                    if (id == 0) {
                        continue;
                    }
                    boolean hidden = true;
                    for (int[] side : sides) {
                        hidden &= cube[scene.id(x + side[0], y + side[1], z + side[2])];
                    }
                    if (hidden) {
                        continue;
                    }
                    for (Face face : models[id].faces()) {
                        if (dot(away, face.normal()[0], face.normal()[1], face.normal()[2]) < -1e-6 || !face.shaded()) {
                            triangle(face, x, y, z, 0, 1, 2);
                            triangle(face, x, y, z, 0, 2, 3);
                        }
                    }
                }
            }
        }
    }

    private void triangle(Face face, int bx, int by, int bz, int a, int b, int c) {
        int[] picks = {a, b, c};
        double[] sx = new double[3];
        double[] sy = new double[3];
        double[] sd = new double[3];
        for (int i = 0; i < 3; i++) {
            double[] corner = face.corners()[picks[i]];
            sx[i] = (dot(right, bx + corner[0], by + corner[1], bz + corner[2]) - left) * scale;
            sy[i] = (top - dot(up, bx + corner[0], by + corner[1], bz + corner[2])) * scale;
            sd[i] = dot(away, bx + corner[0], by + corner[1], bz + corner[2]);
        }
        double area = (sx[1] - sx[0]) * (sy[2] - sy[0]) - (sx[2] - sx[0]) * (sy[1] - sy[0]);
        if (Math.abs(area) < 1e-9) {
            return;
        }
        int x1 = Math.max(0, (int) Math.floor(Math.min(sx[0], Math.min(sx[1], sx[2]))));
        int x2 = Math.min(width - 1, (int) Math.ceil(Math.max(sx[0], Math.max(sx[1], sx[2]))));
        int y1 = Math.max(0, (int) Math.floor(Math.min(sy[0], Math.min(sy[1], sy[2]))));
        int y2 = Math.min(height - 1, (int) Math.ceil(Math.max(sy[0], Math.max(sy[1], sy[2]))));
        var texture = face.texture();
        for (int py = y1; py <= y2; py++) {
            for (int px = x1; px <= x2; px++) {
                double cx = px + 0.5;
                double cy = py + 0.5;
                double w1 = ((cx - sx[0]) * (sy[2] - sy[0]) - (sx[2] - sx[0]) * (cy - sy[0])) / area;
                double w2 = ((sx[1] - sx[0]) * (cy - sy[0]) - (cx - sx[0]) * (sy[1] - sy[0])) / area;
                double w0 = 1 - w1 - w2;
                if (w0 < -1e-7 || w1 < -1e-7 || w2 < -1e-7) {
                    continue;
                }
                double far = w0 * sd[0] + w1 * sd[1] + w2 * sd[2];
                int at = py * width + px;
                if (far >= distance[at] - 1e-5) {
                    continue;
                }
                double u = w0 * face.uv()[a][0] + w1 * face.uv()[b][0] + w2 * face.uv()[c][0];
                double v = w0 * face.uv()[a][1] + w1 * face.uv()[b][1] + w2 * face.uv()[c][1];
                int tx = Math.clamp((int) (u / 16 * texture.width()), 0, texture.width() - 1);
                int ty = Math.clamp((int) (v / 16 * texture.height()), 0, texture.height() - 1);
                int argb = texture.pixels()[ty * texture.width() + tx];
                if (argb >>> 24 < 100) {
                    continue;
                }
                distance[at] = (float) far;
                color[at] = tint(argb, face.tint());
                for (int i = 0; i < 3; i++) {
                    double base = i == 0 ? bx : i == 1 ? by : bz;
                    spot[at * 3 + i] = (float) (base + w0 * face.corners()[a][i] + w1 * face.corners()[b][i] + w2 * face.corners()[c][i]);
                    facing[at * 3 + i] = (float) (face.shaded() ? face.normal()[i] : i == 1 ? 1 : 0);
                }
            }
        }
    }

    private static int tint(int argb, int tint) {
        if (tint == 0xffffff) {
            return argb;
        }
        int r = (argb >> 16 & 255) * (tint >> 16 & 255) / 255;
        int g = (argb >> 8 & 255) * (tint >> 8 & 255) / 255;
        int b = (argb & 255) * (tint & 255) / 255;
        return 0xff000000 | r << 16 | g << 8 | b;
    }

    // ----------------------------------------------------------------------- Licht

    BufferedImage shoot(Hour hour) {
        boolean[] opaque = new boolean[models.length];
        int[] glow = new int[models.length];
        for (int i = 1; i < models.length; i++) {
            String state = scene.palette.get(i);
            opaque[i] = cube[i] || state.contains("_stairs") || state.contains("_slab");
            glow[i] = glow(state);
        }
        byte[] sky = scene.light(true, opaque, glow);
        byte[] lamps = scene.light(false, opaque, glow);
        double[] toSun = {0.56, 0.68, 0.47};
        double length = Math.sqrt(toSun[0] * toSun[0] + toSun[1] * toSun[1] + toSun[2] * toSun[2]);
        // Die Sonne steht rechts hinter dem Betrachter
        double[] sun = new double[3];
        for (int i = 0; i < 3; i++) {
            sun[i] = (-away[i] * 0.55 + right[i] * 0.62 + (i == 1 ? 0.75 : 0)) / length;
        }
        double norm = Math.sqrt(sun[0] * sun[0] + sun[1] * sun[1] + sun[2] * sun[2]);
        for (int i = 0; i < 3; i++) {
            sun[i] /= norm;
        }
        int[] shaded = new int[color.length];
        java.util.stream.IntStream.range(0, height).parallel().forEach(row -> {
            for (int at = row * width; at < (row + 1) * width; at++) {
                shaded[at] = distance[at] == Float.MAX_VALUE ? mix(hour.top, hour.bottom, (double) row / height)
                    : shade(at, hour, sun, sky, lamps, glow);
            }
        });
        BufferedImage image = new BufferedImage(width / FINE, height / FINE, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height / FINE; y++) {
            for (int x = 0; x < width / FINE; x++) {
                int r = 0;
                int g = 0;
                int b = 0;
                for (int i = 0; i < FINE * FINE; i++) {
                    int rgb = shaded[(y * FINE + i / FINE) * width + x * FINE + i % FINE];
                    r += rgb >> 16 & 255;
                    g += rgb >> 8 & 255;
                    b += rgb & 255;
                }
                int count = FINE * FINE;
                image.setRGB(x, y, r / count << 16 | g / count << 8 | b / count);
            }
        }
        return image;
    }

    private int shade(int at, Hour hour, double[] sun, byte[] sky, byte[] lamps, int[] glow) {
        double nx = facing[at * 3];
        double ny = facing[at * 3 + 1];
        double nz = facing[at * 3 + 2];
        double x = spot[at * 3];
        double y = spot[at * 3 + 1];
        double z = spot[at * 3 + 2];
        // Das Licht der Zelle, in die die Fläche schaut
        int cx = (int) Math.floor(x + nx * 0.02);
        int cy = (int) Math.floor(y + ny * 0.02);
        int cz = (int) Math.floor(z + nz * 0.02);
        int own = scene.id((int) Math.floor(x - nx * 0.02), (int) Math.floor(y - ny * 0.02), (int) Math.floor(z - nz * 0.02));
        if (glow[own] >= 14 && !scene.palette.get(own).contains("furnace")) {
            return bright(color[at], hour == Hour.TAG ? 1.05 : 1.25);
        }
        boolean inside = scene.contains(cx, cy, cz);
        double skyLight = inside ? brightest(sky, cx, cy, cz) / 15.0 : 1;
        double lampLight = inside ? brightest(lamps, cx, cy, cz) / 15.0 : 0;
        double open = corners(x, y, z, nx, ny, nz);
        double tilt = nx * sun[0] + ny * sun[1] + nz * sun[2];
        double direct = tilt <= 0 ? 0 : tilt * (sees(x + nx * 0.01, y + ny * 0.01, z + nz * 0.01, sun) ? 1 : 0);
        double soft = (ny > 0.5 ? 1.0 : ny < -0.5 ? 0.55 : Math.abs(nx) > 0.5 ? 0.74 : 0.84) * open * (0.12 + 0.88 * skyLight * skyLight);
        double lamp = Math.pow(lampLight, 1.7) * (0.45 + 0.55 * open);
        int result = 0;
        for (int i = 0; i < 3; i++) {
            double value = (color[at] >> 16 - 8 * i & 255) / 255.0;
            double light = direct * hour.sun[i] + soft * hour.sky[i] + lamp * hour.lamp[i];
            // Dunkles etwas anheben, damit Holz im Schatten erkennbar bleibt
            result = result << 8 | (int) (255 * Math.pow(Math.min(1, value * light), 0.86));
        }
        return result;
    }

    /** Dünne Blöcke haben kein eigenes Licht, dann zählt der hellste Nachbar. */
    private double brightest(byte[] light, int x, int y, int z) {
        int best = light[scene.cell(x, y, z)];
        if (scene.id(x, y, z) != 0) {
            for (int[] side : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                if (scene.contains(x + side[0], y + side[1], z + side[2])) {
                    best = Math.max(best, light[scene.cell(x + side[0], y + side[1], z + side[2])] - 1);
                }
            }
        }
        return best;
    }

    /** Weiche Schatten in Ecken, wie die sanfte Beleuchtung im Spiel. */
    private double corners(double x, double y, double z, double nx, double ny, double nz) {
        int axis = Math.abs(nx) > 0.5 ? 0 : Math.abs(ny) > 0.5 ? 1 : 2;
        double[] at = {x + nx * 0.5, y + ny * 0.5, z + nz * 0.5};
        int u = (axis + 1) % 3;
        int v = (axis + 2) % 3;
        double fu = at[u] - 0.5 - Math.floor(at[u] - 0.5);
        double fv = at[v] - 0.5 - Math.floor(at[v] - 0.5);
        double closed = 0;
        for (int i = 0; i < 4; i++) {
            int[] cell = new int[3];
            cell[axis] = (int) Math.floor(at[axis]);
            cell[u] = (int) Math.floor(at[u] - 0.5) + (i & 1);
            cell[v] = (int) Math.floor(at[v] - 0.5) + (i >> 1);
            if (cube[scene.id(cell[0], cell[1], cell[2])]) {
                closed += ((i & 1) == 1 ? fu : 1 - fu) * (i >> 1 == 1 ? fv : 1 - fv);
            }
        }
        return 1 - 0.55 * closed;
    }

    private boolean sees(double x, double y, double z, double[] sun) {
        int[] cell = {(int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)};
        double[] start = {x, y, z};
        double[] next = new double[3];
        double[] delta = new double[3];
        int[] step = new int[3];
        for (int i = 0; i < 3; i++) {
            step[i] = sun[i] > 0 ? 1 : -1;
            delta[i] = Math.abs(1 / sun[i]);
            next[i] = (sun[i] > 0 ? cell[i] + 1 - start[i] : start[i] - cell[i]) * delta[i];
        }
        while (scene.contains(cell[0], cell[1], cell[2])) {
            int id = scene.id(cell[0], cell[1], cell[2]);
            if (id != 0 && (cube[id] || hits(models[id].boxes(), cell, start, sun))
                && !scene.palette.get(id).contains("glass")) {
                return false;
            }
            int axis = next[0] < next[1] ? next[0] < next[2] ? 0 : 2 : next[1] < next[2] ? 1 : 2;
            cell[axis] += step[axis];
            next[axis] += delta[axis];
        }
        return true;
    }

    private static boolean hits(List<double[]> boxes, int[] cell, double[] start, double[] sun) {
        for (double[] box : boxes) {
            double near = 1e-4;
            double far = 1e9;
            for (int i = 0; i < 3; i++) {
                double a = (cell[i] + box[i] - start[i]) / sun[i];
                double b = (cell[i] + box[i + 3] - start[i]) / sun[i];
                near = Math.max(near, Math.min(a, b));
                far = Math.min(far, Math.max(a, b));
            }
            if (near < far) {
                return true;
            }
        }
        return false;
    }

    private static int glow(String state) {
        String id = state.contains("[") ? state.substring(0, state.indexOf('[')) : state;
        return switch (id) {
            case "lantern", "glowstone", "jack_o_lantern", "shroomlight", "sea_lantern" -> 15;
            case "campfire" -> state.contains("lit=false") ? 0 : 15;
            case "torch", "wall_torch" -> 14;
            case "furnace", "smoker", "blast_furnace" -> state.contains("lit=true") ? 13 : 0;
            case "candle" -> state.contains("lit=true") ? 9 : 0;
            default -> 0;
        };
    }

    private static int bright(int rgb, double factor) {
        int result = 0;
        for (int i = 0; i < 3; i++) {
            result = result << 8 | (int) Math.min(255, (rgb >> 16 - 8 * i & 255) * factor);
        }
        return result;
    }

    private static int mix(int a, int b, double t) {
        int result = 0;
        for (int i = 0; i < 3; i++) {
            result = result << 8 | (int) ((a >> 16 - 8 * i & 255) * (1 - t) + (b >> 16 - 8 * i & 255) * t);
        }
        return result;
    }
}
