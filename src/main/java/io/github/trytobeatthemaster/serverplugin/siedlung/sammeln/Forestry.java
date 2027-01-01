package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.siedlung.Grounds;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Area;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import io.github.trytobeatthemaster.serverplugin.wald.Wood;
import io.github.trytobeatthemaster.serverplugin.wald.Woodland;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;

final class Forestry {

    private final Township town;
    private final World world;
    private final Grounds grounds;
    private final Sites.Ground land;
    private final Woodland woodland;
    private final Journal book;
    private final Sites search;
    private final ForestStock stock = new ForestStock();
    private Woodland.Tree checking;
    private Area clearing;
    private int tested;

    Forestry(Township town, Grounds grounds, Woodland woodland, Journal book, Sites.Ground land) {
        this.land = land;
        this.town = town;
        world = town.world();
        this.grounds = grounds;
        this.woodland = woodland;
        this.book = book;
        search = new Sites(Sites.Kind.GROVE, town.town().x(), town.town().z());
    }

    private boolean free(int x, int z) {
        return land.free(x, z, 4) && (book.pit == null || !book.pit.area().grown(4).has(x, z));
    }

    String status() {
        return "Wald: " + stock.trees.size() + (stock.trees.size() == 1 ? " Baum, " : " Bäume, ") + stock.young.size()
            + (stock.young.size() == 1 ? " Setzling." : " Setzlinge.");
    }

    Stream<Point> trees() {
        return stock.trees.stream();
    }

    void tick() {
        for (int i = 0; i < 12 && book.grove == null && stock.scarce(); i++) {
            grove();
        }
        if (checking != null) {
            if (!checking.check(8)) {
                checking = null;
            } else if (checking.inspected()) {
                stock.trees.add(new Point(checking.x(), checking.z()));
                checking = null;
            }
        }
        for (int i = 0; i < 18; i++) {
            Point p = stock.next(town.town().x(), town.town().z());
            if (p != null && scan(p)) {
                break;
            }
        }
    }

    /** Auch auf einem freien Platz kann statt Erde nur Fels liegen. */
    private void grove() {
        if (clearing == null) {
            clearing = search.next((x, z, margin) -> free(x, z) && world.isChunkLoaded(x >> 4, z >> 4),
                book.pit == null ? null : book.pit.area());
            tested = 0;
            return;
        }
        List<Point> spots = Sites.seedlings(clearing);
        Point p = spots.get(tested++);
        if (!Work.loaded(world, p.x(), p.z(), 10) || !free(p.x(), p.z()) || !woodland.soil(top(p.x(), p.z()))
            || book.pit != null && clearing.grown(6).meets(book.pit.area())) {
            clearing = null;
        } else if (tested == spots.size()) {
            book.grove = clearing;
            book.save();
        }
    }

    private Block top(int x, int z) {
        int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        Block block = world.getBlockAt(x, y, z);
        return block.getType() == Material.SNOW ? block.getRelative(0, -1, 0) : block;
    }

    private boolean scan(Point point) {
        int x = point.x();
        int z = point.z();
        if (!world.isChunkLoaded(x >> 4, z >> 4)) {
            return false;
        }
        Block top = top(x, z);
        if (Tag.SAPLINGS.isTagged(top.getRelative(0, 1, 0).getType()) && free(x, z)) {
            stock.young.add(point);
        } else {
            stock.young.remove(point);
        }
        if (!Tag.LOGS.isTagged(top.getType()) || !free(x, z)) {
            stock.trees.remove(point);
            return false;
        }
        if (checking != null || stock.trees.contains(point)) {
            return false;
        }
        Woodland.Tree tree = woodland.tree(top);
        if (tree != null && free(tree.x(), tree.z())) {
            double distance = Math.hypot(tree.x() - town.town().x(), tree.z() - town.town().z());
            if (distance >= 24 && distance <= 90 && !stock.trees.contains(new Point(tree.x(), tree.z()))) {
                checking = tree;
            }
        }
        return true;
    }

    Work work(Location from, Reservations<Work> busy, Predicate<Point> seen) {
        if (book.quota.canFell()) {
            Point next = stock.nearest(from.getX(), from.getZ(), p -> busy.free(p) && seen.test(p) && Work.loaded(world, p.x(), p.z(), 10));
            if (next != null) {
                Woodland.Tree tree = woodland.tree(top(next.x(), next.z()));
                Location stand = tree == null ? null : tree.standing(from);
                if (stand != null && tree.x() == next.x() && tree.z() == next.z() && free(next.x(), next.z())) {
                    return new Felling(next, stand, tree);
                }
                stock.trees.remove(next);
            }
        }
        if (book.grove == null) {
            return null;
        }
        Point p = stock.tend(Sites.seedlings(book.grove), book.quota.canPlant(),
            point -> busy.free(point) && seen.test(point) && Work.loaded(world, point.x(), point.z(), 10) && free(point.x(), point.z()));
        if (p == null) {
            return null;
        }
        Block soil = top(p.x(), p.z());
        Location stand = town.outdoors(p.x() + 1.5, p.z() + 0.5);
        return stand == null ? null : new Tending(p, stand, soil.getRelative(0, 1, 0));
    }

    /** Dieselbe Arbeit ohne Figur, wo gerade niemand hinsieht: ein Baum oder ein Setzling. */
    void quiet(Reservations<Work> busy, Predicate<Point> unseen) {
        Predicate<Point> open = p -> busy.free(p) && Work.loaded(world, p.x(), p.z(), 10) && unseen.test(p);
        Point next = book.quota.canFell() ? stock.nearest(town.town().x(), town.town().z(), open) : null;
        if (next != null) {
            stock.trees.remove(next);
            Woodland.Tree tree = woodland.tree(top(next.x(), next.z()));
            if (tree != null && tree.x() == next.x() && tree.z() == next.z() && tree.check(Integer.MAX_VALUE)) {
                fell(tree, next, log -> { });
            }
            return;
        }
        Point p = book.grove == null || !book.quota.canPlant() ? null
            : stock.tend(Sites.seedlings(book.grove), true, point -> open.test(point) && free(point.x(), point.z()));
        if (p != null && !stock.young.contains(p)) {
            plant(p, top(p.x(), p.z()).getRelative(0, 1, 0));
        }
    }

    private Wood wood(Block place) {
        return grounds.terrain(town.town()).snowy() || place.getType() == Material.SNOW ? Wood.SPRUCE : Wood.OAK;
    }

    private boolean plant(Point site, Block place) {
        if (!book.quota.canPlant() || !woodland.plant(place, wood(place), this::free)) {
            return false;
        }
        stock.young.add(site);
        book.quota = book.quota.plant();
        book.save();
        return true;
    }

    /** @param before bekommt jeden Stamm, bevor er verschwindet */
    private boolean fell(Woodland.Tree tree, Point site, Consumer<Block> before) {
        List<Block> logs = tree.ready(this::free);
        if (!book.quota.canFell() || logs.isEmpty()) {
            return false;
        }
        book.quota = book.quota.fell();
        book.save();
        logs.forEach(before);
        logs.forEach(log -> log.setType(Material.AIR));
        if (tree.replant(this::free)) {
            stock.young.add(site);
        }
        return true;
    }

    private final class Tending extends Work {
        private final Block place;
        private final Wood wood;
        private int water;
        private boolean tended;

        Tending(Point site, Location stand, Block place) {
            super(site, stand);
            this.place = place;
            wood = wood(place);
        }

        @Override
        boolean step(Stagehand hand, int elapsed) {
            if (!loaded(place.getLocation()) || !free(site.x(), site.z())) {
                return false;
            }
            Location at = place.getLocation().add(0.5, 0.5, 0.5);
            hand.look(() -> at);
            if (!Tag.SAPLINGS.isTagged(place.getType())) {
                hand.hold(Material.matchMaterial(wood.sapling()));
                if (elapsed < 80) {
                    return true;
                }
                if (tended || !plant(site, place)) {
                    return false;
                }
                hand.sound(Sound.BLOCK_GRASS_PLACE, 0.6f, 1);
            }
            tended = true;
            hand.hold(Material.WATER_BUCKET);
            if (elapsed >= water) {
                water = elapsed + 25;
                world.spawnParticle(Particle.SPLASH, at, 12, 0.2, 0.2, 0.2, 0);
                hand.sound(Sound.ITEM_BOTTLE_EMPTY, 0.4f, 1);
            }
            return true;
        }
    }

    private final class Felling extends Work {
        private final Woodland.Tree tree;
        private final List<BlockDisplay> trunk = new ArrayList<>();
        private int next;
        private int gone;

        Felling(Point site, Location stand, Woodland.Tree tree) {
            super(site, stand);
            this.tree = tree;
        }

        @Override
        public int duration() {
            return 320;
        }

        @Override
        boolean step(Stagehand hand, int elapsed) {
            if (trunk.isEmpty()) {
                if (!loaded(world, site.x(), site.z(), 10) || !tree.check(14) || !free(site.x(), site.z())) {
                    stock.trees.remove(site);
                    return false;
                }
                if (elapsed >= next) {
                    next = elapsed + 24;
                    hit(hand, tree.foot(), Sound.BLOCK_WOOD_HIT);
                }
                if (elapsed < 250) {
                    return true;
                }
                stock.trees.remove(site);
                // Bei Abbruch bleiben nie halbe Bäume in der Luft hängen.
                if (!fell(tree, site, log -> trunk.add(world.spawn(log.getLocation(), BlockDisplay.class, display -> {
                    display.setPersistent(false);
                    display.setBlock(log.getBlockData());
                })))) {
                    return false;
                }
            }
            int count = Math.min(trunk.size(), 1 + (elapsed - 250) * trunk.size() / 55);
            while (gone < count) {
                BlockDisplay log = trunk.get(gone++);
                Location at = log.getLocation().add(0.5, 0.5, 0.5);
                world.spawnParticle(Particle.BLOCK, at, 10, 0.25, 0.25, 0.25, 0, log.getBlock());
                if (gone == count) {
                    world.playSound(at, Sound.BLOCK_WOOD_BREAK, 0.55f, 1);
                }
                log.remove();
            }
            return true;
        }

        @Override
        void end() {
            trunk.forEach(BlockDisplay::remove);
        }
    }
}
