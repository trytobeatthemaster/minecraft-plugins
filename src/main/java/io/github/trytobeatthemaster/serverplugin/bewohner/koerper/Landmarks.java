package io.github.trytobeatthemaster.serverplugin.bewohner.koerper;

import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Village;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Where;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Lightable;

/**
 * Orte rund ums Dorf, die sich selten ändern: Feuer, Felder, Ufer, Aussicht, Weihnachtliches. Sucht scheibchenweise in
 * geladenen Chunks, immer nur für ein Dorf zugleich, und danach alle zehn Minuten neu.
 */
public final class Landmarks {

    private static final int RADIUS = 40;
    private static final int WIDTH = 2 * RADIUS + 1;
    private static final int COLUMNS_PER_TICK = 40;
    private static final int REFRESH_TICKS = 10 * 60 * 20;
    private static final int MAX_EACH = 16;
    private static final double SPACING = 5;
    private static final int SNOW_MAX = 18;
    private static final int VIEW_MIN = 22;
    private static final double FESTIVE_REACH = 64;
    private static final int FESTIVE_DISTANCE = 12;
    private static final BlockFace[] SIDES = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};

    private static final class Survey {
        final Village village;
        final World world;
        final Point center;
        final Map<Where, List<Point>> found = new EnumMap<>(Where.class);
        /** Höchster Punkt je Himmelsrichtung */
        final Point[] views = new Point[SIDES.length];
        int column;

        Survey(Village village, Location center) {
            this.village = village;
            this.world = center.getWorld();
            this.center = Spots.point(center);
        }
    }

    private static final class Known {
        Map<Where, List<Point>> places = Map.of();
        long since;
    }

    private final Supplier<List<Location>> festive;
    private final Map<Village, Known> known = new HashMap<>();
    private final Deque<Survey> waiting = new ArrayDeque<>();

    /** @param festive Mitten von Baum, Krippe, Markt und Ähnlichem, die Höhe zählt nicht */
    public Landmarks(Supplier<List<Location>> festive) {
        this.festive = festive;
    }

    /**
     * Nächster Ort dieser Art, null wenn keiner bekannt ist.
     *
     * @param center Mitte des Dorfes, falls erst noch gesucht werden muss
     * @param skip   dort will er gerade nicht hin
     */
    public Point nearest(Village village, Where where, Location here, Location center, long now, Predicate<Point> skip) {
        Known places = known.get(village);
        if (places == null || now - places.since > REFRESH_TICKS) {
            places = places == null ? new Known() : places;
            places.since = now;
            known.put(village, places);
            waiting.add(new Survey(village, center));
        }
        Point from = Spots.point(here);
        return places.places.getOrDefault(where, List.of()).stream()
            .filter(point -> !skip.test(point) && holds(here.getWorld(), where, point))
            .min(Comparator.comparingDouble(from::distance)).orElse(null);
    }

    /** Feuer geht aus, Felder werden umgegraben. */
    private static boolean holds(World world, Where where, Point point) {
        if (!world.isChunkLoaded(point.x() >> 4, point.z() >> 4)) {
            return false;
        }
        Block block = world.getBlockAt(point.x(), point.y(), point.z());
        return switch (where) {
            case FEUER -> block.getBlockData() instanceof Lightable light && light.isLit();
            case FELD -> block.getType() == Material.FARMLAND;
            case SCHNEE -> snowy(block);
            case UFER -> block.getType() == Material.WATER;
            default -> true;
        };
    }

    /** Jeden Tick ein kleines Stück. */
    public void tick() {
        Survey survey = waiting.peek();
        if (survey == null) {
            return;
        }
        for (int i = 0; i < COLUMNS_PER_TICK && survey.column < WIDTH * WIDTH; i++, survey.column++) {
            column(survey, survey.center.x() + survey.column % WIDTH - RADIUS, survey.center.z() + survey.column / WIDTH - RADIUS);
        }
        if (survey.column >= WIDTH * WIDTH) {
            waiting.remove();
            for (Point view : survey.views) {
                add(survey, Where.AUSSICHT, view);
            }
            festive(survey);
            known.get(survey.village).places = survey.found;
        }
    }

    private void column(Survey survey, int x, int z) {
        World world = survey.world;
        if (!world.isChunkLoaded(x >> 4, z >> 4)) {
            return;
        }
        if ((x & 15) == 8 && (z & 15) == 8) {
            // Öfen stehen meist unter Dächern, wo die Höhenkarte sie nicht zeigt
            world.getChunkAt(x >> 4, z >> 4).getTileEntities(block -> Tag.CAMPFIRES.isTagged(block.getType())
                || block.getType() == Material.FURNACE || block.getType() == Material.SMOKER
                || block.getType() == Material.BLAST_FURNACE, false)
                .forEach(state -> add(survey, Where.FEUER, Spots.point(state.getLocation())));
        }
        Block top = world.getHighestBlockAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        Material type = top.getType();
        Block above = top.getRelative(BlockFace.UP);
        if (snowy(above) && Math.hypot(x - survey.center.x(), z - survey.center.z()) <= SNOW_MAX) {
            add(survey, Where.SCHNEE, Spots.point(above.getLocation()));
        }
        if (type == Material.FARMLAND) {
            add(survey, Where.FELD, Spots.point(top.getLocation()));
        } else if (type == Material.WATER) {
            if (shore(top)) {
                add(survey, Where.UFER, Spots.point(top.getLocation()));
            }
        } else if (Tag.DIRT.isTagged(type) || type == Material.SNOW_BLOCK || type == Material.STONE || type == Material.SAND
            || type == Material.GRASS_BLOCK) {
            view(survey, x, top.getY() + 1, z);
        }
    }

    /** Hier steht man auf oder in Schnee. */
    private static boolean snowy(Block block) {
        return block.getType() == Material.SNOW || block.isEmpty() && block.getRelative(BlockFace.DOWN).getType() == Material.SNOW_BLOCK;
    }

    /** Fester Rand auf einer Seite, offenes Wasser auf der anderen. Brunnen sind dafür zu klein. */
    private static boolean shore(Block water) {
        for (BlockFace side : SIDES) {
            if (water.getRelative(side).isSolid() && water.getRelative(side).getRelative(BlockFace.UP).isPassable()
                && water.getRelative(side.getOppositeFace(), 2).getType() == Material.WATER
                && water.getRelative(side.getOppositeFace(), 4).getType() == Material.WATER) {
                return true;
            }
        }
        return false;
    }

    private static void view(Survey survey, int x, int y, int z) {
        int dx = x - survey.center.x();
        int dz = z - survey.center.z();
        double distance = Math.hypot(dx, dz);
        if (distance < VIEW_MIN || distance > RADIUS) {
            return;
        }
        int side = Math.abs(dx) > Math.abs(dz) ? dx > 0 ? 1 : 3 : dz > 0 ? 2 : 0;
        Point best = survey.views[side];
        // Auf flachem Land gewinnt der Dorfrand
        if (best == null || 5 * y + Math.hypot(dx, dz) > 5 * best.y() + Math.hypot(best.x() - survey.center.x(), best.z() - survey.center.z())) {
            survey.views[side] = new Point(x, y, z);
        }
    }

    /** Platz mit Blick darauf, auf der Seite zum Dorf. */
    private void festive(Survey survey) {
        for (Location sight : festive.get()) {
            double dx = survey.center.x() - sight.getX();
            double dz = survey.center.z() - sight.getZ();
            double distance = Math.hypot(dx, dz);
            if (sight.getWorld() != survey.world || distance > FESTIVE_REACH) {
                continue;
            }
            double part = distance < 1 ? 0 : Math.min(1, FESTIVE_DISTANCE / distance);
            int x = (int) Math.floor(sight.getX() + dx * part);
            int z = (int) Math.floor(sight.getZ() + dz * part);
            if (survey.world.isChunkLoaded(x >> 4, z >> 4)) {
                add(survey, Where.WEIHNACHTEN,
                    new Point(x, survey.world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1, z));
            }
        }
    }

    private static void add(Survey survey, Where where, Point point) {
        List<Point> all = survey.found.computeIfAbsent(where, key -> new ArrayList<>());
        if (point != null && all.size() < MAX_EACH && all.stream().allMatch(other -> other.distance(point) >= SPACING)) {
            all.add(point);
        }
    }
}
