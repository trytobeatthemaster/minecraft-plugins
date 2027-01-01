package io.github.trytobeatthemaster.serverplugin.siedlung.lager;

import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Spots;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.siedlung.Props;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.Works;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Good;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Store;
import java.util.List;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;

/**
 * Zeigt das Lager des Orts: Kiste zum Anklicken und Stapel, die mit dem Bestand wachsen. Was da liegt, ist nur ein Bild vom
 * {@link Store}, herausnehmen kann es niemand.
 */
public final class Depot {

    /** Würfel je Stapel, in zwei Lagen */
    private static final int CUBES = 8;
    private static final double SIZE = 0.44;
    /** Bauart der Stapel, je Gut ein Feld von einem Block, die Kiste steht in der Mitte */
    private static final List<Pile> PILES = List.of(new Pile(Good.HOLZ, Material.SPRUCE_LOG, -2, 0),
        new Pile(Good.STEIN, Material.COBBLESTONE, -1, 0), new Pile(Good.NAHRUNG, Material.HAY_BLOCK, 1, 0),
        new Pile(Good.WOLLE, Material.WHITE_WOOL, 2, 0), new Pile(Good.METALL, Material.RAW_IRON_BLOCK, 1, 1));
    private static final int NEAREST = 5;
    private static final int FARTHEST = 14;

    private record Pile(Good good, Material block, int x, int z) {
    }

    private final Props props;
    private Entity button;
    private Location shown;

    public Depot(NamespacedKey key) {
        props = new Props(key);
    }

    /** Wo das Lager steht, null solange dort nichts geladen ist oder kein Platz ist. */
    public Location place(Township town, Works works) {
        Location inside = town.settlement().buildings().stream().filter(building -> building.work().equals("lager") && !building.ruin())
            .map(building -> works.rooms(town.town(), building.number())).flatMap(rooms -> rooms.stream())
            .flatMap(rooms -> rooms.stores().stream()).findFirst().orElse(null);
        if (inside != null) {
            return inside.isChunkLoaded() ? inside : null;
        }
        if (town.page().depot == null) {
            town.page().depot = search(town, NEAREST, FARTHEST, 2, 1);
        }
        return resolve(town, town.page().depot);
    }

    public static Location resolve(Township town, Point point) {
        if (point == null || town.world() == null || !town.world().isChunkLoaded(point.x() >> 4, point.z() >> 4)) {
            return null;
        }
        return new Location(town.world(), point.x() + 0.5, point.y(), point.z() + 0.5);
    }

    /** Ebene, freie Stelle nah an der Glocke, null wenn es keine gibt. Verändert nichts. */
    public static Point search(Township town, int nearest, int farthest, int halfWidth, int halfDepth) {
        Location bell = town.bell();
        if (bell == null) {
            return null;
        }
        for (int ring = nearest; ring <= farthest; ring++) {
            for (int step = 0; step < 16; step++) {
                double angle = step * Math.PI / 8;
                Location middle = town.ground(Math.floor(bell.getX() + ring * Math.cos(angle)) + 0.5,
                    Math.floor(bell.getZ() + ring * Math.sin(angle)) + 0.5);
                if (middle != null && Math.abs(middle.getY() - bell.getY()) <= 3 && even(town, middle, halfWidth, halfDepth)) {
                    return Spots.point(middle);
                }
            }
        }
        return null;
    }

    private static boolean even(Township town, Location middle, int halfWidth, int halfDepth) {
        for (int x = -halfWidth; x <= halfWidth; x++) {
            for (int z = -halfDepth; z <= halfDepth; z++) {
                Location spot = town.ground(middle.getX() + x, middle.getZ() + z);
                if (spot == null || spot.getY() != middle.getY() || !spot.getBlock().isEmpty() && !spot.getBlock().isReplaceable()) {
                    return false;
                }
            }
        }
        return true;
    }

    /** @param sites Hier können Spieler Bündel mitnehmen */
    public void show(Township town, Location foot, boolean sites) {
        shown = foot;
        Store store = town.settlement().store();
        String looks = foot.getBlockX() + " " + foot.getBlockY() + " " + foot.getBlockZ() + " " + sites
            + PILES.stream().map(pile -> pile.good().ordinal() + ":" + cubes(store, pile.good()) + ":" + store.get(pile.good()))
                .collect(Collectors.joining(" "));
        props.show(looks, () -> build(town, foot, store, sites));
    }

    private static int cubes(Store store, Good good) {
        return store.get(good) == 0 ? 0 : Math.max(1, (int) Math.round(CUBES * Math.min(1, store.level(good))));
    }

    private void build(Township town, Location foot, Store store, boolean sites) {
        Location corner = foot.clone().subtract(0.5, 0, 0.5);
        props.block(corner.clone().add(0.05, 0, 0.05), Material.BARREL.createBlockData(), 0.9, 0.9, 0.9);
        for (Pile pile : PILES) {
            for (int i = 0; i < cubes(store, pile.good()); i++) {
                props.block(corner.clone().add(pile.x() + 0.04 + 0.48 * (i % 2), SIZE * (i / 4), pile.z() + 0.04 + 0.48 * (i / 2 % 2)),
                    pile.block().createBlockData(), SIZE, SIZE, SIZE);
            }
        }
        Component text = Component.text("Lager von " + town.town().name(), NamedTextColor.GOLD);
        for (Good good : Good.values()) {
            if (good.raw()) {
                text = text.appendNewline().append(Component.text(good.title() + " " + store.get(good), NamedTextColor.GRAY));
            }
        }
        text = text.appendNewline().append(Component.text(sites ? "Klick: helfen, bringen oder tragen" : "Klick: helfen",
            NamedTextColor.WHITE));
        props.text(foot.clone().add(0, 1.2, 0), text, 0.7);
        button = props.button(foot, 1.1, 1.1);
    }

    public boolean isButton(Entity entity) {
        return button != null && button.equals(entity);
    }

    public void clear() {
        props.clear();
        button = null;
        shown = null;
    }

    /** Wo es gerade zu sehen ist, sonst null. */
    public Location standing() {
        return shown == null || !shown.isChunkLoaded() ? null : shown;
    }
}
