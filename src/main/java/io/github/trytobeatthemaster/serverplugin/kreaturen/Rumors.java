package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.weihnachten.ChristmasModule.Place;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Orte, von denen Balduin erzählen kann, aus den Fundorten der Strukturen. */
final class Rumors {

    private static final String[] DIRECTIONS = {
        "Osten", "Südosten", "Süden", "Südwesten", "Westen", "Nordwesten", "Norden", "Nordosten"};

    private Rumors() {
    }

    /** Merkt sich ein Spieler für schon erzählte Orte. */
    static String key(Place place) {
        return place.id() + "@" + place.world() + "," + place.x() + "," + place.z();
    }

    static double distance(Place place, double x, double z) {
        return Math.hypot(place.x() - x, place.z() - z);
    }

    /** Nächster Ort, den der Spieler noch nicht kennt und vor dem er nicht schon steht. */
    static Optional<Place> next(List<Place> places, Set<String> known, String world, double x, double z, int range) {
        return places.stream()
            .filter(place -> place.world().equals(world) && !known.contains(key(place)))
            .filter(place -> distance(place, x, z) <= range && distance(place, x, z) > 48)
            .min(Comparator.comparingDouble(place -> distance(place, x, z)));
    }

    /** Himmelsrichtung, in Minecraft zeigt +x nach Osten und +z nach Süden. */
    static String direction(double dx, double dz) {
        return DIRECTIONS[Math.floorMod(Math.round(Math.toDegrees(Math.atan2(dz, dx)) / 45), 8)];
    }

    /** Zum Beispiel "Eispalast, Nordosten, 340 Blöcke". */
    static String describe(Place place, double x, double z) {
        return place.title() + ", " + direction(place.x() - x, place.z() - z) + ", "
            + Math.round(distance(place, x, z) / 10) * 10 + " Blöcke";
    }
}
