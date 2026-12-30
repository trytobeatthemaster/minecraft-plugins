package io.github.trytobeatthemaster.serverplugin.rennen;

import io.github.trytobeatthemaster.serverplugin.musik.MusicPlayer;
import io.github.trytobeatthemaster.serverplugin.schneeball.SnapshotStore;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

/** Schlittenrennen mit Driften, Schanzen, Geschenken und Computergegnern. */
final class SledRace extends Race<SledRace.Sled> {

    private static final int FIELD = 6;
    private static final double SEAT = 0.55;
    private static final int BOX_RESPAWN = 4 * SECOND;
    private static final int MAX_TRAPS = 30;

    private static final Material[] COLORS = {
        Material.RED_CONCRETE, Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.YELLOW_CONCRETE,
        Material.PURPLE_CONCRETE, Material.ORANGE_CONCRETE, Material.PINK_CONCRETE, Material.CYAN_CONCRETE};

    private record Bot(String name, EntityType type) {
    }

    private static final List<Bot> BOTS = List.of(
        new Bot("Frosti", EntityType.SNOW_GOLEM), new Bot("Wichtel Willi", EntityType.VILLAGER),
        new Bot("Rotpfote", EntityType.FOX), new Bot("Eisbär Emil", EntityType.POLAR_BEAR),
        new Bot("Ziege Zilli", EntityType.GOAT), new Bot("Bruder Knut", EntityType.WANDERING_TRADER));

    static final class Sled extends Racer {
        final int number;
        SledPhysics physics;
        BlockDisplay seat;
        final List<Entity> parts = new ArrayList<>();
        SledItem item;
        int uses;
        int useAt;
        boolean shield;
        int safeUntil;
        int slipstream;
        /** Wann vor dem Start Gas gegeben wurde, für den Raketenstart. */
        int throttleSince = -1;
        double lane;
        double skill;

        Sled(Player player, String name, int number) {
            super(player, name);
            this.number = number;
            this.lane = ThreadLocalRandom.current().nextDouble(-0.8, 0.8);
            this.skill = ThreadLocalRandom.current().nextDouble(0.93, 0.99);
        }
    }

    private static final class Box {
        final Track.Spot spot;
        final ItemDisplay display;
        int hiddenUntil;

        Box(Track.Spot spot, ItemDisplay display) {
            this.spot = spot;
            this.display = display;
        }
    }

    /** Rollender Schneeball oder Wichtel. target ist nur beim Wichtel gesetzt. */
    private static final class Shot {
        final Sled owner;
        final Sled target;
        final Display display;
        double s;
        double lateral;
        int life;

        Shot(Sled owner, Sled target, Display display, int life) {
            this.owner = owner;
            this.target = target;
            this.display = display;
            this.s = owner.spot.s() + 2;
            this.lateral = owner.spot.lateral();
            this.life = life;
        }
    }

    private record Trap(Track.Spot spot, BlockDisplay display, Sled owner, int armedAt, int endsAt) {
    }

    private SeatMover mover;
    private boolean moverChecked;
    private final List<Box> boxes = new ArrayList<>();
    private final List<Shot> shots = new ArrayList<>();
    private final List<Trap> traps = new ArrayList<>();

    SledRace(Plugin plugin, RaceWorld world, SnapshotStore snapshots, MusicPlayer music, Records records) {
        super(plugin, world, snapshots, music, records, "Schlittenrennen", "schlitten", Tracks.SLED);
    }

    @Override
    String hint() {
        return "Mit dem Blick lenken, W Gas, S Bremse, Leertaste Drift, Rechtsklick Geschenk";
    }

    // ---------------------------------------------------------------- Aufstellung

    @Override
    Sled createRacer(Player player, String name, int number) {
        return new Sled(player, name, number);
    }

    @Override
    double[] gridSpot(int number) {
        return new double[] {(number % 3 - 1) * 3.0, 3 + number / 3 * 4 + number % 3};
    }

    @Override
    void addComputers() {
        for (int i = 0; racers.size() < FIELD && i < BOTS.size(); i++) {
            line(createRacer(null, BOTS.get(i).name(), racers.size()), racers.size());
        }
    }

    @Override
    void mount(Sled sled, double[] grid) {
        sled.physics = new SledPhysics(track, -grid[1], grid[0]);
        sled.spot = sled.physics.spot;
        Material color = COLORS[sled.number % COLORS.length];
        sled.seat = part(sled, color, 0, -0.2, 0, 1.1, 0.3, 2.0);
        prepareMover(sled.seat);
        for (double side : new double[] {-0.45, 0.45}) {
            attach(sled, part(sled, Material.SPRUCE_PLANKS, side, -0.47, 0.1, 0.12, 0.12, 2.5));
            attach(sled, part(sled, Material.SPRUCE_PLANKS, side, -0.27, 1.35, 0.12, 0.5, 0.12));
        }
        attach(sled, part(sled, Material.GOLD_BLOCK, 0, -0.04, 0, 1.16, 0.06, 2.06));
        attach(sled, part(sled, color, 0, 0.12, 0.95, 1.1, 0.4, 0.14));
        attach(sled, part(sled, color, 0, 0.3, -0.95, 1.1, 0.75, 0.14));
        attach(sled, part(sled, Material.WHITE_WOOL, 0, 0.2, -1.3, 0.8, 0.6, 0.5));
        attach(sled, part(sled, Material.SEA_LANTERN, 0, 0.12, 1.08, 0.22, 0.22, 0.12));
        sled.seat.addPassenger(sled.isHuman() ? sled.player : driver(sled));
        show(sled);
    }

    private BlockDisplay part(Sled sled, Material material, double x, double y, double z,
                              double width, double height, double depth) {
        BlockDisplay display = raceWorld.world().spawn(place(sled), BlockDisplay.class, created -> {
            created.setBlock(material.createBlockData());
            created.setTransformation(new Transformation(
                new Vector3f((float) (x - width / 2), (float) (y - height / 2), (float) (z - depth / 2)),
                new AxisAngle4f(), new Vector3f((float) width, (float) height, (float) depth), new AxisAngle4f()));
            created.setTeleportDuration(2);
            created.setPersistent(false);
        });
        sled.parts.add(display);
        return display;
    }

    private void prepareMover(Entity seat) {
        if (moverChecked) {
            return;
        }
        moverChecked = true;
        try {
            mover = new SeatMover(seat);
        } catch (ReflectiveOperationException e) {
            plugin.getLogger().log(Level.WARNING, "Schlitten fahren auf dieser Serverversion nur ruckelig", e);
        }
    }

    private static void attach(Sled sled, Entity part) {
        sled.seat.addPassenger(part);
    }

    private Entity driver(Sled sled) {
        EntityType type = BOTS.stream().filter(bot -> bot.name().equals(sled.name)).findFirst().orElseThrow().type();
        Entity driver = raceWorld.world().spawn(place(sled), type.getEntityClass(), created -> {
            created.setPersistent(false);
            created.setSilent(true);
            created.customName(Component.text(sled.name, NamedTextColor.GRAY));
            created.setCustomNameVisible(true);
            if (created instanceof LivingEntity living) {
                living.setAI(false);
            }
            if (created instanceof Ageable animal && type != EntityType.VILLAGER && type != EntityType.WANDERING_TRADER) {
                animal.setBaby();
            }
        });
        sled.parts.add(driver);
        return driver;
    }

    private Location place(Sled sled) {
        SledPhysics physics = sled.physics;
        double yaw = physics.heading + physics.spin * 30;
        return new Location(raceWorld.world(), physics.x, physics.y + SEAT, physics.z, (float) Track.degrees(yaw),
            (float) Math.clamp(-Math.toDegrees(Math.atan2(physics.rise(), 1)), -25, 25));
    }

    /** Bringt Schlitten und alles darauf an die berechnete Stelle. */
    private void show(Sled sled) {
        Location location = place(sled);
        if (mover != null) {
            mover.move(sled.seat, location);
        } else {
            sled.seat.teleport(location);
        }
        for (Entity part : sled.parts) {
            if (part != sled.seat) {
                part.setRotation(location.getYaw(), part instanceof Display ? location.getPitch() : 0);
            }
        }
    }

    @Override
    void removeMount(Sled sled) {
        sled.parts.forEach(Entity::remove);
        sled.parts.clear();
    }

    // ------------------------------------------------------------------ Fahren

    @Override
    void tickCountdown(Sled sled, int remaining) {
        if (sled.isHuman()) {
            boolean gas = sled.player.getCurrentInput().isForward();
            sled.throttleSince = !gas ? -1 : sled.throttleSince < 0 ? tick : sled.throttleSince;
        }
    }

    /** Raketenstart: Wer kurz vor "LOS" Gas gibt, schießt davon. Zu früh drehen die Kufen durch. */
    @Override
    void onGo(Sled sled) {
        int held = sled.isHuman() ? sled.throttleSince < 0 ? 0 : tick - sled.throttleSince
            : ThreadLocalRandom.current().nextInt(60);
        if (held > 0 && held <= 22) {
            sled.physics.boost = 26;
            if (sled.isHuman()) {
                title(sled.player, Component.text("Raketenstart!", NamedTextColor.GOLD), Component.empty());
                sled.player.playSound(sled.player, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 1f);
            }
        } else if (held > 2 * SECOND) {
            sled.physics.slowed = 25;
        }
    }

    @Override
    void tickRacer(Sled sled) {
        SledPhysics physics = sled.physics;
        boolean auto = !sled.isHuman() || sled.isFinished();
        SledPhysics.Controls controls;
        if (auto) {
            sled.lane = Math.clamp(sled.lane + ThreadLocalRandom.current().nextDouble(-0.03, 0.03), -1, 1);
            physics.tuning = sled.isHuman() ? 0.8 : sled.skill + catchUp(sled);
            controls = Autopilot.drive(track, physics, sled.lane);
        } else {
            controls = read(sled.player);
        }
        physics.step(controls);
        sled.moveTo(track, physics.spot);
        effects(sled);
        show(sled);

        if (!sled.isFinished()) {
            touchTrack(sled);
            if (!sled.isHuman() && sled.item != null && tick >= sled.useAt) {
                onUse(sled);
            }
        }
        if (physics.star > 0 && tick % 2 == 0) {
            raceWorld.world().spawnParticle(Particle.END_ROD, physics.x, physics.y + 0.8, physics.z, 3, 0.6, 0.5, 0.6, 0.02);
        }
    }

    private static SledPhysics.Controls read(Player player) {
        Input input = player.getCurrentInput();
        // A und D lenken zusätzlich zum Blick
        int side = (input.isRight() ? 25 : 0) - (input.isLeft() ? 25 : 0);
        int gas = input.isForward() ? 1 : input.isBackward() ? -1 : 0;
        return new SledPhysics.Controls(player.getLocation().getYaw() + side, gas, input.isJump());
    }

    /** Computergegner bleiben in Reichweite des besten Spielers, damit es spannend bleibt. */
    private double catchUp(Sled bot) {
        double best = racers.stream().filter(Racer::isHuman).mapToDouble(sled -> sled.progress).max().orElse(bot.progress);
        return Math.clamp((best - bot.progress) / 60 * 0.07, -0.09, 0.07);
    }

    private void touchTrack(Sled sled) {
        SledPhysics physics = sled.physics;
        if (!physics.airborne && Math.abs(sled.spot.lateral()) <= 2.8) {
            for (int pad : track.boostPads) {
                double past = track.delta(pad, sled.spot.s());
                if (past >= 0 && past < 5 && physics.boost < 20) {
                    physics.boost = 24;
                    sound(sled, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.8f, 1.4f);
                }
            }
        }
        for (Box box : boxes) {
            if (tick >= box.hiddenUntil && near(sled, box.spot.s(), box.spot.lateral(), 1.4)
                && physics.y - track.height(box.spot.s()) < 2.5) {
                box.hiddenUntil = tick + BOX_RESPAWN;
                box.display.setViewRange(0);
                raceWorld.world().spawnParticle(Particle.FIREWORK, box.display.getLocation(), 12, 0.3, 0.3, 0.3, 0.08);
                if (sled.item == null) {
                    receive(sled);
                }
            }
        }
        for (Trap trap : List.copyOf(traps)) {
            if (!physics.airborne && near(sled, trap.spot.s(), trap.spot.lateral(), 1.4)
                && (sled != trap.owner || tick >= trap.armedAt)) {
                trap.display.remove();
                traps.remove(trap);
                hit(sled, trap.owner, "rutscht auf dem Glatteis von");
            }
        }
    }

    private boolean near(Sled sled, double s, double lateral, double reach) {
        return Math.abs(track.delta(s, sled.spot.s())) < reach && Math.abs(lateral - sled.spot.lateral()) < reach;
    }

    @Override
    void afterRacers() {
        for (int i = 0; i < racers.size(); i++) {
            for (int j = i + 1; j < racers.size(); j++) {
                collide(racers.get(i), racers.get(j));
            }
        }
        racers.forEach(this::draft);
        List.copyOf(shots).forEach(this::roll);
    }

    private void collide(Sled a, Sled b) {
        SledPhysics one = a.physics;
        SledPhysics two = b.physics;
        double dx = two.x - one.x;
        double dz = two.z - one.z;
        double distance = Math.hypot(dx, dz);
        if (distance > 1.6 || distance < 1e-6 || Math.abs(one.y - two.y) > 1.5) {
            return;
        }
        double push = (1.6 - distance) * 0.2 + 0.05;
        one.pushX -= dx / distance * push;
        one.pushZ -= dz / distance * push;
        two.pushX += dx / distance * push;
        two.pushZ += dz / distance * push;
        if (one.star > 0 && two.star == 0) {
            hit(b, a, "wird gerammt von");
        } else if (two.star > 0 && one.star == 0) {
            hit(a, b, "wird gerammt von");
        } else if (tick % 6 == 0) {
            sound(a, Sound.BLOCK_WOOD_HIT, 0.7f, 1f);
        }
    }

    /** Windschatten: Wer dicht hinter einem anderen fährt, bekommt nach kurzer Zeit Schub. */
    private void draft(Sled sled) {
        boolean behind = racers.stream().anyMatch(other -> {
            double gap = track.delta(sled.spot.s(), other.spot.s());
            return other != sled && gap > 1.5 && gap < 9 && Math.abs(other.spot.lateral() - sled.spot.lateral()) < 1.4;
        });
        sled.slipstream = behind && sled.physics.speed > 0.8 ? sled.slipstream + 1 : 0;
        if (sled.slipstream > 32) {
            sled.slipstream = 0;
            sled.physics.boost = Math.max(sled.physics.boost, 14);
            sound(sled, Sound.ITEM_TRIDENT_RIPTIDE_1, 0.5f, 1.5f);
        }
    }

    private void effects(Sled sled) {
        SledPhysics physics = sled.physics;
        double angle = Math.toRadians(physics.heading);
        double backX = physics.x + Math.sin(angle) * 1.3;
        double backZ = physics.z - Math.cos(angle) * 1.3;
        var world = raceWorld.world();
        if (physics.boost > 0) {
            world.spawnParticle(Particle.FLAME, backX, physics.y + 0.3, backZ, 3, 0.25, 0.1, 0.25, 0.02);
        }
        if (physics.drifting) {
            Color color = switch (physics.driftLevel()) {
                case 0 -> Color.WHITE;
                case 1 -> Color.AQUA;
                case 2 -> Color.ORANGE;
                default -> Color.FUCHSIA;
            };
            world.spawnParticle(Particle.DUST, backX, physics.y + 0.15, backZ, 5, 0.4, 0.05, 0.4,
                new Particle.DustOptions(color, 1.3f));
            if (tick % 5 == 0) {
                sound(sled, Sound.BLOCK_POWDER_SNOW_STEP, 0.6f, 0.8f + physics.driftLevel() * 0.3f);
            }
        } else if (!physics.airborne && physics.speed > 0.4 && tick % 3 == 0) {
            world.spawnParticle(physics.isOffRoad() ? Particle.CLOUD : Particle.SNOWFLAKE,
                backX, physics.y + 0.1, backZ, 2, 0.3, 0.05, 0.3, 0.02);
        }
        if (physics.releasedLevel > 0) {
            sound(sled, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.7f, 0.9f + physics.releasedLevel * 0.25f);
        }
        if (physics.landed) {
            world.spawnParticle(Particle.CLOUD, physics.x, physics.y + 0.1, physics.z, 15, 0.7, 0.1, 0.7, 0.06);
            sound(sled, Sound.BLOCK_SNOW_BREAK, 1f, 0.6f);
        }
        if (physics.bumped) {
            sound(sled, Sound.BLOCK_WOOD_BREAK, 0.8f, 0.8f);
        }
        if (tick % 8 == 0 && physics.speed > 0.3) {
            world.playSound(sled.seat.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.35f, 1.7f);
        }
        if (sled.shield && tick % 6 == 0) {
            world.spawnParticle(Particle.GLOW, physics.x, physics.y + 1, physics.z, 4, 0.6, 0.6, 0.6, 0);
        }
    }

    private void sound(Sled sled, Sound sound, float volume, float pitch) {
        raceWorld.world().playSound(sled.seat.getLocation(), sound, volume, pitch);
    }

    // --------------------------------------------------------------- Geschenke

    @Override
    void placeProps() {
        boxes.clear();
        shots.clear();
        traps.clear();
        for (int row : track.itemRows) {
            for (int column = 0; column < 4; column++) {
                double lateral = (column - 1.5) * 2.4;
                Material wrapping = column % 2 == 0 ? Material.RED_SHULKER_BOX : Material.LIME_SHULKER_BOX;
                Location location = raceWorld.at(track.point(row, lateral), 0).add(0, 1, 0);
                ItemDisplay display = raceWorld.world().spawn(location, ItemDisplay.class, created -> {
                    created.setItemStack(new ItemStack(wrapping));
                    created.setBrightness(new Display.Brightness(15, 15));
                    created.setTeleportDuration(4);
                    created.setPersistent(false);
                });
                props.add(display);
                boxes.add(new Box(track.locate(location.getX(), location.getZ(), row), display));
            }
        }
    }

    @Override
    void tickProps() {
        for (Box box : boxes) {
            if (tick == box.hiddenUntil) {
                box.display.setViewRange(1);
            }
            if (tick % 4 == 0) {
                box.display.setRotation(tick * 5 % 360, 0);
            }
        }
        traps.removeIf(trap -> {
            if (tick >= trap.endsAt) {
                trap.display.remove();
            }
            return tick >= trap.endsAt;
        });
        props.removeIf(prop -> !prop.isValid());
    }

    private void receive(Sled sled) {
        SledItem item = SledItem.draw((sled.place - 1) / Math.max(1.0, racers.size() - 1));
        sled.item = item;
        sled.uses = item == SledItem.KANNE ? 3 : 1;
        sled.useAt = tick + ThreadLocalRandom.current().nextInt(30, 110);
        if (sled.isHuman()) {
            showItem(sled);
            title(sled.player, Component.empty(), Component.text(item.title, item.color, TextDecoration.BOLD)
                .append(Component.text("  " + item.description, NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false)));
            sled.player.playSound(sled.player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.5f);
        }
    }

    private static void showItem(Sled sled) {
        ItemStack stack = sled.item == null ? null : new ItemStack(sled.item.icon, sled.uses);
        if (stack != null) {
            stack.editMeta(meta -> {
                meta.setMaxStackSize(3);
                meta.displayName(Component.text(sled.item.title, sled.item.color));
            });
        }
        // In jeden Platz der Schnellleiste, damit der gewählte Platz egal ist
        for (int slot = 0; slot < 9; slot++) {
            sled.player.getInventory().setItem(slot, stack);
        }
    }

    @Override
    void onUse(Sled sled) {
        SledItem item = sled.item;
        if (item == null || sled.physics.spin > 0 || tick < sled.useAt && !sled.isHuman()) {
            return;
        }
        if (--sled.uses <= 0) {
            sled.item = null;
        }
        sled.useAt = tick + 25;
        if (sled.isHuman()) {
            showItem(sled);
        }
        switch (item) {
            case TURBO, KANNE -> {
                sled.physics.boost = Math.max(sled.physics.boost, 34);
                sound(sled, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 1.2f);
            }
            case SCHNEEBALL -> shoot(sled, null, Material.SNOW_BLOCK, 60);
            case WICHTEL -> shoot(sled, ahead(sled), Material.GREEN_GLAZED_TERRACOTTA, 160);
            case GLATTEIS -> dropTrap(sled);
            case STERN -> {
                sled.physics.star = 6 * SECOND;
                sound(sled, Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.6f);
            }
            case STURM -> storm(sled);
            case SCHUTZENGEL -> {
                sled.shield = true;
                sound(sled, Sound.ITEM_TOTEM_USE, 0.3f, 1.7f);
            }
        }
    }

    private Sled ahead(Sled sled) {
        return racers.stream().filter(other -> other.place < sled.place && !other.isFinished())
            .max(java.util.Comparator.comparingInt(other -> other.place)).orElse(null);
    }

    private void shoot(Sled owner, Sled target, Material material, int life) {
        BlockDisplay display = raceWorld.world().spawn(place(owner), BlockDisplay.class, created -> {
            created.setBlock(material.createBlockData());
            created.setTransformation(new Transformation(new Vector3f(-0.45f, 0, -0.45f), new AxisAngle4f(),
                new Vector3f(0.9f, 0.9f, 0.9f), new AxisAngle4f()));
            created.setTeleportDuration(2);
            created.setPersistent(false);
        });
        props.add(display);
        shots.add(new Shot(owner, target, display, life));
        sound(owner, Sound.ENTITY_SNOWBALL_THROW, 1f, 0.6f);
    }

    private void roll(Shot shot) {
        shot.s += 2.0;
        if (shot.target != null) {
            shot.lateral += Math.clamp(shot.target.spot.lateral() - shot.lateral, -0.3, 0.3);
        }
        Track.Point point = track.point(shot.s, shot.lateral);
        shot.display.teleport(raceWorld.at(point, tick * 30 % 360));
        raceWorld.world().spawnParticle(shot.target == null ? Particle.ITEM_SNOWBALL : Particle.HAPPY_VILLAGER,
            point.x(), point.y() + 0.5, point.z(), 3, 0.3, 0.3, 0.3, 0);
        for (Sled sled : List.copyOf(racers)) {
            if (sled != shot.owner && near(sled, shot.s, shot.lateral, 1.8)
                && sled.physics.y - point.y() < 1.6) {
                hit(sled, shot.owner, shot.target == null ? "wurde überrollt vom Schneeball von" : "hat Ärger mit dem Wichtel von");
                shot.life = 0;
                break;
            }
        }
        if (--shot.life <= 0) {
            shot.display.remove();
            shots.remove(shot);
        }
    }

    private void dropTrap(Sled sled) {
        Track.Point point = track.point(sled.spot.s() - 2.5, sled.spot.lateral());
        BlockDisplay display = raceWorld.world().spawn(raceWorld.at(point, 0), BlockDisplay.class, created -> {
            created.setBlock(Material.BLUE_STAINED_GLASS.createBlockData());
            created.setTransformation(new Transformation(new Vector3f(-1f, 0.02f, -1f), new AxisAngle4f(),
                new Vector3f(2f, 0.12f, 2f), new AxisAngle4f()));
            created.setPersistent(false);
        });
        props.add(display);
        if (traps.size() >= MAX_TRAPS) {
            traps.removeFirst().display.remove();
        }
        traps.add(new Trap(track.locate(point.x(), point.z(), sled.spot.index()), display, sled,
            tick + 2 * SECOND, tick + 45 * SECOND));
        sound(sled, Sound.BLOCK_GLASS_PLACE, 1f, 0.7f);
    }

    private void storm(Sled sled) {
        tell(sled.name + " entfesselt einen Schneesturm!");
        for (Sled other : racers) {
            if (other.place >= sled.place || other.physics.star > 0 || other.isFinished()) {
                continue;
            }
            other.physics.slowed = 3 * SECOND;
            other.physics.boost = 0;
            raceWorld.world().spawnParticle(Particle.CLOUD, other.seat.getLocation(), 40, 1.5, 1, 1.5, 0.05);
            if (other.isHuman()) {
                other.player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 2 * SECOND, 0, false, false));
                other.player.playSound(other.player, Sound.ENTITY_PLAYER_HURT_FREEZE, 1f, 0.8f);
            }
        }
    }

    private void hit(Sled victim, Sled attacker, String what) {
        if (victim.physics.star > 0 || tick < victim.safeUntil || victim.isFinished()) {
            return;
        }
        victim.safeUntil = tick + 3 * SECOND;
        if (victim.shield) {
            victim.shield = false;
            sound(victim, Sound.ITEM_SHIELD_BLOCK, 1f, 1.4f);
            return;
        }
        victim.physics.spinOut();
        sound(victim, Sound.BLOCK_GLASS_BREAK, 1f, 0.8f);
        if (victim.isHuman() || attacker.isHuman()) {
            tell(victim == attacker ? victim.name + " rutscht auf dem eigenen Glatteis aus"
                : victim.name + " " + what + " " + attacker.name);
        }
    }

    // ----------------------------------------------------------------- Anzeige

    @Override
    Component status(Sled sled) {
        SledPhysics physics = sled.physics;
        int bars = (int) Math.clamp(Math.round(physics.speed / SledPhysics.BOOST_SPEED * 15), 0, 15);
        Component line = Component.text("▮".repeat(bars), physics.boost > 0 ? NamedTextColor.GOLD : NamedTextColor.GREEN)
            .append(Component.text("▮".repeat(15 - bars), NamedTextColor.DARK_GRAY))
            .append(Component.text(" " + Math.round(Math.abs(physics.speed) * 72) + " km/h", NamedTextColor.WHITE));
        if (physics.drifting) {
            int level = physics.driftLevel();
            line = line.append(Component.text("  Drift " + "★".repeat(level) + "☆".repeat(3 - level), NamedTextColor.AQUA));
        } else if (physics.airborne) {
            line = line.append(Component.text(physics.hasTrick() ? "  Trick!" : "  Leertaste für Trick", NamedTextColor.LIGHT_PURPLE));
        }
        if (sled.item != null) {
            line = line.append(Component.text("  " + sled.item.title + (sled.uses > 1 ? " x" + sled.uses : ""), sled.item.color));
        }
        return sled.shield ? line.append(Component.text("  Schutzengel", NamedTextColor.LIGHT_PURPLE)) : line;
    }
}
