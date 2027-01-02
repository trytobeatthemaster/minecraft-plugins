package io.github.trytobeatthemaster.serverplugin.siedlung.planer;

import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import javax.imageio.ImageIO;

/** Norden ist oben. Alle Maße ab der Glocke. */
public final class TownMap {
    private static final int WIDTH = 768;
    private static final int HEIGHT = 708;
    private static final Color SEA = new Color(0x74b3d4);
    private static final Color ROAD = new Color(0xb9a488);
    private static final Color HOUSE = new Color(0x874433);
    private static final Color SITE = new Color(0xe99640);
    private static final Color HOME = new Color(0x73518e);
    private static final Color FREE = new Color(0xb6ddcb);
    private static final Color BELL = new Color(0xffd044);
    private static final Color INK = new Color(0x233449);

    private final BufferedImage image = new BufferedImage(WIDTH, 768, BufferedImage.TYPE_INT_RGB);
    private final Graphics2D brush = image.createGraphics();
    private final List<Area> homes;
    private final double scale;
    private final double west;
    private final double north;

    private TownMap(Situation town) {
        homes = town.land().homes();
        var layout = town.plan().layout();
        Area bounds = new Area(-60, -60, 60, 60);
        for (var place : layout.places()) {
            bounds = include(bounds, place.area().moved(-layout.bellX(), -layout.bellZ()));
        }
        for (var street : layout.streets()) {
            for (var point : street.points()) {
                bounds = include(bounds, Area.of(point.x() - layout.bellX(), point.z() - layout.bellZ(), 1, 1));
            }
        }
        for (Area home : homes) {
            bounds = include(bounds, home);
        }
        for (Goal goal : town.goals()) {
            bounds = include(bounds, town.area(goal));
        }
        bounds = bounds.grown(14);
        scale = Math.min(WIDTH / (double) bounds.width(), HEIGHT / (double) bounds.depth());
        west = bounds.minX() - (WIDTH / scale - bounds.width()) / 2;
        north = bounds.minZ() - (HEIGHT / scale - bounds.depth()) / 2;
    }

    private static Area include(Area a, Area b) {
        return new Area(Math.min(a.minX(), b.minX()), Math.min(a.minZ(), b.minZ()),
            Math.max(a.maxX(), b.maxX()), Math.max(a.maxZ(), b.maxZ()));
    }

    public static BufferedImage draw(Situation town) {
        TownMap map = new TownMap(town);
        try {
            map.paint(town);
            return map.image;
        } finally {
            map.brush.dispose();
        }
    }

    public static byte[] png(Situation town) {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            return ImageIO.write(draw(town), "png", bytes) ? bytes.toByteArray() : null;
        } catch (IOException | RuntimeException | LinkageError | java.awt.AWTError e) {
            return null;
        }
    }

    private int x(int x) {
        return (int) Math.round((x - west) * scale);
    }

    private int y(int z) {
        return (int) Math.round((z - north) * scale);
    }

    private void paint(Situation town) {
        Terrain ground = town.land().terrain();
        int level = ground.height(0, 0);
        for (int z = (int) Math.floor(north); y(z) < HEIGHT; z++) {
            for (int x = (int) Math.floor(west); x(x) < WIDTH; x++) {
                int shade = Math.clamp(2 * (level - ground.height(x, z)), -36, 9);
                brush.setColor(!town.land().known(x, z) ? Color.WHITE : town.land().road(x, z) ? ROAD : ground.ground(x, z) == Terrain.Ground.WASSER ? SEA
                    : new Color(232 + shade, 239 + shade, 243 + shade));
                brush.fillRect(x(x), y(z), x(x + 1) - x(x), y(z + 1) - y(z));
            }
        }
        brush.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        brush.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        town.free().forEach(lot -> town.land().lot(lot.id()).ifPresent(area -> box(area, FREE, "")));
        // Plätze liegen dort, wo die Türen der angrenzenden Häuser zusammentreffen.
        var layout = town.plan().layout();
        town.plan().draft().getAsJsonArray("plaetze").forEach(item -> {
            String id = item.getAsJsonObject().get("id").getAsString();
            var doors = town.plan().town().plan().lots().stream().filter(lot -> lot.near().contains(id))
                .flatMap(lot -> layout.place(lot.id()).stream()).map(place -> place.door()).toList();
            if (!doors.isEmpty()) {
                int cx = (int) Math.round(doors.stream().mapToInt(point -> point.x()).average().orElseThrow()) - layout.bellX();
                int cz = (int) Math.round(doors.stream().mapToInt(point -> point.z()).average().orElseThrow()) - layout.bellZ();
                int radius = (int) Math.ceil(5 * scale);
                brush.setColor(ROAD);
                brush.fillOval(x(cx) - radius, y(cz) - radius, 2 * radius, 2 * radius);
            }
        });
        int number = 0;
        for (Area home : homes) {
            box(home, HOME, "P" + ++number);
        }
        for (Goal goal : town.goals()) {
            if (!goal.work().equals("weg") && !goal.work().equals("laternen")
                && (goal.x() != 0 || goal.z() != 0 || town.land().building(goal.number()).isPresent())) {
                box(town.area(goal), goal.underway() ? SITE : HOUSE, String.valueOf(goal.number()));
            }
        }
        brush.setStroke(new BasicStroke(2));
        brush.setColor(BELL);
        brush.fillOval(x(0) - 8, y(0) - 8, 16, 16);
        brush.setColor(INK);
        brush.drawOval(x(0) - 8, y(0) - 8, 16, 16);
        brush.drawString("N", 24, 23);
        brush.fillPolygon(new int[]{29, 20, 29, 38}, new int[]{28, 52, 45, 52}, 4);
        brush.setColor(Color.WHITE);
        brush.fillRect(0, HEIGHT, WIDTH, 60);
        int length = (int) Math.round(20 * scale);
        brush.setColor(INK);
        brush.fillRect(18, 739, length, 3);
        brush.drawString("20 Blöcke", 18, 733);
        Color[] colors = {SEA, ROAD, HOUSE, SITE, HOME, FREE, BELL};
        String[] titles = {"Wasser", "Wege", "Haus", "Bau", "Spieler", "Frei", "Glocke"};
        for (int i = 0; i < colors.length; i++) {
            int start = 128 + 91 * i;
            brush.setColor(colors[i]);
            brush.fillRect(start, 731, 14, 14);
            brush.setColor(INK);
            brush.drawString(titles[i], start + 19, 743);
        }
    }

    private void box(Area area, Color color, String label) {
        int left = x(area.minX()), top = y(area.minZ());
        int width = x(area.maxX() + 1) - left, height = y(area.maxZ() + 1) - top;
        brush.setColor(color);
        brush.fillRect(left, top, width, height);
        brush.setColor(color == FREE ? FREE.darker() : INK);
        brush.setStroke(color == SITE ? new BasicStroke(2, 0, 0, 10, new float[]{4, 3}, 0) : new BasicStroke(1));
        brush.drawRect(left, top, width, height);
        int text = brush.getFontMetrics().stringWidth(label);
        if (text > width || height < 13) {
            brush.setColor(color);
            brush.fillRoundRect(left + (width - text) / 2 - 1, top + height / 2 - 7, text + 2, 14, 4, 4);
        }
        brush.setColor(color == SITE ? INK : Color.WHITE);
        brush.drawString(label, left + (width - text) / 2, top + height / 2 + 4);
    }
}
