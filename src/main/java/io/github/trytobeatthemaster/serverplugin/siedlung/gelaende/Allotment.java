package io.github.trytobeatthemaster.serverplugin.siedlung.gelaende;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.gelaende.Piece.Tile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Was schon vergeben ist, {@code plaetze.json}. Bleibt für immer, sonst ginge ein Bau nach einem Neustart woanders weiter. */
final class Allotment {

    /** Ausgetretene Wege stehen nicht in der Rechnung. Damit sie sich nie mit einem Bau von dort treffen, fangen sie so hoch an */
    static final int FIRST_PATH = 1_000_001;
    private static final Gson GSON = new Gson();

    private int nextPath = FIRST_PATH;
    /** Bauplatz je Bau, auch für Pflaster und Laternen, aber ohne die ausgetretenen Wege */
    final Map<Integer, Parcel> parcels = new LinkedHashMap<>();
    /** Dasselbe für Häuser, mit Tür */
    final Map<Integer, Fit> fits = new LinkedHashMap<>();
    final List<Piece> paths = new ArrayList<>();
    /** Bau, der ein Wegstück gepflastert hat, nach dessen Nummer */
    final Map<Integer, Integer> paved = new LinkedHashMap<>();
    /** Wegstücke, die schon auf der Karte liegen. Dort gibt es nichts zu bauen, nur zu pflastern */
    final Set<Integer> there = new LinkedHashSet<>();
    /** Reihe Laternen je Bau */
    final Map<Integer, List<Tile>> lamps = new LinkedHashMap<>();
    /** Straßen, die der Ort inzwischen braucht */
    final Set<String> opened = new LinkedHashSet<>();
    /** An diesen Wegstücken stehen schon Laternen */
    final List<Integer> lit = new ArrayList<>();

    Piece lay(Piece drafted) {
        Piece piece = drafted.numbered(nextPath++);
        paths.add(piece);
        return piece;
    }

    Piece path(int number) {
        // Die Nummern sind lückenlos
        int index = number - FIRST_PATH;
        return index < 0 || index >= paths.size() ? null : paths.get(index);
    }

    /** Für das Schreiben im Hintergrund, während hier schon Neues dazukommt. */
    Allotment copy() {
        Allotment copy = new Allotment();
        copy.nextPath = nextPath;
        copy.parcels.putAll(parcels);
        copy.fits.putAll(fits);
        copy.paths.addAll(paths);
        copy.paved.putAll(paved);
        copy.there.addAll(there);
        copy.lamps.putAll(lamps);
        copy.opened.addAll(opened);
        copy.lit.addAll(lit);
        return copy;
    }

    String write() {
        return GSON.toJson(this);
    }

    /** Wirft JsonParseException, wenn der Inhalt nicht stimmt. */
    static Allotment read(String json) {
        try {
            Allotment read = GSON.fromJson(json, Allotment.class);
            if (read == null || read.nextPath != FIRST_PATH + read.paths.size() || read.parcels.containsValue(null)
                || read.fits.containsValue(null) || read.lamps.containsValue(null)) {
                throw new JsonParseException("Bauplätze unvollständig");
            }
            for (int i = 0; i < read.paths.size(); i++) {
                if (read.paths.get(i).number() != FIRST_PATH + i) {
                    throw new JsonParseException("Wegstücke durcheinander");
                }
            }
            return read;
        } catch (IllegalStateException | NullPointerException | IllegalArgumentException e) {
            throw new JsonParseException("Bauplätze nicht lesbar", e);
        }
    }
}
