package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import com.google.gson.Gson;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Den;
import io.github.trytobeatthemaster.serverplugin.hausbau.Street;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Was sich die Welt über einen Bau merkt.
 *
 * <p>Diese Datei ist sofort auf der Platte, die Welt erst beim nächsten Speichern. Deshalb hat jeder Zustand eine Nummer, und jeder
 * Chunk merkt sich, welchen er zeigt. Nach einem Absturz sieht man daran, was fehlt. Zu jeder Nummer liegt die Zeichnung daneben.
 *
 * @param seed   gewählt beim ersten Entwurf
 * @param look   gewünschtes Aussehen aus dem Stadtentwurf
 * @param states alle Zustände seit dem ersten Spatenstich, der letzte steht oder entsteht gerade
 * @param whole  bei einer Ruine: wie es nach dem Herrichten aussieht, sonst null
 * @param den    mit Pokerraum, wo einer hineinpasst. Fehlt in Dateien von früher, dann gibt es keinen
 */
record Deed(int building, String work, Parcel parcel, long seed, String look, List<State> states, State whole, Doing doing, boolean den) {

    private static final Gson GSON = new Gson();
    /** So zeigt sich ein Chunk, in dem alles zurückgenommen ist. */
    static final int GONE = -1;

    enum Doing {
        BAUT, STEHT, KOMMT_WEG, WEG,
        /** So viel umgebaut, dass es jetzt den Spielern gehört */
        SPIELER
    }

    /**
     * @param front  null, wenn es kein Haus ist
     * @param den    Pokerraum, null ohne
     * @param garden Spalten mit y = 0, in denen die Bewohner umräumen dürfen
     */
    record State(Look look, Furnishing rooms, Street.Front front, Den den, List<Pos> garden) {

        State {
            garden = garden == null ? List.of() : List.copyOf(garden);
        }

        State(Look look, Furnishing rooms, Street.Front front) {
            this(look, rooms, front, null, List.of());
        }
    }

    Deed {
        states = List.copyOf(states);
    }

    /** Nummer des letzten Zustands. Der erste hat 1, ein Chunk mit 0 zeigt noch gar nichts. */
    int stand() {
        return states.size();
    }

    /** So ist es auf den Chunks vermerkt, wenn alles fertig ist. */
    int mark() {
        return isLeaving() ? GONE : stand();
    }

    boolean isLeaving() {
        return doing == Doing.KOMMT_WEG || doing == Doing.WEG;
    }

    /** Gehört dem Ort und steht oder entsteht. */
    boolean isOurs() {
        return doing == Doing.BAUT || doing == Doing.STEHT;
    }

    Look target() {
        return states.getLast().look;
    }

    /** Was fertig dasteht. */
    Look standing() {
        return doing == Doing.STEHT ? target() : states.size() > 1 ? states.get(states.size() - 2).look : Look.NOTHING;
    }

    /** So weit darf am jetzigen Zustand gebaut werden. */
    double share(Goal goal) {
        return standing().toward(goal).filter(wish -> wish.look().equals(target()) || wish.look().stage() > target().stage())
            .map(wish -> wish.look().equals(target()) ? wish.share() : 1).orElse(0.0);
    }

    /** Während eines Umbaus nur, was dabei bleibt, wo es ist. */
    Furnishing rooms() {
        if (doing == Doing.STEHT) {
            return states.getLast().rooms;
        }
        if (doing != Doing.BAUT || states.size() < 2) {
            return Furnishing.NONE;
        }
        Furnishing old = states.get(states.size() - 2).rooms;
        Furnishing next = states.getLast().rooms;
        return new Furnishing(old.door() != null && old.door().equals(next.door()) ? old.door() : null, both(old.beds(), next.beds()),
            both(old.workplaces(), next.workplaces()), both(old.stores(), next.stores()));
    }

    private static List<Pos> both(List<Pos> old, List<Pos> next) {
        return old.stream().filter(next::contains).toList();
    }

    Deed next(State state) {
        List<State> longer = new ArrayList<>(states);
        longer.add(state);
        return new Deed(building, work, parcel, seed, look, longer, null, Doing.BAUT, den);
    }

    Deed doing(Doing next) {
        return new Deed(building, work, parcel, seed, look, states, whole, next, den);
    }

    void write(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, GSON.toJson(this));
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    static Deed read(Path file) throws IOException {
        try {
            Deed deed = GSON.fromJson(Files.readString(file), Deed.class);
            if (deed == null || deed.states.isEmpty() || deed.parcel == null || deed.doing == null) {
                throw new IOException("Unvollständig: " + file);
            }
            return deed;
        } catch (RuntimeException e) {
            // Auch die Prüfungen der Records melden sich so
            throw new IOException("Unlesbar: " + file, e);
        }
    }
}
