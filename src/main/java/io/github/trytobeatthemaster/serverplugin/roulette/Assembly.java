package io.github.trytobeatthemaster.serverplugin.roulette;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bautrupp.BuildPlan;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Ground;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Routes;
import io.github.trytobeatthemaster.serverplugin.roulette.Place.Cell;
import io.github.trytobeatthemaster.serverplugin.roulette.spiel.Felt;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** Auftrag an den Bautrupp: nur die Tischplatte. Am Boden und darüber ändert er nichts, der Tisch darf ja auch im Haus stehen. */
final class Assembly implements BuildPlan, Ground {

    static final String SLAB = "minecraft:dark_oak_slab[type=top]";
    private static final int EXTENT = 9;

    private final World world;
    /** Block in der Tischmitte, darauf beziehen sich alle Koordinaten */
    private final Cell middle;
    private final List<Part> parts;
    private final Routes routes;

    /** start: freie Stelle neben dem Tisch. */
    Assembly(World world, Place place, Cell start) {
        this.world = world;
        middle = place.cell(Felt.LENGTH / 2, Felt.WIDTH / 2);
        Part wheel = new Part("Kessel", 2);
        Part field = new Part("Spielfeld", 2);
        for (int along = 0; along < Felt.LENGTH; along++) {
            for (int across = 0; across < Felt.WIDTH; across++) {
                (along < 4 ? wheel : field).blocks.put(relative(place.cell(along, across)), SLAB);
            }
        }
        parts = List.of(wheel, field);
        routes = new Routes((x, z) -> isWalkable(world, place, middle.x() + x, middle.z() + z), EXTENT, relative(start));
    }

    private Pos relative(Cell cell) {
        return new Pos(cell.x() - middle.x(), 1, cell.z() - middle.z());
    }

    /** Kann man neben dem Tisch an dieser Stelle stehen? */
    static boolean isWalkable(World world, Place place, int x, int z) {
        double u = place.u(x + 0.5, z + 0.5);
        double v = place.v(x + 0.5, z + 0.5);
        if (u > 0 && u < Felt.LENGTH && v > 0 && v < Felt.WIDTH) {
            return false;
        }
        Block feet = world.getBlockAt(x, place.y(), z);
        return feet.isPassable() && !feet.isLiquid() && feet.getRelative(0, 1, 0).isPassable() && feet.getRelative(0, -1, 0).isSolid();
    }

    // ------------------------------------------------------------------ Bauplan

    @Override
    public int extent() {
        return EXTENT;
    }

    @Override
    public List<Part> parts() {
        return parts;
    }

    @Override
    public List<Map.Entry<Pos, String>> floorOrder() {
        return List.of();
    }

    @Override
    public Routes routes() {
        return routes;
    }

    @Override
    public String blockAt(Pos pos) {
        return parts.stream().map(part -> part.blocks.get(pos)).filter(Objects::nonNull).findFirst().orElse(null);
    }

    @Override
    public boolean usesColumn(int x, int z) {
        return false;
    }

    @Override
    public int crew() {
        return 4;
    }

    @Override
    public int duration() {
        return 160;
    }

    // -------------------------------------------------------------------- Platz

    @Override
    public World world() {
        return world;
    }

    @Override
    public int floor() {
        return middle.y() - 1;
    }

    @Override
    public Block block(Pos pos) {
        return world.getBlockAt(middle.x() + pos.x(), floor() + pos.y(), middle.z() + pos.z());
    }

    @Override
    public Location at(double x, double y, double z, float yaw) {
        return new Location(world, middle.x() + 0.5 + x, floor() + y, middle.z() + 0.5 + z, yaw, 0);
    }

    @Override
    public double standingHeight(double x, double z) {
        return 1;
    }

    /** Der Trupp schickt sonst alle Tiere im Umkreis an die Oberfläche, hier reicht es, wenn sie auf den Tisch steigen. */
    @Override
    public boolean isAtHome(Entity entity) {
        return true;
    }

    @Override
    public void placed(Pos pos, BlockData data) {
        Block block = block(pos);
        for (Entity entity : world.getNearbyEntities(block.getBoundingBox())) {
            // Spieler hebt der Trupp selbst, seine eigenen Leute haben keine KI
            if (entity instanceof LivingEntity living && !(living instanceof Player) && living.hasAI()) {
                Location up = living.getLocation();
                up.setY(block.getY() + 1);
                living.teleport(up);
            }
        }
    }
}
