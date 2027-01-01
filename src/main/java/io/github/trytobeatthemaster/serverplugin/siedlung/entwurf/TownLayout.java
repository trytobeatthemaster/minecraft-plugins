package io.github.trytobeatthemaster.serverplugin.siedlung.entwurf;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.github.trytobeatthemaster.serverplugin.hausbau.Garden;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Spot;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Was der Zielplan über die Fläche sagt, in echten Koordinaten: Straßen, Bauplätze mit Tür und was frei bleibt. Vorhaben und Reihenfolge
 * stehen in {@link TownDraft}. Höhen fehlen mit Absicht, die kennt nur das Gelände.
 */
public record TownLayout(int bellX, int bellZ, List<Street> streets, List<Place> places, List<Area> reserved, List<Gate> gates) {

    public record Point(int x, int z) {
    }

    /** Rechteck, maxX und maxZ gehören dazu. */
    public record Area(int minX, int minZ, int maxX, int maxZ) {

        public static Area of(int x, int z, int width, int depth) {
            return new Area(x, z, x + width - 1, z + depth - 1);
        }

        public boolean has(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }

        public boolean meets(Area other) {
            return minX <= other.maxX && maxX >= other.minX && minZ <= other.maxZ && maxZ >= other.minZ;
        }

        public Stream<Point> cells() {
            return IntStream.rangeClosed(minZ, maxZ).boxed().flatMap(z -> IntStream.rangeClosed(minX, maxX).mapToObj(x -> new Point(x, z)));
        }

        public Area grown(int by) {
            return new Area(minX - by, minZ - by, maxX + by, maxZ + by);
        }

        public Area moved(int dx, int dz) {
            return new Area(minX + dx, minZ + dz, maxX + dx, maxZ + dz);
        }

        public int width() {
            return maxX - minX + 1;
        }

        public int depth() {
            return maxZ - minZ + 1;
        }
    }

    /** @param phase 0 für alles, was von Anfang an da ist, siehe {@link TownDraft} */
    public record Street(String id, String name, int width, int phase, List<Point> points) {

        public Street {
            points = List.copyOf(points);
        }
    }

    /**
     * Ein Bauplatz.
     *
     * @param area   ganze Fläche, mit Garten
     * @param door   erstes Feld vor der Tür, schon außerhalb
     * @param garden dieser Streifen von area ist Garten, das Haus steht auf dem Rest
     */
    public record Place(int id, Area area, Side side, Point door, Spot spot, String intent, Garden garden) {

        /** Schmaler und flacher ist kein Haus */
        private static final int SMALLEST = 7;

        public Place {
            boolean alongX = side.dx == 0;
            if (!garden.isNone() && (garden.front(alongX ? area.width() : area.depth()) < SMALLEST
                || garden.back(alongX ? area.depth() : area.width()) < SMALLEST)) {
                throw new IllegalArgumentException("Bauplatz " + id + ": Neben dem Garten bleibt kein Platz für ein Haus");
            }
        }

        public Place(int id, Area area, Side side, Point door, Spot spot, String intent) {
            this(id, area, side, door, spot, intent, Garden.NONE);
        }
    }

    /** Hier führt eine Landstraße aus dem Ort. */
    public record Gate(String name, int x, int z) {
    }

    public TownLayout {
        streets = List.copyOf(streets);
        places = List.copyOf(places);
        reserved = List.copyOf(reserved);
        gates = List.copyOf(gates);
    }

    /** Für einen Ort, der sich seine Plätze selbst sucht. */
    public static TownLayout bare(int bellX, int bellZ) {
        return new TownLayout(bellX, bellZ, List.of(), List.of(), List.of(), List.of());
    }

    public Optional<Place> place(int lot) {
        return places.stream().filter(place -> place.id == lot).findFirst();
    }

    /**
     * @param target Inhalt von {@code zielplan.json}
     * @throws JsonParseException wenn etwas fehlt oder ein Wort unbekannt ist
     */
    public static TownLayout read(String target) {
        try {
            JsonObject root = JsonParser.parseString(target).getAsJsonObject();
            Point bell = point(root.get("startpunkt"));
            List<Street> streets = new ArrayList<>();
            for (JsonObject street : objects(root, "strassen")) {
                List<Point> points = street.getAsJsonArray("punkte").asList().stream().map(TownLayout::point).toList();
                int width = street.get("breite").getAsInt();
                int phase = TownDraft.PHASES.indexOf(street.get("etappe").getAsString());
                if (points.isEmpty() || width < 1 || width > 9 || phase < 0) {
                    throw new JsonParseException("Straße nicht lesbar: " + street.get("kennung"));
                }
                streets.add(new Street(street.get("kennung").getAsString(), street.get("name").getAsString(), width, phase, points));
            }
            List<Place> places = new ArrayList<>();
            for (JsonObject place : objects(root, "bauplaetze")) {
                places.add(new Place(place.get("id").getAsInt(), area(place), side(place.get("seite").getAsString()),
                    point(place.get("tuer")), Spot.find(TownDraft.text(place, "lage", "")).orElse(Spot.ZEILE),
                    TownDraft.text(place, "vorhaben", ""), garden(place)));
            }
            List<Gate> gates = objects(root, "tore").stream().map(gate -> new Gate(gate.get("name").getAsString(),
                point(gate.get("mitte")).x, point(gate.get("mitte")).z)).toList();
            return new TownLayout(bell.x, bell.z, streets, places, objects(root, "bauland").stream().map(TownLayout::area).toList(), gates);
        } catch (IllegalStateException | NullPointerException | IllegalArgumentException | UnsupportedOperationException
                 | IndexOutOfBoundsException e) {
            throw new JsonParseException("Zielplan nicht lesbar: " + e.getMessage(), e);
        }
    }

    private static List<JsonObject> objects(JsonObject root, String key) {
        return root.has(key) ? root.getAsJsonArray(key).asList().stream().map(JsonElement::getAsJsonObject).toList() : List.of();
    }

    private static Point point(JsonElement element) {
        JsonArray pair = element.getAsJsonArray();
        return new Point(pair.get(0).getAsInt(), pair.get(1).getAsInt());
    }

    private static Area area(JsonObject object) {
        JsonArray four = object.getAsJsonArray("rechteck");
        Area area = Area.of(four.get(0).getAsInt(), four.get(1).getAsInt(), four.get(2).getAsInt(), four.get(3).getAsInt());
        if (area.width() < 1 || area.depth() < 1) {
            throw new JsonParseException("Rechteck ohne Fläche: " + four);
        }
        return area;
    }

    /** {@code "garten": {"lage": "hinten", "tiefe": 6}}, darf fehlen. */
    private static Garden garden(JsonObject place) {
        if (!place.has("garten")) {
            return Garden.NONE;
        }
        JsonObject garden = place.getAsJsonObject("garten");
        String where = garden.get("lage").getAsString();
        return new Garden(switch (where) {
            case "hinten" -> Garden.Place.BEHIND;
            case "links" -> Garden.Place.LEFT;
            case "rechts" -> Garden.Place.RIGHT;
            default -> throw new JsonParseException("Unbekannte Lage eines Gartens: " + where);
        }, garden.get("tiefe").getAsInt());
    }

    private static Side side(String word) {
        return switch (word) {
            case "nord" -> Side.NORTH;
            case "ost" -> Side.EAST;
            case "sued" -> Side.SOUTH;
            case "west" -> Side.WEST;
            default -> throw new JsonParseException("Unbekannte Straßenseite: " + word);
        };
    }
}
