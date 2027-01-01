package io.github.trytobeatthemaster.serverplugin.ski;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.joml.Matrix4f;

/** Ein Spieler auf Skiern: liest die Tasten, bewegt ihn und zeigt die Bretter unter seinen Füßen. */
final class Skier {

    private static final Material[] COLORS = {
        Material.RED_CONCRETE, Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.YELLOW_CONCRETE,
        Material.PURPLE_CONCRETE, Material.ORANGE_CONCRETE, Material.PINK_CONCRETE, Material.CYAN_CONCRETE};
    private static final int BOARDS = 2;
    private static final int PARTS = 2 * BOARDS;
    /** So lange bleiben die Bretter lose, nachdem jemand den Spieler teleportieren will. */
    private static final int LOOSE_TICKS = 40;
    /** Über so viele Ticks wird gemessen. Der Client hinkt um die Laufzeit hinterher. */
    private static final int MEMORY = 8;
    private static final int SIDE_KEYS = 35;
    private static final double AIR_STEP = 0.02;

    private final Player player;
    private final SkiPhysics physics = new SkiPhysics();
    private final NamespacedKey stepKey;
    private final NamespacedKey jumpKey;
    private final List<BlockDisplay> parts = new ArrayList<>();
    private final Matrix4f[] shapes = new Matrix4f[PARTS];
    private final double[] measured = new double[MEMORY];
    private Location last;
    private int tick;
    private int looseUntil;
    private boolean mounting;
    private boolean flew;

    Skier(Plugin plugin, Player player) {
        this.player = player;
        stepKey = new NamespacedKey(plugin, "ski_stufe");
        jumpKey = new NamespacedKey(plugin, "ski_sprung");
    }

    void tick() {
        tick++;
        Location feet = player.getLocation();
        measured[tick % MEMORY] = last == null || !last.getWorld().equals(feet.getWorld()) ? 0
            : Math.hypot(feet.getX() - last.getX(), feet.getZ() - last.getZ());
        last = feet;

        Input input = player.getCurrentInput();
        int side = (input.isRight() ? SIDE_KEYS : 0) - (input.isLeft() ? SIDE_KEYS : 0);
        double yaw = feet.getYaw() + side;
        // Gleich nach einem Befehl oder Teleport soll ihn nichts weiterschieben
        boolean free = tick >= looseUntil;
        boolean rides = free && physics.step(Slope.measure(feet, physics.isMoving() ? physics.heading : yaw, player.isOnGround()),
            new SkiPhysics.Controls(yaw, input.isForward(), input.isBackward(), input.isSprint(), input.isJump()), fastest());
        modify(Attribute.STEP_HEIGHT, stepKey, 0.5, AttributeModifier.Operation.ADD_NUMBER, rides);
        // Abspringen rechnet SkiPhysics, der eigene Sprung des Clients käme ihr in die Quere
        modify(Attribute.JUMP_STRENGTH, jumpKey, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1, rides);
        if (rides) {
            player.setVelocity(new Vector(physics.motionX, physics.motionY, physics.motionZ).subtract(steps(feet, input)));
            effects(feet);
        }
        flew = physics.airborne;
        show(feet, rides);
    }

    private double fastest() {
        double most = 0;
        for (double speed : measured) {
            most = Math.max(most, speed);
        }
        return most;
    }

    /** Was der Client für die gedrückten Tasten noch selbst dazurechnet. */
    private Vector steps(Location feet, Input input) {
        double forward = (input.isForward() ? 1 : 0) - (input.isBackward() ? 1 : 0);
        double left = (input.isLeft() ? 1 : 0) - (input.isRight() ? 1 : 0);
        if (forward == 0 && left == 0) {
            return new Vector();
        }
        double strength = 0.98 * (physics.airborne ? AIR_STEP : player.getAttribute(Attribute.MOVEMENT_SPEED).getValue() * Slope.grip(feet))
            * (player.isSneaking() ? 0.3 : 1) / Math.hypot(forward, left);
        double angle = Math.toRadians(feet.getYaw());
        return new Vector(left * Math.cos(angle) - forward * Math.sin(angle), 0, left * Math.sin(angle) + forward * Math.cos(angle))
            .multiply(strength);
    }

    private void modify(Attribute attribute, NamespacedKey key, double amount, AttributeModifier.Operation operation, boolean on) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null || on == (instance.getModifier(key) != null)) {
            return;
        }
        if (on) {
            instance.addTransientModifier(new AttributeModifier(key, amount, operation, EquipmentSlotGroup.ANY));
        } else {
            instance.removeModifier(key);
        }
    }

    // ------------------------------------------------------------ Bretter

    private void show(Location feet, boolean rides) {
        if (player.isInvisible()) {
            remove();
            return;
        }
        if (parts.size() != PARTS || parts.stream().anyMatch(part -> !part.isValid() || !part.getWorld().equals(feet.getWorld()))) {
            remove();
            spawn(feet);
        }
        double yaw = rides ? physics.heading : player.getBodyYaw();
        // Angehängt ruckeln sie nicht, verhindern aber Weltwechsel. Deshalb nur während der Fahrt
        mounting = true;
        for (BlockDisplay part : parts) {
            if (rides && part.getVehicle() == null) {
                player.addPassenger(part);
            } else if (!rides && part.getVehicle() != null) {
                part.leaveVehicle();
            }
            if (part.getVehicle() == null) {
                Location place = feet.clone().add(0, player.getHeight(), 0);
                place.setRotation((float) yaw, 0);
                if (!place.equals(part.getLocation())) {
                    part.teleport(place);
                }
            } else {
                part.setRotation((float) yaw, 0);
            }
        }
        mounting = false;
        shape(rides && !physics.airborne ? Math.atan(physics.slope) : physics.airborne ? 0.15 : 0, rides ? physics.turned : 0);
    }

    private void spawn(Location feet) {
        Material color = COLORS[Math.floorMod(player.getUniqueId().hashCode(), COLORS.length)];
        for (int i = 0; i < PARTS; i++) {
            parts.add(feet.getWorld().spawn(feet.clone().add(0, player.getHeight(), 0), BlockDisplay.class, created -> {
                created.setBlock(color.createBlockData());
                created.setPersistent(false);
                created.setTeleportDuration(2);
                created.setInterpolationDuration(3);
            }));
        }
    }

    /** Hängt am Kopf des Spielers, deshalb wird alles um seine Größe nach unten geschoben. */
    private void shape(double rise, double turned) {
        for (int i = 0; i < parts.size(); i++) {
            double side = i % 2 == 0 ? -0.17 : 0.17;
            Matrix4f matrix = new Matrix4f().translate(0, (float) (0.04 - player.getHeight()), 0)
                .rotateX((float) -rise).rotateZ((float) Math.toRadians(Math.clamp(turned * 4, -25, 25)));
            if (i < BOARDS) {
                matrix.translate((float) side - 0.08f, -0.03f, -0.85f).scale(0.16f, 0.05f, 1.8f);
            } else {
                // Die Spitze biegt sich nach oben
                matrix.translate((float) side - 0.08f, -0.03f, 0.93f).rotateX(-0.6f).scale(0.16f, 0.05f, 0.3f);
            }
            BlockDisplay part = parts.get(i);
            Matrix4f before = shapes[i];
            if (before == null || !before.equals(matrix, 0.005f)) {
                shapes[i] = matrix;
                part.setInterpolationDelay(0);
                part.setTransformationMatrix(matrix);
            }
        }
    }

    private void remove() {
        mounting = true;
        parts.forEach(Entity::remove);
        mounting = false;
        parts.clear();
        Arrays.fill(shapes, null);
    }

    // ------------------------------------------------------ Schnee und Ton

    private void effects(Location feet) {
        double speed = physics.speed;
        boolean snow = !physics.airborne && Slope.surface(feet) == SkiPhysics.Surface.SNOW;
        if (flew && !physics.airborne && speed > 0.3) {
            feet.getWorld().spawnParticle(Particle.CLOUD, feet, 15, 0.5, 0.05, 0.5, 0.06);
            feet.getWorld().playSound(feet, Sound.BLOCK_SNOW_BREAK, SoundCategory.PLAYERS, 0.8f, 0.6f);
        }
        if (snow && speed > 0.25) {
            boolean carves = Math.abs(physics.turned) > 2.5 || player.getCurrentInput().isBackward();
            feet.getWorld().spawnParticle(carves ? Particle.CLOUD : Particle.SNOWFLAKE, feet.clone().add(0, 0.1, 0),
                carves ? 4 : 2, 0.3, 0.05, 0.3, 0.02);
            if (tick % (carves ? 4 : 8) == 0) {
                feet.getWorld().playSound(feet, Sound.BLOCK_POWDER_SNOW_STEP, SoundCategory.PLAYERS, 0.4f, (float) (0.7 + speed * 0.4));
            }
        }
        if (tick % 5 == 0 && speed > 0.5) {
            player.sendActionBar(Component.text(String.format(Locale.GERMANY, "%.0f km/h", speed * 20 * 3.6), NamedTextColor.AQUA));
        }
    }

    // ------------------------------------------------------------- Anhalten

    /** Lässt den Spieler los, damit er teleportiert werden kann. */
    void halt() {
        loosen();
        mounting = true;
        parts.forEach(Entity::leaveVehicle);
        mounting = false;
    }

    /** Die übrigen Bretter löst erst der nächste Tick: Wer sie gerade der Reihe nach absetzt, zählt sonst ins Leere. */
    void dropped(Entity part) {
        if (!mounting && part instanceof BlockDisplay display && parts.contains(display)) {
            loosen();
        }
    }

    private void loosen() {
        physics.stop();
        last = null;
        looseUntil = tick + LOOSE_TICKS;
    }

    void end() {
        remove();
        modify(Attribute.STEP_HEIGHT, stepKey, 0, AttributeModifier.Operation.ADD_NUMBER, false);
        modify(Attribute.JUMP_STRENGTH, jumpKey, 0, AttributeModifier.Operation.ADD_NUMBER, false);
    }
}
