package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Ein Pokerraum. Das Haus liefert ihn relativ zur Mitte des Grundstücks, {@link Dens} merkt ihn sich in Koordinaten der Welt.
 *
 * @param low   Ecke des Innenraums, wo die Füße stehen
 * @param high  gegenüberliegende Ecke unter der Decke, gehört noch dazu
 * @param table Blöcke, die zusammen die Tischplatte bilden
 * @param seats Blöcke, in denen die Füße der Spieler stehen, reihum. Mindestens vier
 */
public record Den(Pos low, Pos high, List<Pos> table, List<Pos> seats) {

    /** Eines von so vielen geeigneten Häusern hat einen Pokerraum. */
    static final int RARITY = 25;
    private static final int LEAST_WEALTH = 3;
    private static final Set<Purpose> SUITED = EnumSet.of(Purpose.GASTHAUS, Purpose.LADEN, Purpose.LAGER, Purpose.HAFENHAUS);

    public Den {
        table = List.copyOf(table);
        seats = List.copyOf(seats);
    }

    /**
     * Soll dieses neue Haus einen Pokerraum bekommen? Nur vor dem Bau fragen und die Antwort mit dem Auftrag speichern. Gibt
     * es im Ort schon einen, gar nicht erst fragen.
     */
    public static boolean fallsTo(Commission order) {
        return SUITED.contains(order.purpose()) && order.wealth() >= LEAST_WEALTH
            && new Dice(order.seed()).of("pokerraum").next(RARITY) == 0;
    }

    /** Um so viele Vierteldrehungen um die Mitte des Grundstücks gedreht. */
    Den turned(int turns) {
        return with(pos -> Blueprint.turn(pos.x(), pos.y(), pos.z(), turns));
    }

    public Den moved(int dx, int dy, int dz) {
        return with(pos -> new Pos(pos.x() + dx, pos.y() + dy, pos.z() + dz));
    }

    private Den with(UnaryOperator<Pos> change) {
        Pos a = change.apply(low);
        Pos b = change.apply(high);
        return new Den(new Pos(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z())),
            new Pos(Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z())),
            table.stream().map(change).toList(), seats.stream().map(change).toList());
    }

    /** Liegt dieser Block im Raum? */
    public boolean contains(int x, int y, int z) {
        return x >= low.x() && x <= high.x() && y >= low.y() && y <= high.y() && z >= low.z() && z <= high.z();
    }

    /** Ecken, Tisch und Plätze, getrennt durch Schrägstriche. */
    String write() {
        return Stream.of(List.of(low, high), table, seats).map(spots -> spots.stream()
            .map(pos -> pos.x() + "," + pos.y() + "," + pos.z()).collect(Collectors.joining(" "))).collect(Collectors.joining("/"));
    }

    /** Wirft {@link IllegalArgumentException}, wenn der Text nicht von {@link #write} stammt. */
    static Den read(String text) {
        List<List<Pos>> groups = new ArrayList<>();
        for (String group : text.split("/")) {
            groups.add(Stream.of(group.split(" ")).map(Den::pos).toList());
        }
        if (groups.size() != 3 || groups.getFirst().size() != 2) {
            throw new IllegalArgumentException("Kein Pokerraum: " + text);
        }
        return new Den(groups.getFirst().getFirst(), groups.getFirst().getLast(), groups.get(1), groups.get(2));
    }

    private static Pos pos(String text) {
        int[] parts = Arrays.stream(text.split(",")).mapToInt(Integer::parseInt).toArray();
        if (parts.length != 3) {
            throw new IllegalArgumentException("Keine Stelle: " + text);
        }
        return new Pos(parts[0], parts[1], parts[2]);
    }
}
