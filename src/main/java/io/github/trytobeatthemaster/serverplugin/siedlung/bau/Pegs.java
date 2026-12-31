package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Pflöcke an den vier Ecken: Hier soll etwas entstehen, noch fehlt Material. Nur Anzeigen, keine Blöcke. */
final class Pegs {

    private static final float THICK = 0.5f;
    private static final float HIGH = 0.8f;

    private final World world;
    private final Parcel parcel;
    private List<BlockDisplay> pegs = List.of();

    Pegs(World world, Parcel parcel) {
        this.world = world;
        this.parcel = parcel;
    }

    boolean isStanding() {
        return !pegs.isEmpty() && pegs.stream().allMatch(Entity::isValid);
    }

    void place() {
        remove();
        List<BlockDisplay> placed = new ArrayList<>();
        for (int x : new int[] {parcel.minX(), parcel.maxX()}) {
            for (int z : new int[] {parcel.minZ(), parcel.maxZ()}) {
                int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES) + 1;
                placed.add(world.spawn(new Location(world, x + 0.5, y, z + 0.5), BlockDisplay.class, peg -> {
                    peg.setPersistent(false);
                    peg.setBlock(Material.SPRUCE_FENCE.createBlockData());
                    peg.setTransformation(new Transformation(new Vector3f(-THICK / 2, 0, -THICK / 2), new Quaternionf(),
                        new Vector3f(THICK, HIGH, THICK), new Quaternionf()));
                }));
            }
        }
        pegs = placed;
    }

    void remove() {
        pegs.forEach(Entity::remove);
        pegs = List.of();
    }
}
