package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Backup;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Builder;
import io.github.trytobeatthemaster.serverplugin.weihnachten.Area;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;
import org.bukkit.World;

/**
 * Macht aus einem Stück Welt ein {@link Site Grundstück}. Arbeitet auf Momentaufnahmen, gehört also in einen eigenen
 * Thread. Das Ergebnis hängt nur an der Aufnahme von vorher, nach einem Neustart kommt also dasselbe heraus.
 */
public final class Terrain {

    /** Auf diesem Platz geht es nicht, die Nachricht ist für den Spieler. */
    public static final class Unfit extends RuntimeException {
        Unfit(String message) {
            super(message);
        }
    }

    public static final int BOTTOM = -Site.MAX_SLOPE - 8;
    /** Höher wird kein Haus. */
    public static final int TOP = 50;
    /** So tief unter der Oberfläche darf nichts Gebautes liegen, mindestens aber so tief, wie der Bautrupp auffüllt. */
    private static final int UNDERGROUND = 6;
    /** Weniger Wasser ist eine Pfütze und wird überbaut. */
    private static final int POND = 6;
    /** So viel höher als das Wasser liegt die Straße am Ufer höchstens. */
    private static final int SHORE = 3;
    /** Tiefer fällt kein Hang ab, an dem gebaut wird. Dann ist es ein Loch, und alles ab dem Rand gehört dazu. */
    private static final int CRACK = -8;
    private static final int CRACK_EDGE = -3;
    private static final Set<Material> PAVED = EnumSet.of(Material.DIRT_PATH, Material.COBBLESTONE, Material.STONE_BRICKS,
        Material.BRICKS, Material.POLISHED_ANDESITE, Material.MOSSY_COBBLESTONE, Material.MOSSY_STONE_BRICKS);

    /** Wem welche Spalte gehört, relativ zur Mitte. */
    public interface Plot {

        int extent();

        /** Dort liegt die Straße. */
        Side street();

        boolean owns(int dx, int dz);

        /** Die Stelle in Koordinaten der Welt, für Meldungen. */
        String name(int dx, int dy, int dz);

        /** Werden Löcher im Boden vor dem Bauen zugeschüttet? Sonst rückt das Haus zur Seite. */
        default boolean closesCracks() {
            return false;
        }

        /** Höhe der Straße auf diesem Feld vor dem Platz, von der Mitte aus gerechnet wie alle Höhen. null, wenn sie niemand kennt. */
        default Integer curb(int dx, int dz) {
            return null;
        }
    }

    private final Backup before;
    private final Plot place;
    /** Spalten mit y = 0, die vorher zugeschüttet werden */
    private final Set<Pos> cracks = new HashSet<>();

    private Terrain(Backup before, Plot place) {
        this.before = before;
        this.place = place;
        if (place.closesCracks()) {
            findCracks();
        }
    }

    private void findCracks() {
        boolean deep = false;
        for (int z = -place.extent(); z <= place.extent(); z++) {
            for (int x = -place.extent(); x <= place.extent(); x++) {
                int y = place.owns(x, z) && !isWet(x, z) ? ground(x, z) : 0;
                deep |= y <= CRACK;
                if (y <= CRACK_EDGE) {
                    cracks.add(new Pos(x, 0, z));
                }
            }
        }
        if (!deep) {
            cracks.clear();
        }
    }

    /** Was in die Löcher auf diesem Platz kommt, damit man nicht hineinfällt: Boden wie nebenan. Darunter füllt der Bautrupp auf. */
    public static Map<Pos, String> cover(Backup before, Plot place) {
        Terrain terrain = new Terrain(before, place);
        Map<Pos, String> cover = new HashMap<>();
        for (Pos crack : terrain.cracks) {
            Pos beside = null;
            double least = Double.MAX_VALUE;
            for (int z = -place.extent(); z <= place.extent(); z++) {
                for (int x = -place.extent(); x <= place.extent(); x++) {
                    double away = Math.hypot(x - crack.x(), z - crack.z());
                    if (away < least && place.owns(x, z) && terrain.ground(x, z) == 0) {
                        least = away;
                        beside = new Pos(x, 0, z);
                    }
                }
            }
            cover.put(crack, beside == null ? "dirt" : terrain.state(beside.x(), 0, beside.z()));
            if (beside != null && terrain.type(beside.x(), 1, beside.z()) == Material.SNOW) {
                cover.put(new Pos(crack.x(), 1, crack.z()), terrain.state(beside.x(), 1, beside.z()));
            }
        }
        return cover;
    }

    /** Nimmt den Platz mit einem Block Rand auf. Die Höhe in place wird erst hier bestimmt. */
    static Map.Entry<Lot.Place, Backup> survey(Map<Long, ChunkSnapshot> chunks, World world, Lot.Place place) {
        int reach = place.extent() + 1;
        int[] street = new int[2 * place.half() + 1];
        int count = 0;
        int water = 0;
        int surface = Integer.MIN_VALUE;
        int top = world.getMinHeight();
        for (int z = -reach; z <= reach; z++) {
            for (int x = -reach; x <= reach; x++) {
                int y = highest(chunks, world, place.x() + x, place.z() + z);
                boolean own = place.owns(x, z);
                boolean front = !own && place.owns(x - place.street().dx, z - place.street().dz);
                top = own ? Math.max(top, y) : top;
                while (y > world.getMinHeight() && isPlant(chunks, place.x() + x, y, place.z() + z)) {
                    y--;
                }
                boolean wet = Area.isWater(type(chunks, place.x() + x, y, place.z() + z));
                if (own && wet) {
                    water++;
                    surface = Math.max(surface, y);
                }
                if (front) {
                    street[count++] = wet ? y + 1 : y;
                }
            }
        }
        Arrays.sort(street, 0, count);
        int floor = street[count / 2];
        if (water >= POND && floor < surface) {
            throw new Unfit("Die Straßenseite liegt tiefer als das Wasser auf dem Grundstück");
        }
        // Weiter unten am Hang ist es kein Ufer, sondern nur ein Loch im Gelände
        if (water >= POND && floor <= surface + SHORE) {
            floor = surface + 1;
        }
        if (floor + BOTTOM <= world.getMinHeight() || Math.max(top, floor + TOP) + 2 >= world.getMaxHeight()) {
            throw new Unfit("Über oder unter dem Platz ist nicht genug Raum");
        }
        return Map.entry(place.at(floor), Backup.capture(chunks, place.x(), floor, place.z(), reach, BOTTOM, Math.max(top - floor, TOP) + 1));
    }

    private static Material type(Map<Long, ChunkSnapshot> chunks, int x, int y, int z) {
        return chunks.get(Backup.chunkKey(x, z)).getBlockType(x & 15, y, z & 15);
    }

    private static boolean isPlant(Map<Long, ChunkSnapshot> chunks, int x, int y, int z) {
        return Area.isRemovable(type(chunks, x, y, z))
            || Area.isTreeOrnament(height -> chunks.get(Backup.chunkKey(x, z)).getBlockData(x & 15, height, z & 15), y);
    }

    /** Oberster Block, auch Teppiche und Schienen, die in den Höhenkarten fehlen. */
    private static int highest(Map<Long, ChunkSnapshot> chunks, World world, int x, int z) {
        ChunkSnapshot chunk = chunks.get(Backup.chunkKey(x, z));
        int section = (world.getMaxHeight() - world.getMinHeight() >> 4) - 1;
        while (section > 0 && chunk.isSectionEmpty(section)) {
            section--;
        }
        int y = world.getMinHeight() + section * 16 + 15;
        while (y > world.getMinHeight() && chunk.getBlockType(x & 15, y, z & 15).isAir()) {
            y--;
        }
        return y;
    }

    /** Wirft {@link Unfit}, wenn dort schon etwas steht. */
    public static void check(Backup before, Plot place) {
        Terrain terrain = new Terrain(before, place);
        for (int z = -place.extent(); z <= place.extent(); z++) {
            for (int x = -place.extent(); x <= place.extent(); x++) {
                if (terrain.isUsable(x, z)) {
                    terrain.checkColumn(x, z);
                }
            }
        }
    }

    /** Schluchten, Gipfel und tiefes Wasser bleiben frei, das Haus rückt zur Seite. */
    private boolean isUsable(int x, int z) {
        return place.owns(x, z) && (Math.abs(ground(x, z)) <= Site.MAX_SLOPE || cracks.contains(new Pos(x, 0, z)));
    }

    private void checkColumn(int x, int z) {
        int y = ground(x, z);
        if (!Area.isRock(type(x, y, z))) {
            throw new Unfit((type(x, y, z) == Material.LAVA ? "Hier ist Lava" : "Hier ist schon etwas gebaut") + spot(x, y, z));
        }
        for (int below = y - 1; below >= Math.max(BOTTOM, Math.min(y - UNDERGROUND, -Builder.DEPTH)); below--) {
            if (!isNatural(type(x, below, z))) {
                throw new Unfit("Im Boden ist schon etwas gebaut" + spot(x, below, z));
            }
        }
    }

    private String spot(int x, int y, int z) {
        return " (" + place.name(x, y, z) + ")";
    }

    private static boolean isNatural(Material material) {
        if (Area.isRock(material) || Area.isWater(material) || Area.isRemovable(material)) {
            return true;
        }
        String name = material.name();
        return name.contains("AMETHYST") || name.contains("DRIPLEAF") || name.contains("AZALEA") || name.startsWith("CAVE_VINES")
            || switch (name) {
                case "LAVA", "BEDROCK", "BASALT", "OBSIDIAN", "GLOW_LICHEN", "POINTED_DRIPSTONE", "SPORE_BLOSSOM" -> true;
                default -> false;
            };
    }

    public static Site site(Backup before, Plot place) {
        Terrain terrain = new Terrain(before, place);
        int water = 0;
        for (int z = -place.extent(); z <= place.extent(); z++) {
            for (int x = -place.extent(); x <= place.extent(); x++) {
                water += place.owns(x, z) && terrain.isWet(x, z) ? 1 : 0;
            }
        }
        boolean pond = water >= POND;
        boolean curbed = isCurbed(place);
        return new Site(place.extent(), place.street(), new Site.Survey() {
            @Override
            public boolean owns(int x, int z) {
                return terrain.isUsable(x, z);
            }

            @Override
            public boolean curbed() {
                return curbed;
            }

            @Override
            public int height(int x, int z) {
                Integer curb = place.curb(x, z);
                if (curb != null) {
                    return curb;
                }
                if (terrain.cracks.contains(new Pos(x, 0, z))) {
                    return 0;
                }
                // Neben dem Grundstück zählt der Boden, nicht das Dach des Nachbarn
                int y = terrain.ground(x, z);
                return !place.owns(x, z) && !Area.isRock(terrain.type(x, y, z)) && Math.abs(y) > 1 ? 0 : y;
            }

            @Override
            public boolean water(int x, int z) {
                return pond && terrain.isWet(x, z);
            }

            @Override
            public boolean neighbour(int x, int z) {
                for (int y = 1; y <= Body.STOREY; y++) {
                    Material material = terrain.type(x, y, z);
                    if (!material.isOccluding() || Area.isRemovable(material) && !material.name().startsWith("STRIPPED_")) {
                        return false;
                    }
                }
                return true;
            }

            @Override
            public boolean street(int x, int z) {
                int y = terrain.ground(x, z);
                return Math.abs(y) <= 1 && PAVED.contains(terrain.type(x, y, z));
            }
        });
    }

    /** Vor jedem eigenen Feld an der Straße muss ihre Höhe bekannt sein. */
    private static boolean isCurbed(Plot place) {
        boolean known = false;
        for (int z = -place.extent(); z <= place.extent(); z++) {
            for (int x = -place.extent(); x <= place.extent(); x++) {
                int outX = x + place.street().dx;
                int outZ = z + place.street().dz;
                if (place.owns(x, z) && !place.owns(outX, outZ)) {
                    if (place.curb(outX, outZ) == null) {
                        return false;
                    }
                    known = true;
                }
            }
        }
        return known;
    }

    private String state(int x, int y, int z) {
        return before.at(x, y, z).getAsString().replace("minecraft:", "");
    }

    private Material type(int x, int y, int z) {
        return before.at(x, y, z).getMaterial();
    }

    /** Wasser bis an die Straße, wie es der Bauplan erwartet. */
    private boolean isWet(int x, int z) {
        return Area.isWater(type(x, -1, z)) && ground(x, z) < -1;
    }

    /** Oberster fester Block unter Pflanzen und Wasser. */
    private int ground(int x, int z) {
        int y = before.top();
        while (y > BOTTOM && isCover(x, y, z)) {
            y--;
        }
        return y;
    }

    private boolean isCover(int x, int y, int z) {
        return Area.isRemovable(type(x, y, z)) || Area.isWater(type(x, y, z)) || Area.isTreeOrnament(height -> before.at(x, height, z), y);
    }
}
