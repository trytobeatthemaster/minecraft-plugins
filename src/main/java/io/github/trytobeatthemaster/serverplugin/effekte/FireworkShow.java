package io.github.trytobeatthemaster.serverplugin.effekte;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Firework;
import org.bukkit.util.Vector;

/** Choreografierte Show aus echten Raketen und Schneebomben, die am Himmel Figuren zeichnen. */
final class FireworkShow extends Effect {

    /** Markiert die Raketen der Show, sie dürfen niemanden verletzen. */
    static final String TAG = "effekt_feuerwerk";

    private static final double FORWARD = 38;
    private static final int LAST_BURST_TICKS = 70;
    /** So weit fliegt ein gebremstes Partikel insgesamt, wenn es mit Tempo 1 startet. */
    private static final double GLIDE = 10;

    private enum Burst { KUGEL, FLOCKE, HERZ, STERN, SATURN, WEIDE, GESTOEBER }

    private static final Color[][] PALETTES = {
        {Color.WHITE, Color.AQUA}, {Color.fromRGB(120, 200, 255), Color.BLUE}, {Color.RED, Color.WHITE},
        {Color.YELLOW, Color.ORANGE}, {Color.LIME, Color.RED}, {Color.FUCHSIA, Color.PURPLE}};

    /** Eine Schneebombe: steigt mit Schweif auf und platzt dann. */
    private static final class Shell {
        final Location from;
        final Location to;
        final Burst burst;
        final double size;
        int age;

        Shell(Location from, Location to, Burst burst, double size) {
            this.from = from;
            this.to = to;
            this.burst = burst;
            this.size = size;
        }
    }

    private static final int RISE_TICKS = 26;
    private static final int GROW_TICKS = 10;

    private final Map<Integer, List<Runnable>> cues = new HashMap<>();
    private final List<Shell> shells = new ArrayList<>();
    private int lastCue;

    FireworkShow(Stage stage) {
        super(stage);
        compose();
    }

    private void compose() {
        // Auftakt: Fächer von außen nach innen
        for (int i = 0; i < 5; i++) {
            double right = 24 - i * 6;
            rocket(i * 8, -right, 28, -right * 0.006);
            if (right > 0) {
                rocket(i * 8, right, 28, right * 0.006);
            }
        }
        shell(45, 0, 30, Burst.FLOCKE, 12);
        // Lauflicht über die ganze Breite und zurück
        for (int i = 0; i < 9; i++) {
            fountain(85 + i * 4, -24 + i * 6);
            fountain(130 + i * 4, 24 - i * 6);
        }
        shell(110, -15, 26, Burst.KUGEL, 9);
        shell(120, 15, 26, Burst.KUGEL, 9);
        shell(150, 0, 30, Burst.SATURN, 11);
        // Figuren, dazwischen Farbe
        for (int i = 0; i < 6; i++) {
            rocket(180 + i * 10, i % 2 == 0 ? -20 + i * 2 : 20 - i * 2, 30 + i % 3 * 4, 0);
        }
        shell(200, -13, 28, Burst.STERN, 9);
        shell(225, 13, 28, Burst.STERN, 9);
        shell(260, 0, 30, Burst.HERZ, 11);
        shell(300, -14, 32, Burst.WEIDE, 10);
        shell(312, 14, 32, Burst.WEIDE, 10);
        // Überkreuz geschossene Paare
        for (int i = 0; i < 6; i++) {
            rocket(345 + i * 9, -12, 26 + i, 0.12);
            rocket(345 + i * 9, 12, 26 + i, -0.12);
        }
        shell(400, -18, 30, Burst.FLOCKE, 8);
        shell(410, 18, 30, Burst.FLOCKE, 8);
        shell(420, 0, 36, Burst.FLOCKE, 10);
        // Großes Finale
        for (int i = 0; i < 40; i++) {
            rocket(470 + i * 3, ThreadLocalRandom.current().nextDouble(-26, 26), 24 + i % 5 * 4,
                ThreadLocalRandom.current().nextDouble(-0.05, 0.05));
        }
        for (int i = 0; i < 9; i++) {
            fountain(470, -24 + i * 6);
            fountain(530, -24 + i * 6);
        }
        shell(500, -16, 34, Burst.KUGEL, 11);
        shell(515, 16, 34, Burst.KUGEL, 11);
        shell(540, 0, 38, Burst.WEIDE, 14);
        shell(575, 0, 34, Burst.GESTOEBER, 26);
    }

    private void cue(int tick, Runnable action) {
        cues.computeIfAbsent(tick, key -> new ArrayList<>()).add(action);
        lastCue = Math.max(lastCue, tick);
    }

    private void rocket(int tick, double right, int fuse, double drift) {
        cue(tick, () -> launchRocket(stage.ground(right, FORWARD), stage.direction(drift, 0.1, 0), fuse));
    }

    private void shell(int tick, double right, double height, Burst burst, double size) {
        cue(tick, () -> {
            Location from = stage.ground(right, FORWARD);
            shells.add(new Shell(from, stage.at(right, height, FORWARD), burst, size));
            sound(from, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 4, 0.6);
        });
    }

    /** Funkelnde Schneefontäne am Boden, gut eine Sekunde lang. */
    private void fountain(int tick, double right) {
        for (int i = 0; i < 24; i++) {
            int step = i;
            cue(tick + i, () -> {
                Location at = stage.ground(right, FORWARD);
                for (int n = 0; n < 4; n++) {
                    fling(n == 0 ? Particle.END_ROD : Particle.FIREWORK, at, spread(0.05).setY(0.6 + step * 0.02));
                }
            });
        }
    }

    static void launchRocket(Location from, Vector velocity, int fuse) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Color[] palette = PALETTES[random.nextInt(PALETTES.length)];
        FireworkEffect.Type type = switch (random.nextInt(6)) {
            case 0 -> FireworkEffect.Type.STAR;
            case 1 -> FireworkEffect.Type.BURST;
            default -> FireworkEffect.Type.BALL_LARGE;
        };
        from.getWorld().spawn(from, Firework.class, rocket -> {
            var meta = rocket.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().with(type).withColor(palette[0], palette[1])
                .withFade(Color.WHITE).trail(random.nextBoolean()).flicker(random.nextBoolean()).build());
            rocket.setFireworkMeta(meta);
            rocket.setTicksToDetonate(fuse);
            rocket.setVelocity(velocity);
            rocket.addScoreboardTag(TAG);
            rocket.setPersistent(false);
        });
    }

    @Override
    protected boolean tick(int tick) {
        cues.getOrDefault(tick, List.of()).forEach(Runnable::run);
        shells.removeIf(shell -> !advance(shell));
        return tick < lastCue + LAST_BURST_TICKS;
    }

    private boolean advance(Shell shell) {
        shell.age++;
        if (shell.age < RISE_TICKS) {
            double progress = 1 - Math.pow(1 - (double) shell.age / RISE_TICKS, 2); // wird nach oben langsamer
            Location now = shell.from.clone().add(shell.to.clone().subtract(shell.from).multiply(progress));
            puff(Particle.FIREWORK, now, 3, 0.1, 0.02);
            puff(Particle.SNOWFLAKE, now, 4, 0.15, 0.02);
            return true;
        }
        int time = shell.age - RISE_TICKS;
        if (time == 0) {
            puff(Particle.FLASH, shell.to);
            sound(shell.to, shell.size > 10 ? Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST
                : Sound.ENTITY_FIREWORK_ROCKET_BLAST, 5, 0.8);
            sound(shell.to, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 4, 1.2);
        }
        return explode(shell, time);
    }

    private static void puff(Particle flash, Location at) {
        colored(flash, at, 1, 0, Color.WHITE);
    }

    /** Liefert false, sobald diese Bombe nichts mehr zu zeichnen hat. */
    private boolean explode(Shell shell, int time) {
        switch (shell.burst) {
            case KUGEL -> sphere(shell.to, Particle.END_ROD, 150, shell.size);
            case FLOCKE -> outline(shell, Shapes.FLAKE);
            case STERN -> outline(shell, Shapes.STAR);
            case HERZ -> {
                return grow(shell, time);
            }
            case SATURN -> {
                sphere(shell.to, Particle.END_ROD, 90, shell.size * 0.5);
                for (Shapes.Point point : Shapes.RING) {
                    fling(Particle.FIREWORK, shell.to, stage.direction(point.x(), point.y() * 0.35, point.y())
                        .multiply(shell.size / GLIDE));
                }
            }
            case WEIDE -> {
                return willow(shell, time);
            }
            case GESTOEBER -> {
                // Zum Schluss rieselt noch zwei Sekunden Schnee
                for (int i = 0; i < 8; i++) {
                    Location at = shell.to.clone().add(spread(shell.size)).subtract(0, 6, 0);
                    puff(Particle.SNOWFLAKE, at, 8, 1.5, 0.02);
                    puff(Particle.END_ROD, at, 1, 1.5, 0.02);
                }
                return time < 45;
            }
        }
        return false;
    }

    /** Alle Partikel starten in der Mitte, das Tempo entspricht dem Umriss. So wächst die Figur. */
    private void outline(Shell shell, List<Shapes.Point> points) {
        for (Shapes.Point point : points) {
            for (double depth : new double[] {-0.02, 0.02}) {
                fling(Particle.END_ROD, shell.to,
                    stage.direction(point.x(), point.y(), depth).multiply(shell.size / GLIDE));
            }
        }
    }

    /** Kugel aus Funken, die von der Mitte aus bis zum Radius size wächst. */
    static void sphere(Location center, Particle particle, int count, double size) {
        for (int i = 0; i < count; i++) {
            double y = 1 - 2 * (i + 0.5) / count;
            double radius = Math.sqrt(1 - y * y);
            double angle = i * Math.PI * (3 - Math.sqrt(5));
            fling(particle, center, new Vector(Math.cos(angle) * radius, y, Math.sin(angle) * radius)
                .multiply(size / GLIDE));
        }
    }

    /** Farbiger Staub fliegt nicht von selbst, deshalb wird das Herz jeden Tick größer gezeichnet. */
    private boolean grow(Shell shell, int time) {
        double scale = shell.size * Math.sqrt(Math.min(1, (time + 1.0) / GROW_TICKS));
        for (Shapes.Point point : Shapes.HEART) {
            Location at = shell.to.clone().add(stage.direction(point.x() * scale, point.y() * scale, 0));
            colored(Particle.DUST, at, 1, 0.1, new Particle.DustOptions(time % 2 == 0 ? Color.RED : Color.fromRGB(255, 90, 130), 3));
        }
        return time < GROW_TICKS + 15;
    }

    /** Lange Äste, die nach außen fliegen und dann wie eine Trauerweide herunterhängen. */
    private boolean willow(Shell shell, int time) {
        int branches = 16;
        for (int i = 0; i < branches; i++) {
            double angle = i * 2 * Math.PI / branches;
            double reach = shell.size * (i % 2 == 0 ? 1 : 0.6) * (1 - Math.pow(0.93, time));
            Location at = shell.to.clone().add(Math.cos(angle) * reach, 3 * Math.sin(Math.min(time, 12) / 12.0 * Math.PI)
                - 0.012 * time * time, Math.sin(angle) * reach);
            puff(Particle.END_ROD, at, 1, 0.05, 0);
            puff(Particle.SNOWFLAKE, at, 2, 0.1, 0.01);
        }
        return time < 34;
    }

    private static Vector spread(double size) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return new Vector(random.nextDouble(-size, size), random.nextDouble(-size, size) / 3,
            random.nextDouble(-size, size));
    }
}
