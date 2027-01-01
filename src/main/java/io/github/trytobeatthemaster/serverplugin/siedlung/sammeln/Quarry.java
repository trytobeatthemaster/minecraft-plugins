package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import io.github.trytobeatthemaster.serverplugin.siedlung.sammeln.Pit.Cell;
import io.github.trytobeatthemaster.serverplugin.siedlung.sammeln.Pit.Stone;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;

/** Erst wenn der Schreiber fertig ist, darf die Hacke den nächsten Block lösen. */
final class Quarry {

    private final Township town;
    private final Sites.Ground grounds;
    private final Journal book;
    private final World world;
    private final Sites search;
    private Area candidate;
    private int level;
    private int column;
    private int day;
    private final Stone[] sample = new Stone[Pit.SIZE];
    private boolean cutting;
    private final NamespacedKey key;
    private boolean checked;
    private Pit quietFrom;
    private CompletableFuture<Boolean> quietSaved;

    Quarry(Township town, Sites.Ground grounds, Journal book, NamespacedKey key) {
        this.key = key;
        this.town = town;
        this.grounds = grounds;
        this.book = book;
        world = town.world();
        search = new Sites(Sites.Kind.PIT, town.town().x(), town.town().z());
    }

    void tick(int today) {
        day = today;
        finishQuiet();
        Pit pit = book.pit;
        if (pit == null) {
            for (int i = 0; i < 4 && book.pit == null; i++) {
                seek();
            }
        } else if (pit.forgotten(day) && !cutting && loaded(pit)) {
            world.getChunkAt(pit.area().minX() >> 4, pit.area().minZ() >> 4).getPersistentDataContainer().remove(key);
            book.pit = null;
            book.save();
        } else if (!pit.abandoned() && !cutting && loaded(pit)) {
            if (!checked) {
                recover(pit);
            } else if (pit.due(day) > 0) {
                fill(pit);
            }
        }
    }

    private boolean free(int x, int z, int margin) {
        return grounds.free(x, z, margin);
    }

    private boolean loaded(Pit pit) {
        return Work.loaded(world, pit.area().minX() + 4, pit.area().minZ() + 3, 6);
    }

    private void seek() {
        if (candidate == null) {
            candidate = search.next(this::free, book.grove);
            column = 0;
            return;
        }
        Area all = candidate.grown(1);
        int x = all.minX() + column % all.width();
        int z = all.minZ() + column / all.width();
        if (book.grove != null && candidate.grown(6).meets(book.grove)
            || !Work.loaded(world, x, z, 1) || !free(x, z, candidate.has(x, z) ? 6 : 0)) {
            candidate = null;
            return;
        }
        int y = world.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);
        if (cover(world.getType(x, y, z))) {
            y--;
        }
        if (column == 0) {
            level = y;
        }
        if (level < world.getMinHeight() + 4 || level + 2 >= world.getMaxHeight()
            || y < level || y > level + (candidate.has(x, z) || x == all.minX() ? 0 : 1) || !solid(x, z)) {
            candidate = null;
            return;
        }
        if (candidate.has(x, z)) {
            for (int i = 0; i < Pit.SIZE; i++) {
                Cell cell = Pit.ORDER.get(i);
                if (cell.x() == x - candidate.minX() && cell.z() == z - candidate.minZ()) {
                    sample[i] = read(world.getBlockAt(x, level - cell.down(), z));
                }
            }
        }
        if (++column == all.width() * all.depth()) {
            book.pit = new Pit(candidate, level, List.of(sample), 0, -1, false);
            checked = true;
            book.save();
            candidate = null;
        }
    }

    /** Auch die Wand ringsum und der Boden unter der letzten Schicht müssen durchgehend fest sein. */
    private boolean solid(int x, int z) {
        for (int down = 0; down <= 4; down++) {
            if (!natural(world.getType(x, level - down, z))) {
                return false;
            }
        }
        return true;
    }

    static boolean natural(Material type) {
        return switch (type) {
            case STONE, DEEPSLATE, GRANITE, DIORITE, ANDESITE, TUFF, CALCITE, SANDSTONE, CLAY, GRAVEL, SAND,
                GRASS_BLOCK, DIRT, ROOTED_DIRT, COARSE_DIRT, PODZOL, MOSS_BLOCK, SNOW_BLOCK -> true;
            default -> false;
        };
    }

    private static boolean cover(Material type) {
        return type == Material.SNOW || type == Material.SHORT_GRASS || type == Material.FERN;
    }

    private static Stone read(Block block) {
        Block above = block.getRelative(0, 1, 0);
        return new Stone(block.getBlockData().getAsString(), cover(above.getType()) ? above.getBlockData().getAsString() : "");
    }

    private Block block(Pit pit, Cell cell) {
        return world.getBlockAt(pit.area().minX() + cell.x(), pit.top() - cell.down(), pit.area().minZ() + cell.z());
    }

    /** Der Chunk und die Datei können bei einem Absturz unterschiedlich weit sein, auch beim Auffüllen. */
    private void recover(Pit pit) {
        int[] mark = world.getChunkAt(pit.area().minX() >> 4, pit.area().minZ() >> 4).getPersistentDataContainer()
            .get(key, PersistentDataType.INTEGER_ARRAY);
        Pit visible = pit.resume(mark);
        if (!visible.equals(pit)) {
            book.pit = visible;
            book.save();
        }
        checked = true;
    }

    private void mark(Block here) {
        here.getChunk().getPersistentDataContainer().set(key, PersistentDataType.INTEGER_ARRAY, book.pit.mark());
    }

    private static boolean matches(Block block, Stone stone) {
        if (!natural(block.getType())) {
            return false;
        }
        Material old = Bukkit.createBlockData(stone.block()).getMaterial();
        Material now = block.getType();
        return now == old || (old == Material.DIRT || old == Material.GRASS_BLOCK)
            && (now == Material.DIRT || now == Material.GRASS_BLOCK);
    }

    /** Wer hier baut, behält die Grube samt Zugang. Der Ort sucht sich nach einigen Tagen eine andere. */
    void changed(Block block) {
        Pit pit = book.pit;
        if (block.getWorld() == world && pit != null && !pit.abandoned() && pit.area().has(block.getX(), block.getZ())
            && block.getY() >= pit.top() - 4 && block.getY() <= pit.top() + 2) {
            leave(block);
        }
    }

    private void leave(Block here) {
        book.pit = book.pit.leave(day);
        mark(here);
        book.save();
    }

    private void fill(Pit pit) {
        Area area = pit.area();
        BoundingBox around = new BoundingBox(area.minX(), pit.top() - 4, area.minZ(), area.maxX() + 1, pit.top() + 2,
            area.maxZ() + 1).expand(8);
        if (!world.getChunkAt(area.minX() >> 4, area.minZ() >> 4).isEntitiesLoaded()
            || !world.getNearbyEntities(around, LivingEntity.class::isInstance).isEmpty()) {
            return;
        }
        int index = pit.dug() - 1;
        Block here = block(pit, Pit.ORDER.get(index));
        Stone stone = pit.original().get(index);
        Block above = here.getRelative(0, 1, 0);
        if (!free(here.getX(), here.getZ(), 6) || !here.getRelative(0, -1, 0).isSolid()) {
            return;
        }
        if ((!here.getType().isAir() && !cover(here.getType()) && !matches(here, stone))
            || !above.getType().isAir() && !cover(above.getType())) {
            leave(here);
            return;
        }
        if (!matches(here, stone)) {
            here.setBlockData(Bukkit.createBlockData(stone.block()), false);
            if (index < 9 * 7 && !stone.cover().isEmpty()) {
                above.setBlockData(Bukkit.createBlockData(stone.cover()), false);
            }
        }
        book.pit = pit.filled();
        mark(here);
        book.save();
    }

    Work work() {
        Pit pit = book.pit;
        if (cutting || pit == null || !checked || !pit.open() || !loaded(pit)) {
            return null;
        }
        Block floor = block(pit, pit.stand());
        if (!floor.isSolid() || !floor.getRelative(0, 1, 0).isPassable() || !floor.getRelative(0, 2, 0).isPassable()) {
            return null;
        }
        return new Dig(pit, floor.getLocation().add(0.5, 1, 0.5));
    }

    Point site() {
        return book.pit == null ? null : new Point(book.pit.area().minX() + 4, book.pit.area().minZ() + 3);
    }

    /** Eine Reihe ohne Figur, wo gerade niemand hinsieht. Auch hier steht sie erst in der Datei. */
    void quiet() {
        Pit pit = book.pit;
        if (cutting || pit == null || !checked || !pit.open() || !loaded(pit)) {
            return;
        }
        Pit after = pit;
        int end = Math.min(Pit.SIZE, pit.dug() + 7 - pit.dug() % 7);
        while (after.dug() < end) {
            Block next = block(pit, Pit.ORDER.get(after.dug()));
            if (!safe(next, pit, after.dug())) {
                break;
            }
            after = after.cut(day, read(next));
        }
        if (after != pit) {
            cutting = true;
            quietFrom = pit;
            book.pit = after;
            quietSaved = book.save();
        }
    }

    private void finishQuiet() {
        if (quietSaved == null || !quietSaved.isDone()) {
            return;
        }
        Pit after = book.pit;
        boolean safe = quietSaved.getNow(false) && !after.abandoned() && loaded(after);
        for (int i = quietFrom.dug(); safe && i < after.dug(); i++) {
            safe = read(block(after, Pit.ORDER.get(i))).equals(after.original().get(i));
        }
        if (safe) {
            for (int i = quietFrom.dug(); i < after.dug(); i++) {
                Block block = block(after, Pit.ORDER.get(i));
                block.getRelative(0, 1, 0).setType(Material.AIR, false);
                block.setType(Material.AIR, false);
            }
            mark(block(after, Pit.ORDER.get(quietFrom.dug())));
        } else {
            book.pit = after.abandoned() ? quietFrom.leave(day) : quietFrom;
            book.save();
        }
        quietSaved = null;
        cutting = false;
    }

    private boolean safe(Block block, Pit pit, int number) {
        Material above = block.getRelative(0, 1, 0).getType();
        if (!matches(block, pit.original().get(number)) || !above.isAir() && !cover(above)
            || !free(block.getX(), block.getZ(), 6)) {
            return false;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Block side = block.getRelative(dx, 0, dz);
                if (!natural(side.getRelative(0, -1, 0).getType()) || side.isLiquid()
                    || !pit.area().has(side.getX(), side.getZ()) && !natural(side.getType())) {
                    return false;
                }
            }
        }
        return true;
    }

    private final class Dig extends Work {
        private final int limit;
        private int next = 15;
        private Pit before;
        private CompletableFuture<Boolean> saved;

        Dig(Pit pit, Location stand) {
            super(new Point(pit.area().minX(), pit.area().minZ()), stand);
            limit = pit.end();
        }

        @Override
        boolean step(Stagehand hand, int elapsed) {
            Pit pit = saved == null ? book.pit : before;
            if (elapsed < next || pit.dug() >= limit) {
                return true;
            }
            if (!book.ready() || book.pit.abandoned() || !Quarry.this.loaded(pit)) {
                return false;
            }
            Block target = block(pit, Pit.ORDER.get(pit.dug()));
            Location at = target.getLocation().add(0.5, 0.5, 0.5);
            hand.look(() -> at);
            if (hand.villager().getLocation().distanceSquared(at) > 16 || !safe(target, pit, pit.dug())) {
                return false;
            }
            if (saved == null) {
                before = pit;
                cutting = true;
                book.pit = pit.cut(day, read(target));
                saved = book.save();
            } else if (saved.getNow(false)) {
                if (!read(target).equals(book.pit.original().get(pit.dug()))) {
                    return false;
                }
                hit(hand, target, Sound.BLOCK_STONE_BREAK);
                target.getRelative(0, 1, 0).setType(Material.AIR, false);
                target.setType(Material.AIR, false);
                mark(target);
                cutting = false;
                saved = null;
                next = elapsed + 22;
            }
            return true;
        }

        @Override
        void end() {
            if (saved != null) {
                cutting = false;
                book.pit = book.pit.abandoned() ? before.leave(day) : before;
                book.save();
            }
        }
    }
}
