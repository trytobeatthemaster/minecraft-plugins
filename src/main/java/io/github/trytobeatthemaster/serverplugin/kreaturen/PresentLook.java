package io.github.trytobeatthemaster.serverplugin.kreaturen;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Ein Päckchen aus Anzeige-Entitäten: Schachtel, zwei Bänder und eine Schleife. */
final class PresentLook {

    private static final Material[][] WRAPPINGS = {
        {Material.RED_WOOL, Material.GOLD_BLOCK}, {Material.LIME_WOOL, Material.RED_CONCRETE},
        {Material.LIGHT_BLUE_WOOL, Material.WHITE_CONCRETE}, {Material.PURPLE_WOOL, Material.YELLOW_CONCRETE}};

    /** Teil des Päckchens, Maße in Blöcken bei Größe 1, Mitte waagerecht bei 0. */
    private record Part(BlockDisplay display, Vector3f offset, Vector3f size) {
    }

    private final List<Part> parts = new ArrayList<>();
    private final float size;
    private final float lift;

    /** lift verschiebt das Päckchen gegenüber dem Punkt, an dem es sitzt. */
    PresentLook(Stage stage, Location spot, float size, float lift) {
        this.size = size;
        this.lift = lift;
        Material[] colors = WRAPPINGS[ThreadLocalRandom.current().nextInt(WRAPPINGS.length)];
        part(stage, spot, colors[0], new Vector3f(-0.5f, 0, -0.5f), new Vector3f(1, 0.9f, 1));
        part(stage, spot, colors[1], new Vector3f(-0.1f, -0.01f, -0.51f), new Vector3f(0.2f, 0.92f, 1.02f));
        part(stage, spot, colors[1], new Vector3f(-0.51f, -0.01f, -0.1f), new Vector3f(1.02f, 0.92f, 0.2f));
        part(stage, spot, colors[1], new Vector3f(-0.2f, 0.9f, -0.1f), new Vector3f(0.4f, 0.18f, 0.2f));
        tilt(0, 0);
    }

    private void part(Stage stage, Location spot, Material material, Vector3f offset, Vector3f dimensions) {
        Location upright = spot.clone();
        upright.setYaw(0);
        upright.setPitch(0);
        parts.add(new Part(stage.helper(upright, BlockDisplay.class, display -> display.setBlock(material.createBlockData())),
            offset, dimensions));
    }

    /** Kippt das ganze Päckchen um den Boden, weich über so viele Ticks. */
    void tilt(double degrees, int ticks) {
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.toRadians(degrees));
        for (Part part : parts) {
            Vector3f offset = rotation.transform(new Vector3f(part.offset()).mul(size)).add(0, lift, 0);
            part.display().setInterpolationDelay(0);
            part.display().setInterpolationDuration(ticks);
            part.display().setTransformation(new Transformation(offset, new Quaternionf(rotation),
                new Vector3f(part.size()).mul(size), new Quaternionf()));
        }
    }

    void ride(Entity carrier) {
        parts.forEach(part -> carrier.addPassenger(part.display()));
    }

    void moveTo(Location spot) {
        Location upright = spot.clone();
        upright.setYaw(0);
        upright.setPitch(0);
        each(display -> {
            display.leaveVehicle();
            display.teleport(upright);
        });
    }

    void remove() {
        each(Entity::remove);
    }

    private void each(Consumer<BlockDisplay> action) {
        parts.forEach(part -> action.accept(part.display()));
    }
}
