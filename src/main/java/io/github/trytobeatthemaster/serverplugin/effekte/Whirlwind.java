package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Vector;

/** Wirbelsturm aus Schnee, der Eisbrocken und Geschenke mitreißt und am Ende auseinanderfliegt. */
final class Whirlwind extends Effect {

    private static final int DURATION = 460;
    private static final double HEIGHT = 14;
    private static final Material[] DEBRIS = {Material.SNOW_BLOCK, Material.PACKED_ICE, Material.RED_WOOL,
        Material.SNOW_BLOCK, Material.SPRUCE_LEAVES, Material.BLUE_ICE, Material.LIME_WOOL};

    private final List<BlockDisplay> debris = new ArrayList<>();
    private Location foot;

    Whirlwind(Stage stage) {
        super(stage);
    }

    @Override
    protected boolean tick(int tick) {
        if (tick % 5 == 0 || foot == null) {
            foot = stage.ground(9 * Math.sin(tick * 0.018), 16 + 5 * Math.sin(tick * 0.031));
        }
        double strength = Math.min(1, tick / 60.0);
        for (int i = 0; i < 36; i++) {
            double height = (i + tick % 3 / 3.0) / 36 * strength;
            double angle = tick * 0.45 + height * 9 + i % 3 * 2 * Math.PI / 3;
            Location at = around(height, angle, 1);
            Vector push = new Vector(-Math.sin(angle), 0.25, Math.cos(angle)).multiply(0.2);
            fling(i % 6 == 0 ? Particle.CLOUD : Particle.SNOWFLAKE, at, push);
        }
        puff(Particle.ITEM_SNOWBALL, foot, 6, 1.2, 0);
        if (tick % 2 == 0) {
            whirl(tick, strength);
        }
        if (tick % 25 == 0) {
            sound(foot, Sound.ITEM_ELYTRA_FLYING, 0.5, 0.7);
            sound(foot, Sound.ENTITY_BREEZE_WHIRL, 2, 0.6);
        }
        return tick < DURATION;
    }

    private void whirl(int tick, double strength) {
        if (tick % 10 == 0 && debris.size() < 14) {
            debris.add(cube(foot, DEBRIS[debris.size() % DEBRIS.length], 0.5 + debris.size() % 3 * 0.15, 2));
        }
        for (int i = 0; i < debris.size(); i++) {
            double height = (0.5 + 0.45 * Math.sin(tick * 0.03 + i * 1.7)) * strength;
            Location at = around(height, tick * 0.3 + i * 2.4, 1.25);
            at.setYaw(tick * 14 % 360 - 180);
            debris.get(i).teleport(at);
        }
    }

    /** height von 0 bis 1. Der Trichter wird nach oben breiter. */
    private Location around(double height, double angle, double scale) {
        double radius = (0.7 + height * height * 5) * scale;
        return foot.clone().add(Math.cos(angle) * radius, height * HEIGHT, Math.sin(angle) * radius);
    }

    @Override
    void end() {
        if (foot != null) {
            Location middle = foot.clone().add(0, HEIGHT / 2, 0);
            puff(Particle.SNOWFLAKE, middle, 250, 2, 0.5);
            puff(Particle.CLOUD, middle, 60, 2, 0.3);
            sound(middle, Sound.ENTITY_BREEZE_WIND_BURST, 3, 0.7);
        }
        super.end();
    }
}
