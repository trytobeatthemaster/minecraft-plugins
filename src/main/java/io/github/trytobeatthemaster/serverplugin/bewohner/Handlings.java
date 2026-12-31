package io.github.trytobeatthemaster.serverplugin.bewohner;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Levelled;
import org.bukkit.block.data.type.Bed;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.memory.MemoryKey;

/**
 * Entscheidet, wer auflebt. Farmen und Handelshallen der Spieler sollen genau so weiterlaufen wie ohne Plugin, deshalb
 * reichen zwei Anzeichen für VANILLA. Geprüft wird scheibchenweise, immer nur ein Villager zugleich.
 */
final class Handlings {

    private static final int REACH = 16;
    private static final int NEEDED_CELLS = 40;
    private static final int ROOMY_CELLS = 60;
    private static final int CELLS_PER_TICK = 40;
    private static final int BLOCKS_PER_TICK = 150;
    private static final int SIGN_RADIUS = 8;
    private static final int WIDTH = 2 * SIGN_RADIUS + 1;
    private static final int HEIGHT = 5;
    private static final int FARM_RADIUS = 5;
    private static final int CROWD = 4;
    private static final int SIGNS = 2;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final Set<NamespacedKey> harmless;
    private final String namespace;

    /** @param more weitere eigene Kennungen, die nichts daran ändern, wem ein Villager gehört */
    Handlings(NamespacedKey ownKey, Collection<NamespacedKey> more) {
        harmless = new HashSet<>(more);
        harmless.add(ownKey);
        namespace = ownKey.getNamespace();
    }

    /** Was sofort gilt, ganz ohne Umgebung. null, wenn erst die Umgebung entscheidet. */
    Handling atOnce(Villager villager) {
        if (!villager.hasAI() || !villager.getScoreboardTags().isEmpty()
            || villager.getPersistentDataContainer().getKeys().stream()
            .anyMatch(key -> key.getNamespace().equals(namespace) && !harmless.contains(key))) {
            return Handling.FREMD;
        }
        return villager.isLeashed() || villager.isInsideVehicle() || namedVanilla(villager) ? Handling.VANILLA : null;
    }

    private static boolean namedVanilla(Villager villager) {
        return villager.customName() != null && PlainTextComponentSerializer.plainText()
            .serialize(villager.customName()).toLowerCase(Locale.ROOT).contains("vanilla");
    }

    Check check(Resident resident) {
        return new Check(resident);
    }

    /** Eine laufende Prüfung. */
    final class Check {
        final Resident resident;
        private final Location start;
        private final World world;
        private final Deque<Block> open = new ArrayDeque<>();
        private final Set<Long> seen = new HashSet<>();
        private final Set<String> signs = new HashSet<>();
        private int cells;
        /** Kommt zu Fuß weit genug weg, ist also nicht eingezäunt */
        private boolean out;
        /** Der Weg führt in ein Gebiet, das noch nicht geladen ist */
        private boolean cut;
        private int scanned;
        private int beds;
        private int doors;

        private Check(Resident resident) {
            this.resident = resident;
            start = resident.villager().getLocation();
            world = start.getWorld();
            open.add(start.getBlock());
            seen.add(start.getBlock().getBlockKey());
        }

        /** Ein Tick. null, solange noch etwas zu prüfen ist. */
        Handling tick() {
            if (scanned < WIDTH * WIDTH * HEIGHT) {
                for (int i = 0; i < BLOCKS_PER_TICK && scanned < WIDTH * WIDTH * HEIGHT; i++, scanned++) {
                    look(scanned % WIDTH - SIGN_RADIUS, scanned / WIDTH % WIDTH - SIGN_RADIUS, scanned / (WIDTH * WIDTH) - 2);
                }
                return null;
            }
            for (int i = 0; i < CELLS_PER_TICK && !explored(); i++) {
                visit(open.poll());
            }
            return explored() ? verdict() : null;
        }

        /** Am Rand des Geladenen sieht jeder eingesperrt aus, das zählt nicht. */
        boolean unsure() {
            return cut && !out;
        }

        private boolean explored() {
            return open.isEmpty() || out && cells >= ROOMY_CELLS;
        }

        private void look(int x, int z, int y) {
            if (!world.isChunkLoaded(start.getBlockX() + x >> 4, start.getBlockZ() + z >> 4)) {
                return;
            }
            Block block = world.getBlockAt(start.getBlockX() + x, start.getBlockY() + y, start.getBlockZ() + z);
            Material type = block.getType();
            if (type.isAir()) {
                return;
            }
            int distance = Math.max(Math.abs(x), Math.abs(z));
            if (distance <= FARM_RADIUS && (type == Material.HOPPER || Tag.RAILS.isTagged(type))) {
                signs.add("Trichter oder Schienen");
            }
            if (distance <= 1 && (type == Material.WATER && block.getBlockData() instanceof Levelled water && water.getLevel() > 0
                || block.getBlockData() instanceof TrapDoor)) {
                signs.add("Wasser oder Falltür direkt daneben");
            }
            if (distance <= 2 && block.getBlockData() instanceof Bed bed && bed.getPart() == Bed.Part.HEAD) {
                beds++;
            }
            if (Tag.DOORS.isTagged(type) && block.getBlockData() instanceof Door door
                && door.getHalf() == Bisected.Half.BOTTOM) {
                doors++;
            }
        }

        private void visit(Block block) {
            cells++;
            out |= Math.abs(block.getX() - start.getBlockX()) == REACH || Math.abs(block.getZ() - start.getBlockZ()) == REACH;
            for (int[] side : SIDES) {
                for (int up = 1; up >= -1; up--) {
                    Block next = block.getRelative(side[0], up, side[1]);
                    if (Math.abs(next.getX() - start.getBlockX()) > REACH || Math.abs(next.getZ() - start.getBlockZ()) > REACH) {
                        continue;
                    }
                    if (!world.isChunkLoaded(next.getX() >> 4, next.getZ() >> 4)) {
                        cut = true;
                        continue;
                    }
                    if (open(next) && open(next.getRelative(0, 1, 0)) && floor(next.getRelative(0, -1, 0))) {
                        if (seen.add(next.getBlockKey())) {
                            open.add(next);
                        }
                        break;
                    }
                }
            }
        }

        /** Durch Holztüren gehen Villager, durch alles andere nicht. */
        private boolean open(Block block) {
            return block.isPassable() && !block.isLiquid() || Tag.MOB_INTERACTABLE_DOORS.isTagged(block.getType());
        }

        /** Zäune und Mauern sind anderthalb Blöcke hoch, da kommt keiner hinauf. */
        private static boolean floor(Block block) {
            Material type = block.getType();
            return !block.isPassable() && !Tag.FENCES.isTagged(type) && !Tag.WALLS.isTagged(type)
                && !Tag.FENCE_GATES.isTagged(type);
        }

        private Handling verdict() {
            Villager villager = resident.villager();
            if (!out || cells < NEEDED_CELLS) {
                resident.verdict = "eingesperrt, nur " + cells + " Felder Platz";
                return Handling.VANILLA;
            }
            if (beds >= 3 && doors == 0) {
                signs.add("viele Betten ohne Tür");
            }
            if (world.getNearbyEntitiesByType(Villager.class, villager.getLocation(), 3, Villager::hasAI).size() >= CROWD
                && villager.getMemory(MemoryKey.MEETING_POINT) == null) {
                signs.add("dicht gedrängt ohne Glocke");
            }
            if (!world.getNearbyEntitiesByType(Zombie.class, villager.getLocation(), 12, zombie -> zombie.customName() != null
                || zombie.isInsideVehicle()).isEmpty()) {
                signs.add("gehaltener Zombie");
            }
            Location job = villager.getMemory(MemoryKey.JOB_SITE);
            if (cells < ROOMY_CELLS && job != null && job.getWorld() == world && job.distance(villager.getLocation()) < 3) {
                signs.add("Arbeitsblock auf engem Raum");
            }
            if (signs.size() >= SIGNS) {
                resident.verdict = "sieht nach Farm aus: " + String.join(", ", signs);
                return Handling.VANILLA;
            }
            resident.verdict = signs.isEmpty() ? "freies Dorf" : "freies Dorf, aber " + String.join(", ", signs);
            return Handling.BEWOHNER;
        }
    }
}
