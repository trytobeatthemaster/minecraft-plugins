package io.github.trytobeatthemaster.serverplugin.rennen;

import io.github.trytobeatthemaster.serverplugin.musik.MusicPlayer;
import io.github.trytobeatthemaster.serverplugin.schneeball.SnapshotStore;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/**
 * Rentierreiten: Geritten wird ein echtes Pferd mit Geweih, dadurch fühlen sich Lenken und
 * Springen wie gewohnt an. Tempo, Sprungkraft und Schwerkraft steuert das Spiel über Attribute.
 */
final class ReindeerRace extends Race<ReindeerRace.Rider> {

    private static final double GALLOP = 0.30;
    private static final double SPRINT = 0.42;
    private static final double JUMP = 0.95;
    private static final double GRAVITY = 0.08;
    private static final double STAR_GRAVITY = 0.02;
    private static final int SPRINT_TICKS = 3 * SECOND;
    private static final int STAR_TICKS = 9 * SECOND;
    private static final int MAX_CARROTS = 5;
    private static final int PICKUP_RESPAWN = 6 * SECOND;
    /** Jedes Geschenk zieht am Ende eine Sekunde ab. */
    private static final int GIFT_BONUS = SECOND;

    static final class Rider extends Racer {
        final int number;
        Horse deer;
        final List<Display> antlers = new ArrayList<>();
        int carrots = 1;
        int gifts;
        int sprintUntil;
        int starUntil;
        double safeProgress;

        Rider(Player player, String name, int number) {
            super(player, name);
            this.number = number;
        }

        @Override
        int bonusTicks() {
            return gifts * GIFT_BONUS;
        }
    }

    private static final class Pickup {
        final Location location;
        final ItemDisplay display;
        final boolean gift;
        int hiddenUntil;

        Pickup(Location location, ItemDisplay display, boolean gift) {
            this.location = location;
            this.display = display;
            this.gift = gift;
        }
    }

    private final List<Pickup> pickups = new ArrayList<>();

    ReindeerRace(Plugin plugin, RaceWorld world, SnapshotStore snapshots, MusicPlayer music, Records records) {
        super(plugin, world, snapshots, music, records, "Rentierreiten", "rentier", Tracks.REINDEER);
    }

    @Override
    String hint() {
        return "Leertaste halten und loslassen: springen. Rechtsklick: Karotte für Galopp";
    }

    // ---------------------------------------------------------------- Aufstellung

    @Override
    Rider createRacer(Player player, String name, int number) {
        return new Rider(player, name, number);
    }

    @Override
    double[] gridSpot(int number) {
        return new double[] {(number % 3 - 1) * 2.8, 3 + number / 3 * 4};
    }

    @Override
    void mount(Rider rider, double[] grid) {
        Location start = raceWorld.at(track.point(-grid[1], grid[0]), track.yaw(-grid[1]));
        rider.safeProgress = -grid[1];
        rider.deer = raceWorld.world().spawn(start, Horse.class, horse -> {
            horse.setPersistent(false);
            horse.setAdult();
            horse.setColor(rider.number % 2 == 0 ? Horse.Color.BROWN : Horse.Color.CREAMY);
            horse.setStyle(Horse.Style.WHITE_DOTS);
            horse.setTamed(true);
            horse.setOwner(rider.player);
            horse.getInventory().setSaddle(new ItemStack(Material.SADDLE));
            horse.setAware(false);
            attribute(horse, Attribute.STEP_HEIGHT, 1.0);
            // Bis zum Start stehen bleiben. Ohne KI ginge das auch, dann könnte aber niemand reiten.
            attribute(horse, Attribute.MOVEMENT_SPEED, 0);
            attribute(horse, Attribute.JUMP_STRENGTH, 0);
        });
        rider.deer.addPassenger(rider.player);
        for (int side : new int[] {-1, 1}) {
            BlockDisplay antler = raceWorld.world().spawn(start, BlockDisplay.class, created -> {
                created.setBlock(Material.DEAD_BUSH.createBlockData());
                // Vor und über dem Sattel, leicht nach außen gekippt
                created.setTransformation(new Transformation(
                    new Vector3f(side * 0.28f - 0.4f, 0.75f, 0.55f),
                    new AxisAngle4f((float) Math.toRadians(-18 * side), 0, 0, 1),
                    new Vector3f(0.8f, 0.9f, 0.8f), new AxisAngle4f()));
                created.setTeleportDuration(2);
                created.setPersistent(false);
            });
            rider.deer.addPassenger(antler);
            rider.antlers.add(antler);
        }
    }

    private static void attribute(Horse horse, Attribute attribute, double value) {
        var instance = horse.getAttribute(attribute);
        if (instance != null && instance.getBaseValue() != value) {
            instance.setBaseValue(value);
        }
    }

    @Override
    void removeMount(Rider rider) {
        rider.antlers.forEach(Entity::remove);
        rider.antlers.clear();
        if (rider.deer != null) {
            rider.deer.remove();
        }
    }

    @Override
    void placeProps() {
        pickups.clear();
        for (int hurdle : track.hurdles) {
            // Über der hohen Seite der Hecke wartet das Geschenk, dahinter in der Mitte eine Karotte
            pickup(hurdle + 0.5, 3.2, 4.2, true);
            pickup(hurdle + 14, -2.5, 0.9, false);
        }
        for (int i = 3; i < 14; i += 5) {
            pickup(track.canyonStart + i, (i % 2 == 0 ? 2 : -2), 3.5, true);
        }
        pickup(track.starGate - 10, 0, 0.9, false);
        pickup(track.canyonEnd + 12, 2.5, 0.9, false);
        for (Rider rider : racers) {
            showCarrots(rider);
        }
    }

    private void pickup(double s, double lateral, double height, boolean gift) {
        Location location = raceWorld.at(track.point(s, lateral), 0).add(0, height, 0);
        ItemDisplay display = raceWorld.world().spawn(location, ItemDisplay.class, created -> {
            created.setItemStack(new ItemStack(gift ? Material.RED_SHULKER_BOX : Material.GOLDEN_CARROT));
            created.setBrightness(new Display.Brightness(15, 15));
            created.setTeleportDuration(4);
            created.setGlowing(gift);
            created.setPersistent(false);
        });
        props.add(display);
        pickups.add(new Pickup(location, display, gift));
    }

    // ------------------------------------------------------------------ Reiten

    @Override
    void onGo(Rider rider) {
        attribute(rider.deer, Attribute.MOVEMENT_SPEED, GALLOP);
        attribute(rider.deer, Attribute.JUMP_STRENGTH, JUMP);
    }

    @Override
    void tickRacer(Rider rider) {
        Horse deer = rider.deer;
        if (!deer.isValid() || !deer.getPassengers().contains(rider.player)) {
            remount(rider);
            return;
        }
        Location location = deer.getLocation();
        double before = rider.progress;
        rider.moveTo(track, track.locate(location.getX(), location.getZ(), rider.spot.index()));
        for (Display antler : rider.antlers) {
            antler.setRotation(location.getYaw(), 0);
        }

        double ground = track.height(rider.spot.s());
        if (location.getY() < ground - 6 || Math.abs(rider.spot.lateral()) > track.halfWidth + Track.SHOULDER + 5) {
            putBack(rider);
            return;
        }
        if (crossed(before, rider.progress, track.starGate)) {
            starPower(rider);
        }
        // Zwischen Sternentor und Schluchtende nicht sichern, damit man das Tor nach einem Sturz wieder durchreitet
        double pastGate = track.delta(track.starGate - 6, rider.spot.s());
        boolean nearCanyon = pastGate >= 0 && pastGate < track.wrap(track.canyonEnd - track.starGate) + 9;
        if (!nearCanyon && Math.abs(location.getY() - ground) < 0.8
            && Math.abs(rider.spot.lateral()) < track.halfWidth - 1 && rider.progress > rider.safeProgress) {
            rider.safeProgress = rider.progress;
        }

        boolean star = tick < rider.starUntil;
        boolean sprint = tick < rider.sprintUntil;
        attribute(deer, Attribute.MOVEMENT_SPEED, sprint ? SPRINT : GALLOP);
        attribute(deer, Attribute.GRAVITY, star ? STAR_GRAVITY : GRAVITY);
        if (tick % 2 == 0 && (star || sprint)) {
            raceWorld.world().spawnParticle(star ? Particle.END_ROD : Particle.FLAME,
                location.getX(), location.getY() + 0.4, location.getZ(), 4, 0.4, 0.3, 0.4, 0.02);
        }
        if (tick % 8 == 0 && rider.backwards == 0) {
            raceWorld.world().playSound(location, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.35f, 1.7f);
        }
        if (!rider.isFinished()) {
            collect(rider, location);
        }
    }

    private boolean crossed(double before, double after, int at) {
        return at >= 0 && after > before
            && Math.floor((after - at) / track.length) > Math.floor((before - at) / track.length);
    }

    private void starPower(Rider rider) {
        rider.starUntil = tick + STAR_TICKS;
        title(rider.player, Component.text("Sternenstaub!", NamedTextColor.YELLOW, TextDecoration.BOLD),
            Component.text("Spring kräftig ab und flieg über die Schlucht", NamedTextColor.WHITE));
        rider.player.playSound(rider.player, Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.7f);
    }

    /** Nach einem Sturz zurück auf den letzten sicheren Punkt. */
    private void putBack(Rider rider) {
        double back = rider.safeProgress;
        Location target = raceWorld.at(track.point(back, 0), track.yaw(back)).add(0, 0.3, 0);
        raceWorld.world().spawnParticle(Particle.CLOUD, target, 30, 0.7, 0.5, 0.7, 0.05);
        rider.starUntil = 0;
        rider.placeAt(track, back);
        rider.deer.setVelocity(new Vector());
        rider.deer.setFallDistance(0);
        attribute(rider.deer, Attribute.GRAVITY, GRAVITY);
        rider.deer.teleport(target);
        rider.player.playSound(rider.player, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 1.4f);
        rider.player.sendActionBar(Component.text("Hoppla! Weiter geht's.", NamedTextColor.YELLOW));
    }

    /** Falls Reiter und Rentier getrennt wurden, etwa durch ein anderes Plugin. */
    private void remount(Rider rider) {
        removeMount(rider);
        rider.placeAt(track, rider.safeProgress);
        rider.player.teleport(raceWorld.at(track.point(rider.safeProgress, 0), track.yaw(rider.safeProgress)));
        double safe = rider.safeProgress;
        mount(rider, new double[] {0, -safe});
        onGo(rider);
    }

    // --------------------------------------------------------------- Einsammeln

    private void collect(Rider rider, Location location) {
        for (Pickup pickup : pickups) {
            double dy = pickup.location.getY() - location.getY();
            if (tick < pickup.hiddenUntil || dy < -1.2 || dy > 3
                || Math.hypot(pickup.location.getX() - location.getX(), pickup.location.getZ() - location.getZ()) > 1.9) {
                continue;
            }
            pickup.hiddenUntil = tick + PICKUP_RESPAWN;
            pickup.display.setViewRange(0);
            raceWorld.world().spawnParticle(Particle.FIREWORK, pickup.location, 12, 0.3, 0.3, 0.3, 0.08);
            rider.player.playSound(rider.player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, pickup.gift ? 1.8f : 1.2f);
            if (pickup.gift) {
                rider.gifts++;
            } else {
                rider.carrots = Math.min(MAX_CARROTS, rider.carrots + 1);
                showCarrots(rider);
            }
        }
    }

    @Override
    void tickProps() {
        for (Pickup pickup : pickups) {
            if (tick == pickup.hiddenUntil) {
                pickup.display.setViewRange(1);
            }
            if (tick % 4 == 0) {
                pickup.display.setRotation(tick * 5 % 360, 0);
            }
        }
    }

    @Override
    void onUse(Rider rider) {
        if (rider.carrots <= 0 || tick < rider.sprintUntil) {
            return;
        }
        rider.carrots--;
        rider.sprintUntil = tick + SPRINT_TICKS;
        showCarrots(rider);
        raceWorld.world().playSound(rider.deer.getLocation(), Sound.ENTITY_HORSE_EAT, 1f, 1.2f);
        raceWorld.world().playSound(rider.deer.getLocation(), Sound.ENTITY_HORSE_GALLOP, 1f, 1.2f);
    }

    private static void showCarrots(Rider rider) {
        ItemStack stack = rider.carrots > 0 ? new ItemStack(Material.GOLDEN_CARROT, rider.carrots) : null;
        for (int slot = 0; slot < 9; slot++) {
            rider.player.getInventory().setItem(slot, stack);
        }
    }

    // ----------------------------------------------------------------- Anzeige

    @Override
    Component status(Rider rider) {
        Component line = Component.text("Karotten " + "●".repeat(rider.carrots), NamedTextColor.GOLD)
            .append(Component.text("●".repeat(MAX_CARROTS - rider.carrots), NamedTextColor.DARK_GRAY))
            .append(Component.text("   Geschenke " + rider.gifts + " (-" + rider.gifts + " s)", NamedTextColor.RED));
        if (tick < rider.starUntil) {
            line = line.append(Component.text("   Sternenstaub " + (rider.starUntil - tick) / SECOND + " s", NamedTextColor.YELLOW));
        } else if (tick < rider.sprintUntil) {
            line = line.append(Component.text("   Galopp!", NamedTextColor.GREEN));
        }
        return line;
    }
}
