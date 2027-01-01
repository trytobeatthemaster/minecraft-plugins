package io.github.trytobeatthemaster.serverplugin.hausbau.bild;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.hausbau.Site;
import io.github.trytobeatthemaster.serverplugin.hausbau.Style;
import io.github.trytobeatthemaster.serverplugin.siedlung.Draftsman.Order;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Town;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.Specimen;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.anleitung.Instructions;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntBinaryOperator;
import javax.imageio.ImageIO;

/**
 * Hilfsprogramm wie {@link Bildtafel}, zeichnet die kleinen Bauwerke der Siedlungen auf erfundenen Plätzen. Aufruf:
 * {@code Werktafel <client.jar> <Ordner> <Bauwerk> [Breite Tiefe] [Stil] [Zufallszahl]}. Je Stufe eine Zeile, zuletzt verfallen.
 */
public final class Werktafel {

    private static final int MARGIN = 3;
    private static final int GROUND = 5;
    private static final int TOP = 34;
    private static final String WATER = "cyan_concrete";

    private Werktafel() {
    }

    /** So sieht der Platz aus: Höhe des Bodens, unter -1 steht Wasser darauf. Die Straße liegt im Süden. */
    private static IntBinaryOperator land(String work, int width, int depth) {
        return switch (work) {
            // Eine Bucht: Vorn Land, das Ufer schwingt
            case "kaimauer", "hafenkran", "werft" -> (x, z) -> z > depth / 2 - depth * 2 / 5 + Math.round(1.6 * Math.sin(x / 4.0)) ? 0 : -3;
            case "steg", "mole" -> (x, z) -> z > depth / 2 - 2 ? 0 : -3;
            case "laternenturm" -> (x, z) -> -3;
            // Ein Hang, quer zur Straße
            case "wallstueck", "landtor" -> (x, z) -> Math.floorDiv(x + 4 + z / 3, 9);
            default -> (x, z) -> 0;
        };
    }

    public static void main(String[] args) throws IOException {
        System.setProperty("java.awt.headless", "true");
        String work = args[2];
        Instructions.Entry entry = Instructions.find(work).orElseThrow();
        int width = args.length > 4 ? Integer.parseInt(args[3]) : entry.width();
        int depth = args.length > 4 ? Integer.parseInt(args[4]) : entry.depth();
        Style style = args.length > 5 ? Style.byId(args[5]).orElseThrow() : Style.RAUREIFHAFEN;
        long seed = args.length > 6 ? Long.parseLong(args[6]) : 7;
        List<BufferedImage> tiles = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        try (BlockModels models = new BlockModels(Path.of(args[0]))) {
            for (int stage = 1; stage <= entry.stages() + 1; stage++) {
                boolean ruin = stage > entry.stages();
                Scene scene = scene(work, Math.min(stage, entry.stages()), ruin, style, width, depth, seed);
                for (int yaw : new int[] {32, 212}) {
                    tiles.add(new Camera(scene, models, yaw, 30, 760.0 / (width + depth + 2 * MARGIN)).shoot(Camera.Hour.TAG));
                    labels.add(work + (ruin ? ", verfallen" : ", Stufe " + stage) + (yaw < 90 ? ", von der Straße" : ", von hinten"));
                }
            }
        }
        File file = new File(args[1], work + "-" + width + "x" + depth + "-" + style.id() + ".png");
        BufferedImage image = Bildtafel.grid(tiles, labels, 2);
        ImageIO.write(image, "png", file);
        System.out.println(file + " " + image.getWidth() + "x" + image.getHeight());
    }

    private static Scene scene(String work, int stage, boolean ruin, Style style, int width, int depth, long seed) {
        IntBinaryOperator land = land(work, width, depth);
        List<Parcel.Way> ways = new ArrayList<>();
        for (int z = -depth; work.equals("landtor") && z <= depth; z++) {
            for (int x = -2; x <= 2; x++) {
                ways.add(new Parcel.Way(x, z));
            }
        }
        Parcel parcel = new Parcel(1, 0, 0, width, depth, Side.SOUTH, 64, List.of(), null, ways, null);
        Site site = new Site(Math.max(width, depth) / 2 + 1, Side.SOUTH, new Site.Survey() {
            @Override
            public boolean owns(int x, int z) {
                return parcel.owns(x, z);
            }

            @Override
            public int height(int x, int z) {
                return land.applyAsInt(x, z);
            }

            @Override
            public boolean water(int x, int z) {
                return land.applyAsInt(x, z) < -1;
            }
        });
        Scene scene = new Scene(width + 2 * MARGIN, GROUND + TOP, depth + 2 * MARGIN);
        int shiftX = MARGIN - parcel.minX();
        int shiftZ = MARGIN - parcel.minZ();
        for (int z = parcel.minZ() - MARGIN; z <= parcel.maxZ() + MARGIN; z++) {
            for (int x = parcel.minX() - MARGIN; x <= parcel.maxX() + MARGIN; x++) {
                int height = land.applyAsInt(x, z);
                boolean road = z > parcel.maxZ() || ways.contains(new Parcel.Way(x, z));
                ground(scene, x + shiftX, GROUND, z + shiftZ, height, height < -1, road ? "dirt_path" : "snow_block");
            }
        }
        Order order = new Order(new Town("probe", "Probe", "world", 0, 0, style, Path.of("nirgends")), work, stage, ruin, parcel, seed);
        Specimen.of(order, site).ifPresent(specimen -> place(scene, specimen, shiftX, GROUND, shiftZ));
        return scene;
    }

    /** Eine Spalte Gelände. */
    static void ground(Scene scene, int x, int y, int z, int height, boolean wet, String top) {
        for (int h = 0; h < y + height; h++) {
            scene.put(x, h, z, "dirt");
        }
        scene.put(x, y + height, z, wet ? "gravel" : top);
        for (int h = y + height + 1; wet && h < y; h++) {
            scene.put(x, h, z, WATER);
        }
    }

    /** Räumt und füllt auf wie der Bautrupp, dann steht der Bau. */
    static void place(Scene scene, Specimen specimen, int shiftX, int shiftY, int shiftZ) {
        specimen.levels().forEach((pos, level) -> {
            for (int y = level + 1; y < scene.height - shiftY; y++) {
                scene.put(pos.x() + shiftX, y + shiftY, pos.z() + shiftZ, "air");
            }
            for (int y = -GROUND; y < level; y++) {
                if (scene.palette.get(scene.id(pos.x() + shiftX, y + shiftY, pos.z() + shiftZ)).matches("air|" + WATER)) {
                    scene.put(pos.x() + shiftX, y + shiftY, pos.z() + shiftZ, "stone");
                }
            }
        });
        for (Map.Entry<Pos, String> block : specimen.blocks().entrySet()) {
            Pos pos = block.getKey();
            scene.put(pos.x() + shiftX, pos.y() + shiftY, pos.z() + shiftZ, block.getValue().equals("water") ? WATER : block.getValue());
        }
    }
}
