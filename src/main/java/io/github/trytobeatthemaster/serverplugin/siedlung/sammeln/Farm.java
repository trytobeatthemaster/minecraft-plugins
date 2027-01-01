package io.github.trytobeatthemaster.serverplugin.siedlung.sammeln;

import io.github.trytobeatthemaster.serverplugin.bewohner.koerper.Stagehand;
import io.github.trytobeatthemaster.serverplugin.siedlung.Grounds;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Township;
import io.github.trytobeatthemaster.serverplugin.siedlung.Works;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.TownLayout.Point;
import java.util.LinkedHashSet;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;

final class Farm {

    private final Township town;
    private final Grounds grounds;
    private final Works works;
    private final Parcel parcel;
    private final int y;
    private final Set<Point> ripe = new LinkedHashSet<>();
    private int index;

    Farm(Township town, Grounds grounds, Works works, Parcel parcel, int y) {
        this.town = town;
        this.grounds = grounds;
        this.works = works;
        this.parcel = parcel;
        this.y = y;
    }

    private Block crop(Point point) {
        if (town.world().isChunkLoaded(point.x() >> 4, point.z() >> 4)) {
            Block block = town.world().getBlockAt(point.x(), y, point.z());
            if ((block.getType() == Material.WHEAT || block.getType() == Material.CARROTS)
                && block.getRelative(0, -1, 0).getType() == Material.FARMLAND
                && block.getBlockData() instanceof Ageable plant && plant.getAge() == plant.getMaximumAge()) {
                return block;
            }
        }
        return null;
    }

    void tick() {
        Point p = new Point(parcel.minX() + index % parcel.width(), parcel.minZ() + index / parcel.width());
        index = (index + 1) % (parcel.width() * parcel.depth());
        if (crop(p) == null) {
            ripe.remove(p);
        } else {
            ripe.add(p);
        }
    }

    private boolean ours() {
        return works.finished(town.town(), parcel.building()).filter(parcel::equals).isPresent()
            && !grounds.isTaken(town.town(), parcel.building());
    }

    Work work() {
        Harvest harvest = ripe.size() >= 4 && ours() ? Harvest.choose(ripe) : null;
        if (harvest == null || crop(harvest.stand()) == null) {
            return null;
        }
        Location here = new Location(town.world(), harvest.stand().x() + 0.5, y, harvest.stand().z() + 0.5);
        return new Work(new Point(parcel.x(), parcel.z()), here) {
            private int count;

            @Override
            boolean step(Stagehand hand, int elapsed) {
                if (count >= harvest.crops().size() || elapsed < 20 + count * 27) {
                    return true;
                }
                Point p = harvest.crops().get(count++);
                Block block = crop(p);
                ripe.remove(p);
                if (block == null || !ours() || hand.villager().getLocation().distanceSquared(block.getLocation().add(0.5, 0, 0.5)) > 16) {
                    return false;
                }
                hit(hand, block, Sound.BLOCK_CROP_BREAK);
                Ageable plant = (Ageable) block.getBlockData();
                plant.setAge(0);
                block.setBlockData(plant, false);
                return true;
            }
        };
    }
}
