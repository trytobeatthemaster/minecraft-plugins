package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Village;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.VillageClock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Laternen an den Türen der Bewohner und ihre Schneemänner. Nur Anzeige-Entitäten, an Blöcken ändert sich nichts. Nach ein bis
 * zwei Tagen oder beim Neuladen sind sie wieder weg.
 */
public final class Ornaments {

    private static final int PER_VILLAGE = 12;
    private static final long LANTERN_TIME = 2 * VillageClock.DAY;
    private static final long SNOWMAN_TIME = VillageClock.DAY;
    private static final long UNFINISHED_TIME = 60 * 20;
    private static final float SIZE = 0.7f;
    /** Vor der Tür nach oben: zwei Blöcke Tür, ein Block Sturz, gemessen vom Boden */
    private static final double HEIGHT = 2.35;

    /** Ein Block, verkleinert. from: untere Ecke, vom Platz aus */
    private record Piece(String block, Vector3f from, Vector3f size) {

        /** Mittig auf der Achse. */
        static Piece on(String block, float y, float width, float height) {
            return new Piece(block, new Vector3f(-width / 2, y, -width / 2), new Vector3f(width, height, width));
        }
    }

    private static final List<Piece> LANTERN = List.of(Piece.on("lantern[hanging=true]", 0, SIZE, SIZE));
    /** Von unten nach oben, in dieser Reihenfolge wird gebaut. Das Gesicht schaut nach Süden */
    private static final List<Piece> SNOWMAN = List.of(
        Piece.on("snow_block", 0, 0.95f, 0.75f),
        Piece.on("snow_block", 0.7f, 0.7f, 0.6f),
        Piece.on("snow_block", 1.25f, 0.5f, 0.45f),
        new Piece("coal_block", new Vector3f(-0.15f, 1.5f, 0.22f), new Vector3f(0.07f)),
        new Piece("coal_block", new Vector3f(0.08f, 1.5f, 0.22f), new Vector3f(0.07f)),
        new Piece("orange_concrete", new Vector3f(-0.035f, 1.41f, 0.24f), new Vector3f(0.07f, 0.07f, 0.22f)),
        Piece.on("black_concrete", 1.68f, 0.6f, 0.05f),
        Piece.on("black_concrete", 1.72f, 0.36f, 0.3f));
    /** So viele Teile stehen nach jedem Schritt */
    private static final int[] SNOWMAN_STEPS = {1, 2, 3, SNOWMAN.size()};

    private static final class Ornament {
        final Village village;
        final Location spot;
        /** Tür, an der es hängt, null beim Schneemann */
        final Block door;
        final List<Piece> pieces;
        long until;
        int built;
        final List<BlockDisplay> shown = new ArrayList<>();

        Ornament(Village village, Location spot, Block door, List<Piece> pieces, int built, long until) {
            this.village = village;
            this.spot = spot;
            this.door = door;
            this.pieces = pieces;
            this.built = built;
            this.until = until;
        }
    }

    private final Map<Point, Ornament> all = new HashMap<>();
    private final Map<Village, Ornament> snowmen = new HashMap<>();
    private final NamespacedKey key;
    private final VillageClock clock;
    private final boolean allowed;

    public Ornaments(Plugin plugin, VillageClock clock, boolean allowed) {
        this.allowed = allowed;
        key = new NamespacedKey(plugin, "bewohner_schmuck");
        this.clock = clock;
        // Reste nach einem Absturz mitten im Betrieb
        for (World world : Bukkit.getWorlds()) {
            world.getEntitiesByClass(BlockDisplay.class).stream()
                .filter(display -> display.getPersistentDataContainer().has(key)).forEach(BlockDisplay::remove);
        }
    }

    /** An dieser Tür hängt noch nichts, und das Dorf hat nicht schon genug. */
    public boolean wanted(Village village, Point door) {
        return allowed && !all.containsKey(door) && all.values().stream().filter(one -> one.village == village).count() < PER_VILLAGE;
    }

    /** @param door Platz vor der Tür */
    void hang(World world, Village village, Point door) {
        Location outside = new Location(world, door.x() + 0.5, door.y(), door.z() + 0.5);
        Block block = door(outside.getBlock());
        if (block == null) {
            return;
        }
        Location middle = block.getLocation().add(0.5, 0, 0.5);
        org.bukkit.util.Vector out = outside.toVector().subtract(middle.toVector()).setY(0);
        // Dicht vor dem Sturz, neben der Mitte, damit sie niemandem im Gesicht hängt
        out = Math.abs(out.getX()) > Math.abs(out.getZ()) ? new org.bukkit.util.Vector(Math.signum(out.getX()), 0, 0)
            : new org.bukkit.util.Vector(0, 0, Math.signum(out.getZ()));
        Location spot = middle.add(out.clone().multiply(0.8)).add(-out.getZ() * 0.75, HEIGHT - 0.7, out.getX() * 0.75);
        all.put(door, new Ornament(village, spot, block, LANTERN, 1, clock.time() + LANTERN_TIME));
        tick();
    }

    /** Hier steht gerade keiner, und Platz ist auch. */
    public boolean snowmanWanted(Village village, World world, Point spot) {
        return allowed && !snowmen.containsKey(village) && free(new Location(world, spot.x(), spot.y(), spot.z()));
    }

    /** @param step 0 bis 3, danach ist er fertig */
    void snowman(World world, Village village, Point place, int step) {
        Ornament one = snowmen.computeIfAbsent(village, key -> new Ornament(village,
            new Location(world, place.x() + 0.5, place.y() + 0.05, place.z() + 0.5), null, SNOWMAN, 0, 0));
        one.built = Math.max(one.built, SNOWMAN_STEPS[step]);
        one.until = clock.time() + (one.built == SNOWMAN.size() ? SNOWMAN_TIME : UNFINISHED_TIME);
        tick();
    }

    private static boolean free(Location spot) {
        Block block = spot.getBlock();
        return (block.isEmpty() || block.getType() == Material.SNOW) && block.getRelative(0, 1, 0).isEmpty();
    }

    private static Block door(Block outside) {
        for (int distance = 1; distance <= 3; distance++) {
            for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                for (int y = 0; y <= 2; y++) {
                    Block block = outside.getRelative(side[0] * distance, y, side[1] * distance);
                    if (Tag.DOORS.isTagged(block.getType())) {
                        return Tag.DOORS.isTagged(block.getRelative(0, -1, 0).getType()) ? block.getRelative(0, -1, 0) : block;
                    }
                }
            }
        }
        return null;
    }

    /** Alle paar Sekunden: nimmt Altes ab und hängt wieder auf, was mit seinem Chunk verschwunden ist. */
    public void tick() {
        // Ohne Tür hinge die Laterne in der Luft
        all.values().removeIf(one -> over(one) || doorless(one.door) && remove(one));
        // Baut jemand dort, war der Schneemann nur im Weg
        snowmen.values().removeIf(one -> over(one) || one.spot.isChunkLoaded() && !free(one.spot) && remove(one));
    }

    private static boolean doorless(Block door) {
        return door.getWorld().isChunkLoaded(door.getX() >> 4, door.getZ() >> 4) && !Tag.DOORS.isTagged(door.getType());
    }

    private boolean over(Ornament one) {
        if (clock.time() >= one.until) {
            return remove(one);
        }
        if (one.spot.isChunkLoaded()) {
            for (int i = 0; i < one.built; i++) {
                if (i == one.shown.size()) {
                    one.shown.add(show(one.spot, one.pieces.get(i)));
                } else if (!one.shown.get(i).isValid()) {
                    one.shown.set(i, show(one.spot, one.pieces.get(i)));
                }
            }
        }
        return false;
    }

    private BlockDisplay show(Location spot, Piece piece) {
        BlockData block = Bukkit.createBlockData("minecraft:" + piece.block());
        return spot.getWorld().spawn(spot, BlockDisplay.class, display -> {
            display.setPersistent(false);
            display.getPersistentDataContainer().set(key, PersistentDataType.BOOLEAN, true);
            display.setBlock(block);
            if (block.getLightEmission() > 0) {
                display.setBrightness(new Display.Brightness(15, 15));
            }
            display.setTransformation(new Transformation(piece.from(), new AxisAngle4f(), piece.size(), new AxisAngle4f()));
        });
    }

    private static boolean remove(Ornament one) {
        one.shown.forEach(BlockDisplay::remove);
        return true;
    }

    public void clear() {
        all.values().forEach(Ornaments::remove);
        all.clear();
        snowmen.values().forEach(Ornaments::remove);
        snowmen.clear();
    }
}
