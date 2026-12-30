package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Orte, von denen Balduin erzählen kann, gelesen aus der Fundortliste der Strukturen. */
final class Rumors {

    /** Ein bekannter Ort. */
    record Place(String id, String world, int x, int z) {

        String key() {
            return id + "@" + world + "," + x + "," + z;
        }

        String title() {
            return TITLES.getOrDefault(id, Character.toUpperCase(id.charAt(0)) + id.substring(1));
        }

        double distance(double fromX, double fromZ) {
            return Math.hypot(x - fromX, z - fromZ);
        }
    }

    private static final Map<String, String> TITLES = Map.of("riesenbaum", "Riesiger Weihnachtsbaum",
        "werkstatt", "Werkstatt des Weihnachtsmanns", "schlitten", "Rentierschlitten", "nussknacker", "Nussknacker-Tor");
    private static final String[] DIRECTIONS = {
        "Osten", "Südosten", "Süden", "Südwesten", "Westen", "Nordwesten", "Norden", "Nordosten"};

    private Rumors() {
    }

    /** Zeilen der Form "eispalast;world;120;64;-300", alles andere wird übersprungen. */
    static List<Place> parse(List<String> lines) {
        List<Place> places = new ArrayList<>();
        for (String line : lines) {
            String[] parts = line.split(";");
            if (parts.length != 5 || parts[0].isBlank()) {
                continue;
            }
            try {
                places.add(new Place(parts[0], parts[1], Integer.parseInt(parts[2]), Integer.parseInt(parts[4])));
            } catch (NumberFormatException e) {
                // Halb geschriebene Zeile
            }
        }
        return places;
    }

    /** Nächster Ort, den der Spieler noch nicht kennt und vor dem er nicht schon steht. */
    static Optional<Place> next(List<Place> places, Set<String> known, String world, double x, double z, int range) {
        return places.stream()
            .filter(place -> place.world().equals(world) && !known.contains(place.key()))
            .filter(place -> place.distance(x, z) <= range && place.distance(x, z) > 48)
            .min(Comparator.comparingDouble(place -> place.distance(x, z)));
    }

    /** Himmelsrichtung, in Minecraft zeigt +x nach Osten und +z nach Süden. */
    static String direction(double dx, double dz) {
        return DIRECTIONS[Math.floorMod(Math.round(Math.toDegrees(Math.atan2(dz, dx)) / 45), 8)];
    }

    /** Zum Beispiel "Eispalast, Nordosten, 340 Blöcke". */
    static String describe(Place place, double x, double z) {
        return place.title() + ", " + direction(place.x() - x, place.z() - z) + ", "
            + Math.round(place.distance(x, z) / 10) * 10 + " Blöcke";
    }
}
