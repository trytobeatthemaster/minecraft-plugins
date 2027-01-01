package io.github.trytobeatthemaster.serverplugin.hausbau.bild;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Commission;
import io.github.trytobeatthemaster.serverplugin.hausbau.Garden;
import io.github.trytobeatthemaster.serverplugin.hausbau.House;
import io.github.trytobeatthemaster.serverplugin.hausbau.Purpose;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.hausbau.Site;
import io.github.trytobeatthemaster.serverplugin.hausbau.Street;
import io.github.trytobeatthemaster.serverplugin.hausbau.Style;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;

/**
 * Hilfsprogramm, zeichnet erzeugte Häuser. Liegt bei den Tests, damit es nie in die Jar kommt. Aufruf:
 * {@code Bildtafel <client.jar> <Ordner> tafel-stile|strasse|ausbau|stil|haus|nah|abend|innen|lagen|schnitt|pokerraum|garten|gartenzeile [Zufallszahl] [Zweck] [Stil]}
 */
public final class Bildtafel {

    private static final int GROUND = 14;
    private static Style style = Style.RAUREIFHAFEN;

    private Bildtafel() {
    }

    public static void main(String[] args) throws IOException {
        System.setProperty("java.awt.headless", "true");
        Purpose purpose = args.length > 4 ? Purpose.byId(args[4]).orElseThrow() : Purpose.WOHNHAUS;
        style = args.length > 5 ? Style.byId(args[5]).orElseThrow() : args[2].equals("garten") ? null : Style.RAUREIFHAFEN;
        long seed = args.length > 3 ? Long.parseLong(args[3]) : 1;
        try (BlockModels models = new BlockModels(Path.of(args[0]))) {
            File file = new File(args[1], args[2] + (args.length > 5 ? "-" + style.id() : "") + (args.length > 3 ? "-" + seed : "") + ".png");
            BufferedImage image = switch (args[2]) {
                case "tafel-stile" -> board(models, seed);
                case "ausbau" -> stages(models, seed);
                case "lagen" -> places(models, seed);
                case "stil" -> style(models, seed, style);
                case "strasse" -> grid(List.of(new Camera(street(seed, Style.RAUREIFHAFEN, false), models, 28, 28, 18).shoot(Camera.Hour.TAG),
                    new Camera(street(seed, Style.KANALHAFEN, false), models, 28, 28, 18).shoot(Camera.Hour.TAG)),
                    List.of("Zwei Straßenzüge in Raureifhafen", "Dieselben Grundstücke in Kanalhafen"), 1);
                case "strassentag" -> new Camera(street(seed, style, false), models, 28, 28, 18).shoot(Camera.Hour.TAG);
                case "strassenabend" -> new Camera(street(seed, style, true), models, 28, 28, 18).shoot(Camera.Hour.ABEND);
                case "schnitt" -> section(models, seed, style, purpose);
                case "innen" -> inside(models, seed, purpose);
                case "pokerraum" -> backRooms(models, seed, purpose);
                case "garten" -> gardens(models, seed);
                case "gartenzeile" -> grid(List.of(new Camera(gardenRow(seed, style), models, 205, 40, 30).shoot(Camera.Hour.TAG),
                    new Camera(gardenRow(seed, style), models, 155, 28, 30).shoot(Camera.Hour.TAG)), List.of("Enge Zeile von hinten", "flacher gesehen"), 1);
                case "nah" -> close(models, seed, purpose);
                case "abend" -> views(models, seed, purpose, Camera.Hour.ABEND);
                default -> views(models, seed, purpose, Camera.Hour.TAG);
            };
            ImageIO.write(image, "png", file);
            System.out.println(file + " " + image.getWidth() + "x" + image.getHeight());
        }
    }

    // ---------------------------------------------------------------------- Tafeln

    /** Je Stil eine Zeile mit vier verschiedenen Zwecken an einem Ort, der dazu passt. */
    private static BufferedImage board(BlockModels models, long seed) {
        List<List<Purpose>> choice = List.of(List.of(Purpose.WOHNHAUS, Purpose.LADEN, Purpose.SCHMIEDE, Purpose.RATHAUS),
            List.of(Purpose.WOHNHAUS, Purpose.GASTHAUS, Purpose.BAECKEREI, Purpose.TURMHAUS),
            List.of(Purpose.WOHNHAUS, Purpose.GASTHAUS, Purpose.WERKSTATT, Purpose.KAPELLE),
            List.of(Purpose.WOHNHAUS, Purpose.HAFENHAUS, Purpose.LADEN, Purpose.LAGER),
            List.of(Purpose.WOHNHAUS, Purpose.TURMHAUS, Purpose.HAFENHAUS, Purpose.GASTHAUS),
            List.of(Purpose.WOHNHAUS, Purpose.SCHMIEDE, Purpose.GASTHAUS, Purpose.KAPELLE));
        List<BufferedImage> tiles = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (Style style : Style.values()) {
            for (int i = 0; i < 4; i++) {
                Purpose purpose = choice.get(style.ordinal()).get(i);
                Commission order = new Commission(home(style, i), purpose, style, 2 + i, 3 + i / 2, seed * 100 + style.ordinal() * 10 + i);
                House house = House.plan(order).orElseThrow();
                tiles.add(new Camera(scene(house), models, i % 2 == 0 ? 38 : -38, 27, 15).shoot(Camera.Hour.TAG));
                labels.add(style.title + ": " + purpose.title);
            }
        }
        return grid(tiles, labels, 4);
    }

    /** Drei Häuser, die über fünf Stufen wachsen. */
    private static BufferedImage stages(BlockModels models, long seed) {
        List<Style> styles = List.of(Style.RAUREIFHAFEN, Style.KANALHAFEN, Style.NEUNFADEN);
        List<Purpose> purposes = List.of(Purpose.WOHNHAUS, Purpose.LADEN, Purpose.GASTHAUS);
        List<BufferedImage> tiles = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int row = 0; row < styles.size(); row++) {
            for (int stage = 1; stage <= Commission.STAGES; stage++) {
                Commission order = new Commission(Site.flat(27, 27), purposes.get(row), styles.get(row), 4, stage, seed + row);
                House house = House.plan(order).orElseThrow();
                tiles.add(new Camera(scene(house), models, 38, 27, 14).shoot(Camera.Hour.TAG));
                labels.add((stage == 1 ? styles.get(row).title + ", " + purposes.get(row).title + ", " : "") + "Stufe " + stage + ", "
                    + house.blocks().size() + " Blöcke");
            }
        }
        return grid(tiles, labels, 5);
    }

    /** Ein Haus von vier Seiten. */
    private static BufferedImage views(BlockModels models, long seed, Purpose purpose, Camera.Hour hour) {
        House house = House.plan(new Commission(Site.flat(27, 27), purpose, style, 4, 5, seed)).orElseThrow();
        List<BufferedImage> tiles = new ArrayList<>();
        for (int yaw : new int[] {38, -38, 142, 218}) {
            tiles.add(new Camera(scene(house), models, yaw, 28, 22).shoot(hour));
        }
        return grid(tiles, List.of("von Südosten", "von Südwesten", "von Nordosten", "von Nordwesten"), 2);
    }

    /** Je Geschoss ein Blick von oben hinein, alles darüber ist weggelassen. */
    private static BufferedImage inside(BlockModels models, long seed, Purpose purpose) {
        House house = House.plan(new Commission(Site.flat(25, 25), purpose, style, 4, 5, seed)).orElseThrow();
        List<BufferedImage> tiles = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int cut = 4; cut <= 12; cut += 4) {
            Scene scene = scene(house);
            for (int cell = (cut + GROUND) * scene.width * scene.depth; cell < scene.cells.length; cell++) {
                scene.cells[cell] = 0;
            }
            tiles.add(new Camera(scene, models, 25, 58, 24).shoot(Camera.Hour.TAG));
            labels.add("Schnitt bei " + cut);
        }
        return grid(tiles, labels, 3);
    }

    /** Sechs Häuser mit Pokerraum, von oben hineingesehen. Auch das Gelände ist über dem Raum weggeschnitten. */
    private static BufferedImage backRooms(BlockModels models, long seed, Purpose purpose) {
        List<BufferedImage> tiles = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (long next = seed; tiles.size() < 6; next++) {
            House house = House.plan(new Commission(Site.flat(25, 25), purpose, style, 4, 5, next).den(true)).orElseThrow();
            if (house.den().isEmpty()) {
                continue;
            }
            int floor = house.den().get().low().y() - 1;
            int cut = floor + 3;
            Scene scene = scene(house);
            int reach = house.order().site().extent();
            for (Pos pos : house.blocks().keySet()) {
                // Die Szene kennt nur das Gelände, den Keller muss sie erst ausheben
                for (int y = floor + 1; pos.y() == floor && y <= cut; y++) {
                    if (!house.blocks().containsKey(new Pos(pos.x(), y, pos.z()))) {
                        scene.cells[scene.cell(pos.x() + reach, y + GROUND, pos.z() + reach)] = 0;
                    }
                }
            }
            for (int cell = (cut + GROUND) * scene.width * scene.depth; cell < scene.cells.length; cell++) {
                scene.cells[cell] = 0;
            }
            tiles.add(new Camera(scene, models, 25, 62, 30).shoot(Camera.Hour.TAG));
            labels.add(purpose.title + ", Nr. " + next + (floor < -1 ? ", Keller" : ", Hinterzimmer"));
        }
        return grid(tiles, labels, 3);
    }

    /** Terrassenhaus, Kaihaus auf Stützen, Pfahlbau im Moor und Eckhaus, je von der Straße und von hinten. */
    private static BufferedImage places(BlockModels models, long seed) {
        record Place(String title, Style style, Purpose purpose, Site.Survey survey) {
        }
        Site.Survey corner = new Site.Survey() {
            @Override
            public boolean owns(int x, int z) {
                return Math.abs(x) <= 8;
            }

            @Override
            public boolean street(int x, int z) {
                return x > 8;
            }
        };
        List<Place> places = List.of(
            new Place("Terrassenhaus", Style.FUENFLICHT, Purpose.WOHNHAUS, survey((x, z) -> true, (x, z) -> z > 4 ? 0 : z > 1 ? -2 : -5, (x, z) -> false)),
            new Place("Kaihaus", Style.KANALHAFEN, Purpose.HAFENHAUS, survey((x, z) -> true, (x, z) -> z < 5 ? -5 : 0, (x, z) -> z < 5)),
            new Place("Pfahlbau im Moor", Style.NACHSEND, Purpose.WOHNHAUS, survey((x, z) -> true, (x, z) -> -3, (x, z) -> true)),
            new Place("Eckhaus", Style.HOHENLICHT, Purpose.LADEN, corner));
        List<BufferedImage> tiles = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (Place place : places) {
            Site site = new Site(12, Side.SOUTH, place.survey());
            House house = House.plan(new Commission(site, place.purpose(), place.style(), 4, 4, seed)).orElseThrow();
            for (int yaw : new int[] {38, 218}) {
                tiles.add(new Camera(scene(house), models, yaw, 20, 18).shoot(Camera.Hour.TAG));
                labels.add(place.title() + " in " + place.style().title + (yaw < 90 ? ", von der Straße" : ", von hinten"));
            }
        }
        return grid(tiles, labels, 4);
    }

    /** Je Stil zwei Häuser mit Garten: einer dahinter und einer daneben. */
    private static BufferedImage gardens(BlockModels models, long seed) {
        List<BufferedImage> tiles = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (Style style : Bildtafel.style == null ? List.of(Style.values()) : List.of(Bildtafel.style)) {
            for (int i = 0; i < (Bildtafel.style == null ? 4 : 8); i++) {
                boolean behind = i % 2 == 0;
                Purpose purpose = i < 2 ? Purpose.WOHNHAUS : Purpose.values()[(int) Math.floorMod(seed + i * 3L + style.ordinal(), Purpose.values().length)];
                Site site = behind ? Site.flat(13, 19) : Site.flat(20, 15);
                Garden garden = behind ? Garden.behind(6) : new Garden(i % 4 == 1 ? Garden.Place.LEFT : Garden.Place.RIGHT, 7);
                House house = House.plan(new Commission(site, purpose, style, 1 + (i * 2 + 2) % 5, 3, seed * 100 + style.ordinal() * 10 + i).garden(garden)).orElseThrow();
                tiles.add(new Camera(scene(house), models, behind ? 205 : i % 4 == 1 ? -35 : 35, 38, 22).shoot(Camera.Hour.TAG));
                labels.add(style.title + ", " + purpose.title + (house.gardenColumns().isEmpty() ? ", OHNE GARTEN" : ""));
            }
        }
        return grid(tiles, labels, 4);
    }

    /** Sieben schmale Häuser Wand an Wand, dahinter ihre Gärten. */
    private static Scene gardenRow(long seed, Style style) {
        int[] widths = {10, 8, 9, 8, 11, 8, 10};
        int depth = 15;
        int total = java.util.stream.IntStream.of(widths).sum();
        Scene scene = new Scene(total + 2, 40, depth + 5);
        for (int x = 0; x < scene.width; x++) {
            for (int z = 0; z < scene.depth; z++) {
                scene.put(x, 0, z, "dirt");
                scene.put(x, 1, z, z > depth ? "cobblestone" : ground(style));
            }
        }
        int left = 1;
        List<Street.Front> neighbours = new ArrayList<>();
        for (int i = 0; i < widths.length; i++) {
            int width = widths[i];
            int half = width / 2;
            boolean first = i == 0;
            boolean last = i == widths.length - 1;
            Site site = new Site(9, Side.SOUTH, new Site.Survey() {
                @Override
                public boolean owns(int x, int z) {
                    return x >= -half && x < width - half && z >= -depth / 2 && z < depth - depth / 2;
                }

                @Override
                public boolean neighbour(int x, int z) {
                    return z >= -depth / 2 + 5 && (x < -half && !first || x >= width - half && !last);
                }
            });
            Commission order = new Commission(site, Purpose.WOHNHAUS, style, 1 + i * 2 % 4, 2, seed + i).garden(Garden.behind(5));
            int shiftX = left + half;
            int shiftZ = 1 + depth / 2;
            House house = Street.plan(order, neighbours).orElseThrow();
            neighbours.addFirst(house.front());
            house.blocks().forEach((pos, block) -> scene.put(pos.x() + shiftX, pos.y() + 1, pos.z() + shiftZ, block));
            left += width;
        }
        return scene;
    }

    private interface Spot<T> {
        T at(int x, int z);
    }

    private static Site.Survey survey(Spot<Boolean> owns, Spot<Integer> height, Spot<Boolean> water) {
        return new Site.Survey() {
            @Override
            public boolean owns(int x, int z) {
                return owns.at(x, z);
            }

            @Override
            public int height(int x, int z) {
                return height.at(x, z);
            }

            @Override
            public boolean water(int x, int z) {
                return water.at(x, z);
            }
        };
    }

    /** Zwölf Häuser an einer Straße, die am Hang wendet: zwei Zeilen Wand an Wand übereinander, an den Enden Eckhäuser. */
    private static Scene street(long seed, Style style, boolean festive) {
        List<Purpose> purposes = List.of(Purpose.GASTHAUS, Purpose.WOHNHAUS, Purpose.BAECKEREI, Purpose.WOHNHAUS, Purpose.LADEN, Purpose.TURMHAUS,
            Purpose.RATHAUS, Purpose.WOHNHAUS, Purpose.WERKSTATT, Purpose.LAGER, Purpose.SCHMIEDE, Purpose.WOHNHAUS);
        int[] widths = {13, 8, 10, 9, 11, 14, 14, 9, 11, 8, 10, 13};
        int total = java.util.stream.IntStream.of(widths).limit(6).sum();
        int depth = 20;
        int road = 6;
        int rise = 9;
        Scene scene = new Scene(total + 12, 54, 2 * (depth + road));
        for (int x = 0; x < scene.width; x++) {
            for (int z = 0; z < scene.depth; z++) {
                boolean upper = z < depth + road;
                int top = upper ? 1 + rise : 1;
                int inRow = z % (depth + road);
                boolean paved = inRow >= depth || x < 6 || x >= total + 6;
                String stone = List.of("cobblestone", "cobblestone", "andesite", "stone_bricks", "gravel").get(Math.floorMod(x * 31 + z * 17 + x * z, 5));
                for (int y = 0; y <= top; y++) {
                    scene.put(x, y, z, y < top ? z == depth + road - 1 ? y % 5 == 4 ? "stone_bricks" : stone.equals("gravel") ? "andesite" : stone : "dirt" : paved ? stone : ground(style));
                }
                if (z == depth + road - 1) {
                    scene.put(x, top + 1, z, x % 6 == 0 ? "stone_bricks" : "stone_brick_wall[up=true,east=low,west=low]");
                    if (x % 12 == 0) {
                        scene.put(x, top + 2, z, "lantern");
                    }
                }
            }
        }
        for (int row = 0; row < 2; row++) {
            int left = 6;
            List<Street.Front> neighbours = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                int width = widths[row * 6 + i];
                int half = width / 2;
                boolean first = i == 0;
                boolean last = i == 5;
                Site site = new Site(12, Side.SOUTH, new Site.Survey() {
                    @Override
                    public boolean owns(int x, int z) {
                        return x >= -half && x < width - half && z >= -depth / 2 && z < depth - depth / 2;
                    }

                    @Override
                    public boolean neighbour(int x, int z) {
                        return x < -half && !first || x >= width - half && !last;
                    }

                    @Override
                    public boolean street(int x, int z) {
                        return x < -half && first || x >= width - half && last;
                    }
                });
                Commission order = new Commission(site, purposes.get(row * 6 + i), style, 2 + (i * 2 + row) % 4, 4, seed + row * 6 + i, festive);
                int shiftX = left + half;
                int shiftZ = row * (depth + road) + depth / 2;
                int shiftY = row == 0 ? 1 + rise : 1;
                Street.plan(order, neighbours).ifPresent(house -> {
                    neighbours.addFirst(house.front());
                    house.blocks().forEach((pos, block) -> scene.put(pos.x() + shiftX, pos.y() + shiftY, pos.z() + shiftZ, block));
                });
                left += width;
            }
        }
        return scene;
    }

    /** Zwölf Häuser eines Stils an dem Ort, an dem er zu Hause ist. */
    private static BufferedImage style(BlockModels models, long seed, Style style) {
        List<BufferedImage> tiles = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            Purpose purpose = Purpose.values()[i % Purpose.values().length];
            boolean festive = i % 4 == 3;
            Commission order = new Commission(home(style, i), purpose, style, 1 + (i * 3 + 2) % 5, 2 + i * 7 % 4, style.ordinal() * 1000 + seed * 100 + i, festive);
            House house = House.plan(order).orElseThrow();
            tiles.add(new Camera(scene(house), models, i % 2 == 0 ? 38 : -38, 27, 15).shoot(Camera.Hour.TAG));
            labels.add(purpose.title + ", Stufe " + order.stage() + (festive ? ", geschmückt" : "") + ", Nr. " + order.seed());
        }
        return grid(tiles, labels, 4);
    }

    /** Typische Grundstücke: Moor, Kai, Hang oder ebene Wiese. */
    private static Site home(Style style, int number) {
        return new Site(13, Side.SOUTH, switch (style) {
            case NACHSEND -> survey((x, z) -> true, (x, z) -> -3, (x, z) -> number % 3 != 2 || x + z / 2 < 3);
            case KANALHAFEN -> survey((x, z) -> true, (x, z) -> z < -4 && number % 2 == 0 ? -4 : 0, (x, z) -> z < -4 && number % 2 == 0);
            case FUENFLICHT, HOHENLICHT -> number % 3 == 1 ? survey((x, z) -> true, (x, z) -> z < -3 ? -5 : z < -1 ? -2 : 0, (x, z) -> false)
                : number % 3 == 2 ? survey((x, z) -> true, (x, z) -> Math.max(0, (4 - z) / 3), (x, z) -> false) : survey((x, z) -> true, (x, z) -> 0, (x, z) -> false);
            default -> survey((x, z) -> true, (x, z) -> 0, (x, z) -> false);
        });
    }

    /** Längsschnitt: Die Hälfte vor der Kamera fehlt. */
    private static BufferedImage section(BlockModels models, long seed, Style style, Purpose purpose) {
        House house = House.plan(new Commission(home(style, 1), purpose, style, 4, 5, seed)).orElseThrow();
        Scene whole = scene(house);
        List<BufferedImage> tiles = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        tiles.add(new Camera(whole, models, 32, 24, 20).shoot(Camera.Hour.TAG));
        labels.add(style.title + ", " + purpose.title + ", Nr. " + seed);
        int middle = house.order().site().extent() + house.cut();
        Scene cut = scene(house);
        for (int y = 0; y < cut.height; y++) {
            for (int z = middle; z < cut.depth; z++) {
                for (int x = 0; x < cut.width; x++) {
                    cut.cells[cut.cell(x, y, z)] = 0;
                }
            }
        }
        tiles.add(new Camera(cut, models, 14, 22, 26).shoot(Camera.Hour.ABEND));
        labels.add("aufgeschnitten, abends");
        return grid(tiles, labels, 2);
    }

    private static String ground(Style style) {
        return switch (style) {
            case RAUREIFHAFEN, FUENFLICHT -> "snow_block";
            case NACHSEND -> "podzol";
            default -> "moss_block";
        };
    }

    private static BufferedImage close(BlockModels models, long seed, Purpose purpose) {
        House house = House.plan(new Commission(Site.flat(25, 25), purpose, style, 4, 5, seed)).orElseThrow();
        return new Camera(scene(house), models, 32, 24, 44).shoot(Camera.Hour.TAG);
    }

    static BufferedImage grid(List<BufferedImage> tiles, List<String> labels, int columns) {
        int width = tiles.stream().mapToInt(BufferedImage::getWidth).max().orElseThrow();
        int rows = (tiles.size() + columns - 1) / columns;
        int[] heights = new int[rows];
        int total = 0;
        for (int row = 0; row < rows; row++) {
            for (int i = row * columns; i < Math.min(tiles.size(), (row + 1) * columns); i++) {
                heights[row] = Math.max(heights[row], tiles.get(i).getHeight() + 24);
            }
            total += heights[row];
        }
        BufferedImage image = new BufferedImage(width * columns, total, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        graphics.setColor(new Color(0xd3e1ee));
        graphics.fillRect(0, 0, image.getWidth(), total);
        int y = 0;
        for (int row = 0; row < rows; row++) {
            for (int i = row * columns; i < Math.min(tiles.size(), (row + 1) * columns); i++) {
                BufferedImage tile = tiles.get(i);
                int x = i % columns * width;
                graphics.drawImage(tile, x + (width - tile.getWidth()) / 2, y + heights[row] - 24 - tile.getHeight(), null);
                graphics.setColor(new Color(0x24303c));
                graphics.drawString(labels.get(i), x + 10, y + heights[row] - 8);
            }
            y += heights[row];
        }
        graphics.dispose();
        return image;
    }

    // ----------------------------------------------------------------------- Szene

    /** Das Haus auf seinem Grundstück im Schnee. */
    static Scene scene(House house) {
        Site site = house.order().site();
        Map<Pos, String> blocks = house.blocks();
        int top = blocks.keySet().stream().mapToInt(Pos::y).max().orElseThrow() + 3;
        int reach = site.extent();
        Scene scene = new Scene(2 * reach + 1, GROUND + top, 2 * reach + 1);
        Set<Pos> columns = new HashSet<>();
        blocks.keySet().forEach(pos -> columns.add(new Pos(pos.x(), 0, pos.z())));
        int lowest = columns.stream().mapToInt(pos -> site.height(pos.x(), pos.z())).min().orElseThrow();
        for (int z = -reach; z <= reach; z++) {
            for (int x = -reach; x <= reach; x++) {
                if (!site.owns(x, z) || !isNear(columns, x, z) && !house.gardenColumns().contains(new Pos(x, 0, z))) {
                    continue;
                }
                int height = site.height(x, z);
                String above = blocks.getOrDefault(new Pos(x, height + 1, z), "air");
                boolean covered = above.matches(".*(planks|stone|andesite|bricks|_log.*|_stairs.*)");
                for (int y = Math.min(lowest, 0) - 2; y <= height; y++) {
                    scene.put(x + reach, y + GROUND, z + reach, y == height ? covered || site.water(x, z) ? "dirt" : ground(house.order().style()) : "dirt");
                }
                if (site.water(x, z)) {
                    for (int y = height + 1; y < 0; y++) {
                        scene.put(x + reach, y + GROUND, z + reach, house.order().style() == Style.NACHSEND ? "green_stained_glass" : "light_blue_stained_glass");
                    }
                }
            }
        }
        blocks.forEach((pos, block) -> scene.put(pos.x() + reach, pos.y() + GROUND, pos.z() + reach, block));
        return scene;
    }

    private static boolean isNear(Set<Pos> columns, int x, int z) {
        for (int i = 0; i < 25; i++) {
            if (columns.contains(new Pos(x + i % 5 - 2, 0, z + i / 5 - 2))) {
                return true;
            }
        }
        return false;
    }
}
