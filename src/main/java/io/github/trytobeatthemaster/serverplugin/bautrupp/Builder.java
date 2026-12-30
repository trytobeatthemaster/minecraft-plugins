package io.github.trytobeatthemaster.serverplugin.bautrupp;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Der Bautrupp: räumt den Platz, pflastert ihn und baut dann alle Abschnitte gleichzeitig auf.
 * Was schon steht, wird übersprungen, deshalb geht es nach einem Neustart einfach weiter.
 */
public final class Builder {

    /** So tief wird unter dem Boden aufgefüllt. */
    public static final int DEPTH = 8;
    private static final int CLEAR_TICKS = 260;
    private static final int PAVE_TICKS = 460;
    private static final int THROW_PAUSE = 8;
    private static final int FLIGHT_TICKS = 9;
    /** Anteile der Phasen am Fortschritt, entsprechend ihrer Dauer. */
    private static final double CLEAR_SHARE = 0.1;
    private static final double PAVE_SHARE = 0.18;
    private static final int BAR_LENGTH = 12;

    private enum Phase { CLEAR, PAVE, PARTS, DONE }

    private record Work(Pos pos, BlockData data) {
    }

    private static final class Job {
        final Part part;
        final Deque<Work> open = new ArrayDeque<>();
        final int total;
        final List<Pos> spots;
        int landed;
        int workers;
        TextDisplay label;
        int labelUntil;

        Job(Part part, List<Work> work, List<Pos> spots) {
            this.part = part;
            this.open.addAll(work);
            this.total = part.blocks.size();
            this.landed = total - work.size();
            this.spots = spots;
        }
    }

    private static final class Worker {
        final Figure figure;
        Job job;
        int pause;
        int throwsLeft;

        Worker(Figure figure) {
            this.figure = figure;
        }
    }

    /** Ein Block, der gerade vom Villager zur Baustelle fliegt. */
    private static final class Flight {
        final BlockDisplay display;
        final Location from;
        final Location to;
        final List<Work> cargo;
        final Job job;
        int age;

        Flight(BlockDisplay display, Location from, Location to, List<Work> cargo, Job job) {
            this.display = display;
            this.from = from;
            this.to = to;
            this.cargo = cargo;
            this.job = job;
        }
    }

    private final Ground site;
    private final BuildPlan plan;
    private final int extent;
    private final int size;
    private final Deque<Work> clearing = new ArrayDeque<>();
    private final Deque<Work> paving = new ArrayDeque<>();
    private final List<Job> jobs = new ArrayList<>();
    private final List<Worker> crew = new ArrayList<>();
    private final List<Flight> flights = new ArrayList<>();
    private final Map<String, BlockData> dataCache = new HashMap<>();
    private final int clearTotal;
    private final int paveTotal;
    private final int batch;
    private Phase phase = Phase.CLEAR;
    private int tick;
    private double reach;

    public Builder(Ground site, BuildPlan plan) {
        this.site = site;
        this.plan = plan;
        extent = plan.extent();
        size = plan.crew();
        planGround();
        int work = 0;
        for (Part part : plan.parts()) {
            List<Work> missing = new ArrayList<>();
            for (var entry : part.buildOrder()) {
                addIfMissing(missing, entry.getKey(), entry.getValue());
            }
            jobs.add(new Job(part, missing, plan.routes().around(part)));
            work += missing.size();
        }
        clearTotal = clearing.size();
        paveTotal = paving.size();
        // Etwa ein Drittel der Zeit geht fürs Laufen drauf
        batch = Math.max(1, (int) Math.ceil(work / (plan.duration() / (double) THROW_PAUSE * size * 0.67)));
    }

    private void addIfMissing(List<Work> target, Pos pos, String state) {
        BlockData data = dataCache.computeIfAbsent(state, Bukkit::createBlockData);
        if (site.block(pos).getType() != data.getMaterial()) {
            target.add(new Work(pos, data));
        }
    }

    /** Spalte für Spalte von innen nach außen: Bewuchs und Hügel weg, Löcher auffüllen, pflastern. */
    private void planGround() {
        BlockData air = Material.AIR.createBlockData();
        BlockData fill = Material.STONE.createBlockData();
        List<Work> pavingWork = new ArrayList<>();
        for (int i = 0; i < (2 * extent + 1) * (2 * extent + 1); i++) {
            int x = i % (2 * extent + 1) - extent;
            int z = i / (2 * extent + 1) - extent;
            if (!plan.usesColumn(x, z)) {
                continue;
            }
            Block ground = site.block(new Pos(x, 0, z));
            // Mit Gras und Laub, die in der üblichen Höhenkarte fehlen
            int highest = site.world().getHighestBlockYAt(ground.getX(), ground.getZ(), HeightMap.WORLD_SURFACE) - site.floor();
            for (int y = highest; y > 0; y--) {
                Pos pos = new Pos(x, y, z);
                Material type = site.block(pos).getType();
                String planned = plan.blockAt(pos);
                if (!type.isAir() && (planned == null
                    || dataCache.computeIfAbsent(planned, Bukkit::createBlockData).getMaterial() != type)) {
                    clearing.add(new Work(pos, air));
                }
            }
            for (int y = -DEPTH; y < 0; y++) {
                Pos pos = new Pos(x, y, z);
                if (!site.block(pos).getType().isSolid()) {
                    clearing.add(new Work(pos, fill));
                }
            }
        }
        List<Work> sorted = new ArrayList<>(clearing);
        sorted.sort(java.util.Comparator.comparingInt(work -> ring(work.pos())));
        clearing.clear();
        clearing.addAll(sorted);
        for (var entry : plan.floorOrder()) {
            addIfMissing(pavingWork, entry.getKey(), plan.blockAt(entry.getKey()));
        }
        paving.addAll(pavingWork);
    }

    private static int ring(Pos pos) {
        return (int) Math.hypot(pos.x(), pos.z());
    }

    // -------------------------------------------------------------------- Ablauf

    /** Baut einen Tick lang weiter. Liefert true, sobald alles steht. */
    public boolean tick() {
        if (crew.isEmpty()) {
            arrive();
        }
        tick++;
        switch (phase) {
            case CLEAR -> {
                circle(clearing, clearTotal, CLEAR_TICKS);
                if (clearing.isEmpty()) {
                    phase = Phase.PAVE;
                }
            }
            case PAVE -> {
                circle(paving, paveTotal, PAVE_TICKS);
                if (paving.isEmpty() && flights.isEmpty()) {
                    phase = Phase.PARTS;
                    crew.forEach(worker -> worker.figure.walk(List.of(
                        plan.routes().nearest(worker.figure.x(), worker.figure.z()))));
                }
            }
            case PARTS -> {
                crew.forEach(this::work);
                updateLabels();
                if (flights.isEmpty() && jobs.stream().allMatch(job -> job.landed >= job.total)) {
                    phase = Phase.DONE;
                }
            }
            case DONE -> {
            }
        }
        fly();
        return phase == Phase.DONE;
    }

    /** Der Trupp erscheint in der Mitte. */
    private void arrive() {
        for (Entity entity : site.world().getNearbyEntities(site.center(), extent + 1, 12, extent + 1)) {
            if (entity instanceof Mob mob && mob.isPersistent()) {
                evacuate(mob);
            }
        }
        for (int i = 0; i < size; i++) {
            double angle = 2 * Math.PI * i / size;
            double x = Math.cos(angle) * 4;
            double z = Math.sin(angle) * 4;
            Figure figure = Figure.villager(site, x, site.standingHeight(x, z), z, 0, false, 1,
                i % 3 == 0 ? Material.GREEN_WOOL : Material.RED_WOOL);
            site.world().spawnParticle(Particle.CLOUD, figure.head(), 12, 0.3, 0.6, 0.3, 0.02);
            crew.add(new Worker(figure));
        }
    }

    /** Tiere vom Platz an den Rand bringen, damit niemand eingebaut wird. */
    private void evacuate(Mob mob) {
        Location center = site.center();
        double dx = mob.getX() - center.getX();
        double dz = mob.getZ() - center.getZ();
        double scale = (extent + 3) / Math.max(1, Math.max(Math.abs(dx), Math.abs(dz)));
        int x = (int) Math.floor(center.getX() + dx * scale);
        int z = (int) Math.floor(center.getZ() + dz * scale);
        mob.teleport(new Location(site.world(), x + 0.5, site.world().getHighestBlockYAt(x, z) + 1, z + 0.5));
    }

    /** Räumen und Pflastern: Der Trupp läuft im wachsenden Kreis um die Mitte. */
    private void circle(Deque<Work> open, int total, int duration) {
        int amount = Math.max(2, (int) Math.ceil(total / (double) duration));
        boolean clear = phase == Phase.CLEAR;
        List<Work> thrown = new ArrayList<>();
        for (int i = 0; i < amount && !open.isEmpty(); i++) {
            Work work = open.poll();
            reach = Math.hypot(work.pos().x(), work.pos().z());
            if (clear) {
                if (i == 0) {
                    dust(work);
                }
                set(work);
            } else {
                thrown.add(work);
            }
        }
        for (int i = 0; i < crew.size(); i++) {
            Figure figure = crew.get(i).figure;
            double angle = 2 * Math.PI * i / crew.size() + tick * 0.012;
            double radius = Math.max(3, reach - 1.5);
            double x = Math.clamp(Math.cos(angle) * radius, -extent + 1, extent - 1);
            double z = Math.clamp(Math.sin(angle) * radius, -extent + 1, extent - 1);
            figure.glide(x, z, 0.35, site.standingHeight(figure.x(), figure.z()));
            if (ThreadLocalRandom.current().nextInt(25) == 0) {
                figure.hop();
            }
        }
        if (!thrown.isEmpty()) {
            Work first = thrown.getFirst();
            Worker nearest = crew.stream().min(java.util.Comparator.comparingDouble(worker ->
                Math.hypot(worker.figure.x() - first.pos().x(), worker.figure.z() - first.pos().z()))).orElseThrow();
            launch(nearest, thrown, null);
        }
    }

    private void work(Worker worker) {
        Figure figure = worker.figure;
        if (figure.isWalking()) {
            figure.stroll();
            return;
        }
        if (worker.job == null || worker.job.open.isEmpty()) {
            assign(worker);
            return;
        }
        if (worker.pause-- > 0) {
            figure.stroll();
            return;
        }
        if (worker.throwsLeft-- <= 0) {
            sendTo(worker, worker.job);
            return;
        }
        List<Work> cargo = new ArrayList<>();
        for (int i = 0; i < batch && !worker.job.open.isEmpty(); i++) {
            cargo.add(worker.job.open.poll());
        }
        Pos target = cargo.getFirst().pos();
        figure.hop();
        figure.lookAt(target.x(), target.z());
        launch(worker, cargo, worker.job);
        worker.pause = THROW_PAUSE - 1;
    }

    private void assign(Worker worker) {
        if (worker.job != null) {
            worker.job.workers--;
            worker.job = null;
        }
        Job next = null;
        for (Job job : jobs) {
            if (!job.open.isEmpty() && job.workers < job.part.crew) {
                next = job;
                break;
            }
        }
        if (next == null) {
            // Alles besetzt: dort helfen, wo am meisten offen ist
            for (Job job : jobs) {
                if (!job.open.isEmpty() && (next == null || job.open.size() > next.open.size())) {
                    next = job;
                }
            }
        }
        if (next != null) {
            worker.job = next;
            next.workers++;
            sendTo(worker, next);
        } else if (ThreadLocalRandom.current().nextInt(30) == 0) {
            worker.figure.hop();
        } else {
            worker.figure.stroll();
        }
    }

    private void sendTo(Worker worker, Job job) {
        var random = ThreadLocalRandom.current();
        Pos from = plan.routes().nearest(worker.figure.x(), worker.figure.z());
        // Von ein paar Plätzen den nächsten nehmen, sonst wird mehr gelaufen als gebaut
        Pos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            Pos spot = job.spots.get(random.nextInt(job.spots.size()));
            double distance = Math.hypot(spot.x() - worker.figure.x(), spot.z() - worker.figure.z());
            if (distance < bestDistance) {
                best = spot;
                bestDistance = distance;
            }
        }
        worker.figure.walk(plan.routes().path(from, best));
        worker.throwsLeft = random.nextInt(6, 12);
    }

    // ------------------------------------------------------------- Fliegende Blöcke

    private void launch(Worker worker, List<Work> cargo, Job job) {
        Location from = worker.figure.head();
        Location to = site.block(cargo.getFirst().pos()).getLocation().add(0.5, 0.5, 0.5);
        BlockData data = cargo.getFirst().data();
        var equipment = worker.figure.body().getEquipment();
        if (equipment != null && data.getMaterial().isItem()) {
            equipment.setItemInMainHand(new ItemStack(data.getMaterial()));
        }
        BlockDisplay display = site.world().spawn(from, BlockDisplay.class, spawned -> {
            spawned.setPersistent(false);
            spawned.setBlock(data);
            spawned.setTeleportDuration(1);
            spawned.setTransformation(new Transformation(new Vector3f(-0.3f, -0.3f, -0.3f), new Quaternionf(),
                new Vector3f(0.6f, 0.6f, 0.6f), new Quaternionf()));
        });
        flights.add(new Flight(display, from, to, cargo, job));
    }

    private void fly() {
        flights.removeIf(flight -> {
            flight.age++;
            if (flight.age < FLIGHT_TICKS) {
                double t = flight.age / (double) FLIGHT_TICKS;
                double arc = 4 * t * (1 - t) * (1 + flight.from.distance(flight.to) * 0.15);
                Location spot = flight.from.clone().add(flight.to.clone().subtract(flight.from).multiply(t)).add(0, arc, 0);
                spot.setYaw(0);
                flight.display.teleport(spot);
                return false;
            }
            land(flight);
            return true;
        });
    }

    private void land(Flight flight) {
        flight.display.remove();
        for (Work work : flight.cargo) {
            set(work);
        }
        if (flight.job != null) {
            flight.job.landed += flight.cargo.size();
        }
        BlockData data = flight.cargo.getFirst().data();
        site.world().spawnParticle(Particle.BLOCK, flight.to, 6, 0.3, 0.3, 0.3, data);
        if (ThreadLocalRandom.current().nextInt(3) == 0) {
            site.world().playSound(flight.to, data.getSoundGroup().getPlaceSound(), SoundCategory.BLOCKS, 0.7f, 0.9f);
        }
    }

    private void dust(Work work) {
        Block block = site.block(work.pos());
        if (!block.getType().isAir()) {
            site.world().spawnParticle(Particle.BLOCK, block.getLocation().add(0.5, 0.5, 0.5), 10, 0.4, 0.4, 0.4,
                block.getBlockData());
            if (tick % 3 == 0) {
                site.world().playSound(block.getLocation(), block.getBlockData().getSoundGroup().getBreakSound(),
                    SoundCategory.BLOCKS, 0.7f, 0.9f);
            }
        }
    }

    private void set(Work work) {
        Block block = site.block(work.pos());
        block.setBlockData(work.data(), false);
        site.placed(work.pos(), work.data());
        if (work.data().getMaterial().isSolid()) {
            liftPlayers(site, block);
        }
    }

    /** Wer gerade dort steht, wo ein Block hinkommt, landet obendrauf statt darin. */
    public static void liftPlayers(Ground site, Block block) {
        for (Player player : site.world().getPlayers()) {
            if (Math.abs(player.getX() - block.getX() - 0.5) < 0.8 && Math.abs(player.getZ() - block.getZ() - 0.5) < 0.8
                && player.getY() < block.getY() + 1 && player.getY() + player.getHeight() > block.getY()) {
                Location spot = player.getLocation();
                spot.setY(block.getY() + 1);
                while (!spot.getBlock().isPassable() || !spot.clone().add(0, 1, 0).getBlock().isPassable()) {
                    spot.add(0, 1, 0);
                }
                player.teleport(spot);
            }
        }
    }

    // ---------------------------------------------------------------- Fortschritt

    public double progress() {
        double cleared = clearTotal == 0 ? 1 : 1 - clearing.size() / (double) clearTotal;
        double paved = paveTotal == 0 ? 1 : 1 - paving.size() / (double) paveTotal;
        int landed = 0;
        int total = 0;
        for (Job job : jobs) {
            landed += job.landed;
            total += job.total;
        }
        return cleared * CLEAR_SHARE + paved * PAVE_SHARE + (1 - CLEAR_SHARE - PAVE_SHARE) * landed / Math.max(1, total);
    }

    public boolean employs(Entity entity) {
        return crew.stream().anyMatch(worker -> worker.figure.body().equals(entity));
    }

    /** Woran gerade gearbeitet wird. */
    public String activity() {
        return switch (phase) {
            case CLEAR -> "Der Platz wird vorbereitet";
            case PAVE -> "Das Pflaster wird verlegt";
            case PARTS -> {
                long done = jobs.stream().filter(job -> job.landed >= job.total).count();
                yield done + " von " + jobs.size() + " Bauwerken fertig";
            }
            case DONE -> "Fertig";
        };
    }

    /** Über jeder laufenden Baustelle schwebt ein eigener Fortschrittsbalken. */
    private void updateLabels() {
        for (Job job : jobs) {
            boolean done = job.landed >= job.total;
            if (job.label == null) {
                if (!done && job.workers > 0) {
                    job.label = label(job.part.top());
                }
                continue;
            }
            if (done) {
                if (job.labelUntil == 0) {
                    job.labelUntil = tick + 60;
                    job.label.text(Component.text(job.part.title, NamedTextColor.GOLD, TextDecoration.BOLD)
                        .appendNewline().append(Component.text("✔ fertig", NamedTextColor.GREEN)));
                    site.world().spawnParticle(Particle.HAPPY_VILLAGER, job.label.getLocation(), 30, 2, 1.5, 2, 0);
                    site.world().playSound(job.label.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.BLOCKS, 0.6f, 1.6f);
                } else if (tick > job.labelUntil) {
                    job.label.remove();
                }
            } else if (tick % 5 == 0) {
                job.label.text(Component.text(job.part.title, NamedTextColor.GOLD, TextDecoration.BOLD)
                    .appendNewline().append(bar(job.landed / (double) job.total)));
            }
        }
    }

    private TextDisplay label(Pos top) {
        return site.world().spawn(site.at(top.x(), top.y() + 2.2, top.z(), 0), TextDisplay.class, display -> {
            display.setPersistent(false);
            display.setBillboard(Display.Billboard.CENTER);
            display.setViewRange(2);
            display.setSeeThrough(false);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                new Vector3f(1.7f, 1.7f, 1.7f), new Quaternionf()));
        });
    }

    public static Component bar(double share) {
        int full = (int) Math.floor(share * BAR_LENGTH);
        return Component.text("█".repeat(full), NamedTextColor.GREEN)
            .append(Component.text("█".repeat(BAR_LENGTH - full), NamedTextColor.DARK_GRAY))
            .append(Component.text(" " + (int) (share * 100) + " %", NamedTextColor.WHITE));
    }

    // --------------------------------------------------------------------- Ende

    /** Setzt alles Fehlende auf einmal. */
    public void finish() {
        flights.forEach(this::land);
        flights.clear();
        clearing.forEach(this::set);
        clearing.clear();
        paving.forEach(this::set);
        paving.clear();
        for (Job job : jobs) {
            job.open.forEach(this::set);
            job.open.clear();
            job.landed = job.total;
        }
        phase = Phase.DONE;
    }

    /** Räumt Anzeigen weg und übergibt die Villager. */
    public List<Figure> release() {
        List<Figure> figures = new ArrayList<>();
        for (Worker worker : crew) {
            var equipment = worker.figure.body().getEquipment();
            if (equipment != null) {
                equipment.setItemInMainHand(null);
            }
            figures.add(worker.figure);
        }
        crew.clear();
        flights.forEach(flight -> flight.display.remove());
        flights.clear();
        for (Job job : jobs) {
            if (job.label != null) {
                job.label.remove();
            }
        }
        return figures;
    }
}
