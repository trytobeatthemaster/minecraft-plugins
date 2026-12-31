package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;

/** Leuchtende Drohnen steigen vom Boden auf und fliegen nacheinander verschiedene Bilder. */
final class DroneShow extends Effect {

    /** move: Flugzeit bis zum Bild, höchstens 59 Ticks. hold: wie lange es danach stehen bleibt. */
    record Scene(Formation formation, int move, int hold) {
    }

    private static final double FORWARD = 34;
    private static final double BASE_HEIGHT = 12;
    private static final double SIZE = 0.5;
    private static final int PARKED_TICKS = 25;
    private static final int LANDING_TICKS = 59;
    private static final int SPIN_STEP = 10;

    private static final class Drone {
        final BlockDisplay display;
        final Location pad;
        Location from;
        Location to;
        Formation.Dot dot;

        Drone(BlockDisplay display, Location pad) {
            this.display = display;
            this.pad = pad;
            from = pad;
            to = pad;
        }
    }

    private final List<Scene> scenes;
    private final List<Drone> drones = new ArrayList<>();
    private int scene = -1;
    private int sceneStart = PARKED_TICKS;

    DroneShow(Stage stage, List<Scene> scenes) {
        super(stage);
        this.scenes = scenes;
    }

    /** Die normale Show, am Ende steht der Text am Himmel. */
    static DroneShow classic(Stage stage, String text) {
        String message = text.isEmpty() ? Formation.greeting(Formation.today()) : text;
        return new DroneShow(stage, List.of(
            new Scene(Formation.flake(), 59, 125),
            new Scene(Formation.tree(), 50, 125),
            new Scene(Formation.snowman(), 50, 70),
            new Scene(Formation.reindeer(), 50, 70),
            new Scene(Formation.heart(), 50, 125),
            new Scene(Formation.text(message, 0.9), 50, 160)));
    }

    @Override
    protected boolean tick(int tick) {
        if (tick == 0) {
            park();
        }
        if (tick < PARKED_TICKS) {
            return true;
        }
        int time = tick - sceneStart;
        if (scene >= 0 && scene < scenes.size() && time >= scenes.get(scene).move + scenes.get(scene).hold
            || scene < 0) {
            scene++;
            sceneStart = tick;
            time = 0;
        }
        if (scene >= scenes.size()) {
            return land(time);
        }
        Scene current = scenes.get(scene);
        if (time == 0) {
            assign(current);
        } else if (time == 1) {
            // Die Flugzeit muss vor dem Ziel beim Client sein, deshalb erst einen Tick später los
            fly();
        } else if (time < current.move) {
            trail((double) time / current.move);
        } else if (current.formation.spins()) {
            spin(time - current.move, current.hold);
        }
        return true;
    }

    private void park() {
        int count = scenes.stream().mapToInt(scene -> scene.formation.dots().size()).max().orElse(0);
        int columns = 26;
        for (int i = 0; i < count; i++) {
            Location pad = stage.ground((i % columns - (columns - 1) / 2.0) * 1.1, 18 + i / columns * 1.1).add(0, 0.4, 0);
            drones.add(new Drone(cube(pad, Material.SEA_LANTERN, SIZE, 0), pad));
        }
        sound(stage.at(0, 0, 18), Sound.BLOCK_BEACON_ACTIVATE, 3, 1.6);
    }

    /** Von links nach rechts zuteilen, dann fliegt niemand quer durchs Bild. */
    private void assign(Scene next) {
        List<Formation.Dot> dots = new ArrayList<>(next.formation.dots());
        dots.sort(Comparator.comparingDouble(Formation.Dot::x).thenComparingDouble(Formation.Dot::y));
        drones.sort(Comparator.comparingDouble((Drone drone) -> right(drone.to))
            .thenComparingDouble(drone -> drone.to.getY()));
        for (int i = 0; i < drones.size(); i++) {
            Drone drone = drones.get(i);
            drone.dot = dots.get((int) ((long) i * dots.size() / drones.size())); // Überzählige doppeln sich
            drone.from = drone.to;
            drone.to = position(drone.dot, 0);
            drone.display.setTeleportDuration(next.move);
            drone.display.setBlock(drone.dot.color().createBlockData());
        }
        sound(stage.at(0, BASE_HEIGHT, FORWARD), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 5, 0.8 + scene % 5 * 0.15);
    }

    private double right(Location location) {
        double angle = Math.toRadians(stage.yaw());
        return -Math.cos(angle) * (location.getX() - stage.x()) - Math.sin(angle) * (location.getZ() - stage.z());
    }

    private Location position(Formation.Dot dot, double angle) {
        double x = dot.x() * Math.cos(angle) - dot.z() * Math.sin(angle);
        double z = dot.x() * Math.sin(angle) + dot.z() * Math.cos(angle);
        return stage.at(x, BASE_HEIGHT + dot.y(), FORWARD + z);
    }

    private void fly() {
        drones.forEach(drone -> drone.display.teleport(drone.to));
    }

    /** Genau eine Umdrehung, während das Bild steht. Danach zeigt es wieder nach vorn. */
    private void spin(int time, int hold) {
        if (time == 0) {
            drones.forEach(drone -> drone.display.setTeleportDuration(SPIN_STEP));
        }
        int steps = Math.max(1, (hold - 5) / SPIN_STEP);
        if (time % SPIN_STEP == 1 && time / SPIN_STEP < steps) {
            double angle = 2 * Math.PI * (time / SPIN_STEP + 1) / steps;
            drones.forEach(drone -> drone.to = position(drone.dot, angle));
            fly();
        }
    }

    private void trail(double progress) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 12; i++) {
            Drone drone = drones.get(random.nextInt(drones.size()));
            Location now = drone.from.clone().add(drone.to.clone().subtract(drone.from).multiply(progress));
            puff(Particle.SNOWFLAKE, now, 1, 0.05, 0.01);
        }
    }

    private boolean land(int time) {
        if (time == 0) {
            for (Drone drone : drones) {
                drone.from = drone.to;
                drone.to = drone.pad;
                drone.display.setTeleportDuration(LANDING_TICKS);
                drone.display.setBlock(Material.LIGHT_BLUE_CONCRETE.createBlockData());
            }
        } else if (time == 1) {
            fly();
        } else if (time < LANDING_TICKS) {
            trail((double) time / LANDING_TICKS);
        }
        return time < LANDING_TICKS + 10;
    }
}
