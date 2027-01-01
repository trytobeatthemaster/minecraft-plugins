package io.github.trytobeatthemaster.serverplugin.gebiet;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

/** Die Gebiete in ihrer Welt. Jede Frage hier ist ein Griff ins Raster, es wird nie ein Chunk geladen. */
final class Territory {

    final World world;
    final Regions regions;
    final Notices notices = new Notices();
    /** Admins, die gerade überall bauen dürfen. Gilt bis zum Abmelden, damit es niemand vergisst. */
    final Set<UUID> builders = new HashSet<>();

    Territory(World world, Regions regions) {
        this.world = world;
        this.regions = regions;
    }

    boolean isLocked(Block block) {
        return block.getWorld().equals(world) && regions.accessAt(block.getX(), block.getZ()) != Access.OPEN;
    }

    boolean isLocked(Location spot) {
        return world.equals(spot.getWorld()) && regions.accessAt(spot.getBlockX(), spot.getBlockZ()) != Access.OPEN;
    }

    boolean isLocked(Entity entity) {
        return entity.getWorld().equals(world) && regions.accessAt((int) Math.floor(entity.getX()), (int) Math.floor(entity.getZ())) != Access.OPEN;
    }

    boolean isSite(Location spot) {
        return world.equals(spot.getWorld()) && regions.accessAt(spot.getBlockX(), spot.getBlockZ()) == Access.SITE;
    }

    boolean mayBuild(Player player) {
        return builders.contains(player.getUniqueId());
    }

    Region at(Location spot) {
        return regions.at(spot.getBlockX(), spot.getBlockZ());
    }

    /** Der Hinweis des Gebiets, sonst der übliche. */
    void refuse(Player player, Location spot, String usual) {
        Region region = at(spot);
        boolean site = regions.access(region) == Access.SITE;
        notices.tell(player, !region.hint().isEmpty() ? region.hint() : site ? Notices.SITE : usual);
    }

    /** Mitte des nächsten Chunks, in dem alles erlaubt ist (open) oder den man wenigstens betreten darf. Null, wenn es keinen gibt. */
    Location nearest(Location from, boolean open) {
        var border = world.getWorldBorder();
        RegionMap.ChunkSpot spot = regions.map().nearest(from.getBlockX() >> 4, from.getBlockZ() >> 4,
            region -> open ? regions.access(region) == Access.OPEN : regions.access(region) != Access.SITE,
            chunk -> border.isInside(new Location(world, chunk.x() * 16 + 8, 64, chunk.z() * 16 + 8)));
        return spot == null ? null : new Location(world, spot.x() * 16 + 8.5, from.getY(), spot.z() * 16 + 8.5);
    }
}
