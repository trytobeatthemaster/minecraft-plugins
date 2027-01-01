package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Backup;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.hausbau.Side;
import io.github.trytobeatthemaster.serverplugin.hausbau.Street;
import io.github.trytobeatthemaster.serverplugin.hausbau.Terrain;
import io.github.trytobeatthemaster.serverplugin.siedlung.Draftsman.Order;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Town;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.Deed.Doing;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.Deed.State;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;

/**
 * Rechnet aus, was auf einem Bauplatz zu tun ist, und hebt alles dafür Nötige auf, bevor sich ein Block ändert. Läuft im Hintergrund.
 */
final class Planner {

    /** Auf diesem Platz geht es nicht. */
    static final class Unfit extends Exception {
        Unfit(String message) {
            super(message);
        }
    }

    /**
     * @param old    null beim ersten Spatenstich
     * @param chunks nur dann nötig
     * @param marks  was jeder Chunk des Platzes zeigt, nach {@link Backup#chunkKey}
     * @param others alle anderen Bauten des Orts
     * @param mayDen es gibt hier noch keinen Pokerraum
     */
    record Request(Town town, int building, String work, String look, Look target, Parcel parcel, Deed old,
                   Map<Long, ChunkSnapshot> chunks, Map<Long, Integer> marks, List<Deed> others, boolean mayDen, int minHeight,
                   int maxHeight) {
    }

    /**
     * @param old       was wegkommt, nach Stelle, auch der Weg unter dem Pflaster
     * @param materials Bausteine aller Blöcke, die vorkommen
     */
    record Design(Town town, Deed deed, Backup before, Rework plan, Map<Pos, Material> old, Map<String, Material> materials) {

        /** Setzt nur diese Stellen wieder ein. */
        Design mending(Set<Pos> missing) {
            return new Design(town, deed, before, Rework.mending(plan.target(), missing), old, materials);
        }
    }

    private final Studio studio;

    Planner(Studio studio) {
        this.studio = studio;
    }

    private static Terrain.Plot untouched(Tract tract, List<Deed> others) {
        return new Terrain.Plot() {
            @Override
            public int extent() {
                return tract.extent();
            }

            @Override
            public Side street() {
                return tract.street();
            }

            /** Den Weg eines anderen Baus hat kein Spieler angelegt. */
            @Override
            public boolean owns(int dx, int dz) {
                int x = tract.parcel().x() + dx;
                int z = tract.parcel().z() + dz;
                return tract.owns(dx, dz) && others.stream().noneMatch(deed -> deed.parcel().owns(x, z));
            }

            @Override
            public String name(int dx, int dy, int dz) {
                return tract.name(dx, dy, dz);
            }
        };
    }

    /** Neubau, Ausbau, Herrichten oder Weiterbauen. */
    Design build(Request request) throws IOException, Unfit {
        Archive archive = Archive.of(request.town);
        int number = request.building;
        Parcel parcel = request.parcel;
        Tract tract = new Tract(parcel);
        Backup before;
        Deed deed = request.old;
        if (deed == null) {
            if (parcel.floor() + Terrain.BOTTOM <= request.minHeight || parcel.floor() + Terrain.TOP + 2 >= request.maxHeight) {
                throw new Unfit("Über oder unter dem Platz ist nicht genug Raum");
            }
            before = Backup.capture(request.chunks, parcel.x(), parcel.floor(), parcel.z(), tract.extent() + 1, Terrain.BOTTOM, Terrain.TOP + 1);
            if (studio.needsVirginSoil(request.work)) {
                try {
                    Terrain.check(before, untouched(tract, request.others));
                } catch (Terrain.Unfit e) {
                    throw new Unfit(e.getMessage());
                }
            }
            before.write(archive.before(number));
            long seed = studio.choose(order(request, seed(request.town, number), false, request.target), before, neighbours(request));
            boolean den = request.mayDen && studio.wantsDen(order(request, seed, false, request.target), before);
            deed = new Deed(number, request.work, parcel, seed, request.look, List.of(), null, Doing.BAUT, den);
        } else {
            before = Backup.read(archive.before(number));
        }
        Drawing target;
        if (deed.stand() > 0 && deed.target().equals(request.target)) {
            // Angefangen oder nach einem Absturz unvollständig: Es gilt, was damals gezeichnet wurde
            target = Drawing.read(archive.drawing(number, deed.stand()));
        } else {
            State state;
            if (deed.stand() > 0 && deed.target().ruin() && deed.whole() != null && !request.target.ruin()) {
                target = Drawing.read(archive.whole(number));
                state = deed.whole();
            } else {
                Drawn drawn = draw(request, deed, before);
                target = drawn.drawing();
                state = drawn.state(request.target);
            }
            State whole = null;
            if (request.target.ruin()) {
                Look look = new Look(request.target.stage(), false);
                Drawn restored = studio.draw(order(request, deed, look), before).orElseThrow();
                restored.drawing().write(archive.whole(number));
                whole = restored.state(look);
            }
            deed = deed.next(state);
            deed = whole == null ? deed : new Deed(number, deed.work(), parcel, deed.seed(), deed.look(), deed.states(), whole, Doing.BAUT, deed.den());
            target.write(archive.drawing(number, deed.stand()));
        }
        deed = deed.doing(Doing.BAUT);
        // Ab jetzt darf sich die Welt ändern
        deed.write(archive.deed(number));
        List<Drawing> olds = new ArrayList<>();
        Rework plan = Rework.between(shown(request.marks, archive, deed, target, olds), target, olds);
        return design(request.town, deed, before, plan, olds);
    }

    /** Was der Ort unter diesem Bau schon liegen hatte. */
    private Map<Pos, String> replaced(Town town, Deed deed) {
        Look look = deed.target();
        return studio.replaces(new Order(town, deed.work(), look.stage(), look.ruin(), deed.parcel(), deed.seed(), deed.look(), deed.den()));
    }

    private Drawn draw(Request request, Deed deed, Backup before) throws IOException, Unfit {
        Archive archive = Archive.of(request.town);
        if (deed.stand() > 0) {
            // Zeichnet diese Fassung des Plugins das Haus noch so, wie es dasteht?
            Drawing standing = Drawing.read(archive.drawing(deed.building(), deed.stand()));
            Optional<Drawn> same = studio.draw(order(request, deed, deed.target()), before);
            if (same.isEmpty() || !same.get().drawing().blocks().equals(standing.blocks())) {
                State last = deed.states().getLast();
                return new Drawn(standing, last.rooms(), last.front(), last.den(), Set.copyOf(last.garden()));
            }
        }
        return studio.draw(order(request, deed, request.target), before)
            .orElseThrow(() -> new Unfit("Auf diesem Bauplatz hat " + request.work + " keinen Platz"));
    }

    private static Order order(Request request, Deed deed, Look look) {
        return order(request, deed.seed(), deed.den(), look);
    }

    private static Order order(Request request, long seed, boolean den, Look look) {
        return new Order(request.town, request.work, look.stage(), look.ruin(), request.parcel, seed, request.look, den);
    }

    private static long seed(Town town, int building) {
        return (town.id() + " " + town.x() + " " + town.z()).hashCode() * 0x9e3779b97f4a7c15L + building * 0x632be59bd9b4e019L;
    }

    private static List<Street.Front> neighbours(Request request) {
        List<Street.Front> fronts = new ArrayList<>();
        for (int number : request.parcel.neighbours()) {
            for (Deed other : request.others) {
                Street.Front front = other.building() == number && other.isOurs() ? other.states().getLast().front() : null;
                if (front != null) {
                    fronts.add(front.raised(other.parcel().floor() - request.parcel.floor()));
                }
            }
        }
        return fronts;
    }

    /** Welche Zeichnung eine Spalte gerade zeigt, siehe {@link Rework#between}. */
    private static Function<Pos, Drawing> shown(Map<Long, Integer> marks, Archive archive, Deed deed, Drawing target,
                                                List<Drawing> olds) throws IOException {
        Map<Integer, Drawing> drawings = new HashMap<>();
        drawings.put(deed.stand(), target);
        for (int mark : marks.values()) {
            if (mark > 0 && !drawings.containsKey(mark)) {
                Drawing old = Drawing.read(archive.drawing(deed.building(), mark));
                drawings.put(mark, old);
                olds.add(old);
            }
        }
        Parcel parcel = deed.parcel();
        return column -> drawings.get(marks.getOrDefault(Backup.chunkKey(parcel.x() + column.x(), parcel.z() + column.z()), 0));
    }

    private Design design(Town town, Deed deed, Backup before, Rework plan, List<Drawing> olds) {
        Map<String, Material> materials = new HashMap<>();
        plan.target().blocks().values().forEach(state -> material(materials, state));
        Map<Pos, Material> old = new HashMap<>();
        for (Drawing drawing : olds) {
            drawing.blocks().forEach((pos, state) -> old.put(pos, material(materials, state)));
        }
        replaced(town, deed).forEach((pos, state) -> old.putIfAbsent(pos, material(materials, state)));
        return new Design(town, deed, before, plan, old, materials);
    }

    private static Material material(Map<String, Material> materials, String state) {
        return materials.computeIfAbsent(state, text -> Bukkit.createBlockData(text).getMaterial());
    }

    /** Zum Nachsehen und Ausbessern: noch ohne Arbeit, {@link Rework#mending} kommt danach. */
    Design inspect(Town town, Deed deed) throws IOException {
        Archive archive = Archive.of(town);
        Drawing target = Drawing.read(archive.drawing(deed.building(), deed.stand()));
        return design(town, deed, Backup.read(archive.before(deed.building())), Rework.mending(target, Set.of()), List.of());
    }

    /** Alles zurück. Der Plan enthält alle Spalten, in denen je gebaut wurde, und kennt den letzten Zustand. */
    Design undo(Town town, Deed deed) throws IOException {
        Archive archive = Archive.of(town);
        Deed leaving = deed.doing(Doing.KOMMT_WEG);
        leaving.write(archive.deed(deed.building()));
        List<Drawing> drawings = new ArrayList<>();
        for (int stand = 1; stand <= deed.stand(); stand++) {
            drawings.add(Drawing.read(archive.drawing(deed.building(), stand)));
        }
        Drawing last = drawings.removeLast();
        return design(town, leaving, Backup.read(archive.before(deed.building())), Rework.leaving(last, drawings), drawings);
    }
}
