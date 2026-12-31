package io.github.trytobeatthemaster.serverplugin.kreaturen;

import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Formation;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** Laternen steigen nacheinander auf. Angeklickt leuchten sie hell und schweben über das Fest. */
final class Lanterns extends EventPart {

    static final int COUNT = 12;
    private static final int PAUSE = 6;
    private static final double RADIUS = 7;

    private static final class Lantern {
        final BlockDisplay light;
        final Interaction button;
        boolean lit;

        Lantern(BlockDisplay light, Interaction button) {
            this.light = light;
            this.button = button;
        }
    }

    private final List<Lantern> lanterns = new ArrayList<>();

    Lanterns(Stage stage, GroupEvent event) {
        super(stage, event);
    }

    @Override
    void second(int seconds) {
        if (seconds % PAUSE == 1 && lanterns.size() < COUNT) {
            raise(lanterns.size());
        }
    }

    private void raise(int index) {
        // Der Reihe nach gegenüber, damit überall Licht aufgeht
        Formation.Offset offset = Formation.circle(index * 5 % COUNT, COUNT, RADIUS, 15);
        Location center = event.center();
        Location ground = Stage.ground(center, center.getX() + offset.x(), center.getZ() + offset.z(), 4);
        Location spot = ground != null ? ground : center.clone().add(offset.x(), 0, offset.z());
        BlockDisplay light = stage.helper(spot, BlockDisplay.class, display -> {
            display.setBlock(Material.LANTERN.createBlockData());
            display.setBrightness(new Display.Brightness(7, 7));
            display.setTransformation(shape(0));
        });
        Interaction button = stage.helper(spot.clone().add(0, 0.9, 0), Interaction.class, area -> {
            area.setInteractionWidth(1.2f);
            area.setInteractionHeight(1.5f);
            area.setResponsive(true);
        });
        lanterns.add(new Lantern(light, button));
        // Erst einen Takt später bewegen, sonst sehen Spieler nur das Ende
        event.later(2, () -> glide(light, 1.2f, 40));
        Stage.sound(spot, Sound.BLOCK_LANTERN_PLACE, 0.6f, 0.9f);
    }

    private static void glide(BlockDisplay light, float height, int ticks) {
        if (light.isValid()) {
            light.setInterpolationDelay(0);
            light.setInterpolationDuration(ticks);
            light.setTransformation(shape(height));
        }
    }

    private static Transformation shape(float height) {
        return new Transformation(new Vector3f(-0.5f, height, -0.5f), new AxisAngle4f(), new Vector3f(1), new AxisAngle4f());
    }

    @Override
    boolean click(Entity entity, Player player) {
        for (Lantern lantern : lanterns) {
            if (lantern.button.equals(entity)) {
                if (!lantern.lit) {
                    light(lantern);
                }
                return true;
            }
        }
        return false;
    }

    private void light(Lantern lantern) {
        lantern.lit = true;
        lantern.button.remove();
        lantern.light.setBrightness(new Display.Brightness(15, 15));
        lantern.light.setGlowColorOverride(Color.fromRGB(0xFFD27A));
        lantern.light.setGlowing(true);
        glide(lantern.light, 4.5f, 80);
        Location spot = lantern.light.getLocation().add(0, 1.6, 0);
        Stage.particles(spot, Particle.END_ROD, 12, 0.2);
        Stage.sound(spot, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.2f + Creatures.random(5) * 0.1f);
        event.cheerUp(50.0 / COUNT);
    }

    @Override
    void stop(boolean finished) {
        for (Lantern lantern : lanterns) {
            lantern.light.remove();
            lantern.button.remove();
        }
    }
}
