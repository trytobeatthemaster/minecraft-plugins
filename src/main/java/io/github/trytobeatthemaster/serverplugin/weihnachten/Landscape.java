package io.github.trytobeatthemaster.serverplugin.weihnachten;

import io.github.trytobeatthemaster.serverplugin.welten.ClimatePack;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Tag;
import org.bukkit.block.Biome;
import org.bukkit.block.data.type.Leaves;

/** Verwandelt neue Chunks innerhalb einer {@link Zone}: Biom, Boden, Bäume, Eis, Schnee und Deko. */
final class Landscape {

    /** Kronen von Bäumen im Chunk ragen höchstens so weit in die Nachbarn. */
    private static final int CROWN = 7;
    private static final int BIOME_DEPTH = 8;

    private final Area area;
    private final ZoneMap zones;
    private final Set<String> excludedBiomes;

    Landscape(Area area, ZoneMap zones, Set<String> excludedBiomes) {
        this.area = area;
        this.zones = zones;
        this.excludedBiomes = excludedBiomes;
    }

    /** Boden eines Rechtecks. Alles Weitere nur dort, wo {@code spared} es nicht dem Bauplatz überlässt. */
    void ground(int fromX, int fromZ, int toX, int toZ, Spared spared) {
        for (int x = fromX; x <= toX; x++) {
            for (int z = fromZ; z <= toZ; z++) {
                Zone zone = spared.contains(x, z) ? null : zoneAt(x, z);
                if (zone != null) {
                    column(zone, x, z);
                }
            }
        }
    }

    /** Spalten, um die sich der Chunk mit dem Bauplatz kümmert. */
    interface Spared {
        boolean contains(int x, int z);
    }

    private Zone zoneAt(int x, int z) {
        Zone zone = zones.at(x, z);
        return zone == null || excludedBiomes.contains(biome(x, z)) ? null : zone;
    }

    private String biome(int x, int z) {
        return ClimatePack.familiar(area.region().getBiome(x, area.surface(x, z), z).getKey().toString());
    }

    private void column(Zone zone, int x, int z) {
        int ground = area.ground(x, z);
        if (ground == Area.NO_GROUND) {
            int surface = area.surface(x, z);
            if (area.get(x, surface, z) == Material.WATER) {
                area.set(x, surface, z, "ice");
            }
            return;
        }
        trunk(zone, x, ground, z);
        double patch = ZoneMap.noise(x / 9.0, z / 9.0);
        double detail = ZoneMap.hash(x, z);
        String block = groundBlock(zone, x, z);
        if (block == null) {
            if (Tag.DIRT.isTagged(area.get(x, ground, z)) || area.get(x, ground, z) == Material.SAND) {
                area.set(x, ground, z, "grass_block[snowy=true]");
            }
        } else {
            for (int depth = 0; depth < 3 && Area.isEarth(area.get(x, ground - depth, z)); depth++) {
                area.set(x, ground - depth, z, block);
            }
        }
        Material above = area.get(x, ground + 1, z);
        boolean plant = above.isAir() || Area.isVegetation(above) && !Tag.LOGS.isTagged(above) && !Tag.LEAVES.isTagged(above)
            && !above.isOccluding();
        if (plant) {
            // Zweigeteilte Pflanzen ganz entfernen
            for (int y = ground + 1; y <= ground + 2; y++) {
                Material part = area.get(x, y, z);
                if (!part.isAir() && !Tag.LEAVES.isTagged(part) && !Tag.LOGS.isTagged(part) && Area.isVegetation(part)) {
                    area.set(x, y, z, Plan.AIR);
                }
            }
            boolean bare = zone == Zone.CANDY && block != null || zone == Zone.NORTH_POLE && patch > 0.75
                || zone == Zone.GINGERBREAD && block != null && detail > 0.15;
            if (!bare) {
                area.set(x, ground + 1, z, "snow[layers=" + (1 + (int) (detail * 7) % 3) + "]");
            }
        }
    }

    /** Oberste Bodenschicht, null lässt den Boden, wie er ist. */
    static String groundBlock(Zone zone, int x, int z) {
        double patch = ZoneMap.noise(x / 9.0, z / 9.0);
        double detail = ZoneMap.hash(x, z);
        return switch (zone) {
            case CANDY -> Math.abs(patch - 0.5) < 0.05 ? "pink_concrete" : Math.abs(patch - 0.5) < 0.085 ? "white_concrete" : null;
            case GINGERBREAD -> patch > 0.68 ? null
                : detail < 0.12 ? "mud_bricks" : detail < 0.5 ? "packed_mud" : "brown_terracotta";
            case FROSTLIGHT -> patch > 0.8 ? "moss_block" : null;
            case NORTH_POLE -> patch > 0.75 ? (detail < 0.2 ? "blue_ice" : "packed_ice") : "snow_block";
        };
    }

    /** Woraus Stämme werden, null lässt das Holz. */
    static String trunkBlock(Zone zone, int y) {
        return switch (zone) {
            case CANDY -> y % 2 == 0 ? "red_concrete" : "white_concrete";
            case GINGERBREAD -> "packed_mud";
            default -> null;
        };
    }

    private void trunk(Zone zone, int x, int ground, int z) {
        for (int y = ground + 1; y <= area.surface(x, z); y++) {
            String block = trunkBlock(zone, y);
            if (block != null && Tag.LOGS.isTagged(area.get(x, y, z))) {
                area.set(x, y, z, block);
            }
        }
    }

    /**
     * Färbt die Baumkronen, auch wo sie über den Chunk hinausragen. Nur gewachsenes Laub,
     * von Spielern gesetztes ist als dauerhaft markiert.
     */
    void crowns(int fromX, int fromZ, int toX, int toZ, Spared spared) {
        for (int x = fromX - CROWN; x <= toX + CROWN; x++) {
            for (int z = fromZ - CROWN; z <= toZ + CROWN; z++) {
                Zone zone = zoneAt(x, z);
                if (zone == null) {
                    continue;
                }
                // Lichter und Zuckerperlen gelten nicht als Laub. Deshalb nur im eigenen Chunk, wo der Boden schon
                // ermittelt ist, sonst hält ein Nachbar sie für etwas Gebautes.
                boolean own = x >= fromX && x <= toX && z >= fromZ && z <= toZ && !spared.contains(x, z);
                if (own) {
                    area.ground(x, z);
                }
                boolean open = true;
                for (int y = area.surface(x, z), end = y - 32; y > end; y--) {
                    Material material = area.get(x, y, z);
                    if (Tag.LEAVES.isTagged(material)) {
                        if (area.region().getBlockData(x, y, z) instanceof Leaves leaves && !leaves.isPersistent()) {
                            leaf(zone, x, y, z, open, own);
                        }
                        open = false;
                    } else if (!material.isAir() && !Tag.LOGS.isTagged(material) && material != Material.SNOW) {
                        break;
                    }
                }
            }
        }
    }

    /** Was aus Laub wird, null lässt es. accents: auch Lichter und Zuckerperlen. */
    static String leafBlock(Zone zone, int x, int y, int z, boolean accents) {
        double accent = accents ? leafDetail(x, y, z) : 1;
        return switch (zone) {
            case CANDY -> accent < 0.03 ? "red_concrete" : "cherry_leaves[persistent=true]";
            case GINGERBREAD -> accent < 0.06 ? "white_concrete" : "brown_mushroom_block";
            case FROSTLIGHT -> accent < 0.035 ? "shroomlight" : accent < 0.05 ? "sea_lantern" : null;
            case NORTH_POLE -> "spruce_leaves[persistent=true]";
        };
    }

    private static double leafDetail(int x, int y, int z) {
        return ZoneMap.hash(x + y * 31, z - y * 17);
    }

    private void leaf(Zone zone, int x, int y, int z, boolean open, boolean accents) {
        double detail = leafDetail(x, y, z);
        String block = leafBlock(zone, x, y, z, accents);
        if (block != null) {
            area.set(x, y, z, block);
        }
        if (open && area.get(x, y + 1, z).isAir()) {
            area.set(x, y + 1, z, "snow[layers=" + (detail < 0.4 ? 2 : 1) + "]");
        }
    }

    /** Das Biom gilt in Würfeln von vier Blöcken, vom Boden bis zum Himmel. Höhlen behalten ihres. */
    void biomes(int fromX, int fromZ) {
        for (int x = fromX; x < fromX + 16; x += 4) {
            for (int z = fromZ; z < fromZ + 16; z += 4) {
                Zone zone = zoneAt(x + 2, z + 2);
                if (zone == null) {
                    continue;
                }
                Biome biome = Registry.BIOME.get(NamespacedKey.minecraft(zone.biome()));
                int from = Math.max(area.world().getMinHeight(), area.surface(x + 2, z + 2) - BIOME_DEPTH);
                for (int y = from; y < area.top(); y += 4) {
                    area.region().setBiome(x, y, z, biome);
                }
            }
        }
    }

    record Decoration(int x, int z, Plan plan) {
    }

    /** Verstreut kleine Deko, immer ganz innerhalb des Chunks. */
    void decorate(int fromX, int fromZ, long seed, Spared spared) {
        decorations(fromX, fromZ, seed, spared).forEach(decoration -> place(decoration.plan(), decoration.x(), decoration.z()));
    }

    /**
     * Vorgesehene Deko eines Chunks. {@link Wilderness} rechnet sie später nach, deshalb muss die Reihenfolge der
     * Zufallszahlen für schon erzeugte Welten gleich bleiben.
     */
    List<Decoration> decorations(int fromX, int fromZ, long seed, Spared spared) {
        Random random = new Random(seed ^ fromX * 341_873_128_712L ^ fromZ * 132_897_987_541L);
        List<Decoration> result = new ArrayList<>();
        int tries = 2 + random.nextInt(3);
        for (int i = 0; i < tries; i++) {
            int x = fromX + Decor.REACH + random.nextInt(16 - 2 * Decor.REACH);
            int z = fromZ + Decor.REACH + random.nextInt(16 - 2 * Decor.REACH);
            Zone zone = spared.contains(x, z) ? null : zoneAt(x, z);
            if (zone == null) {
                continue;
            }
            Plan plan = new Plan().insert(Decor.build(zone, random), 0, 0, 0, random.nextInt(4));
            result.add(new Decoration(x, z, plan));
        }
        return result;
    }

    private void place(Plan plan, int x, int z) {
        int floor = area.ground(x, z);
        if (floor == Area.NO_GROUND) {
            return;
        }
        var blocks = plan.blocks();
        for (Plan.Pos pos : blocks.keySet()) {
            Material material = area.get(x + pos.x(), floor + pos.y(), z + pos.z());
            boolean supported = pos.y() > 1 || Math.abs(area.ground(x + pos.x(), z + pos.z()) - floor) <= 1;
            if (!supported || !material.isAir() && material != Material.SNOW) {
                return;
            }
        }
        blocks.forEach((pos, block) -> {
            area.set(x + pos.x(), floor + pos.y(), z + pos.z(), block);
            // Am Hang bis zum Boden auffüllen
            if (pos.y() == 1 && Plan.isFullBlock(block) && area.ground(x + pos.x(), z + pos.z()) < floor) {
                area.set(x + pos.x(), floor, z + pos.z(), block);
            }
        });
    }
}
