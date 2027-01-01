package io.github.trytobeatthemaster.serverplugin.bautrupp;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Part;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Der Bautrupp: räumt den Platz, pflastert ihn und baut dann alle Abschnitte gleichzeitig auf.
 * Was schon steht, wird übersprungen, deshalb geht es nach einem Neustart einfach weiter.
 *
 * <p>Drei Arten zu bauen, sie dürfen sich abwechseln: {@link #tick} mit eigenen Figuren, {@link #tend} mit fremden Händen in
 * deren Tempo und {@link #rush}, wenn niemand hinsieht. Die letzten beiden bauen auf Wunsch nur einen Teil.
 */
public final class Builder {

    /** So tief wird unter dem Boden aufgefüllt. */
    public static final int DEPTH = 8;
    /** Damit wird aufgefüllt. */
    public static final Material FILLING = Material.STONE;
    private static final int CLEAR_TICKS = 260;
    private static final int PAVE_TICKS = 460;
    private static final int THROW_PAUSE = 8;
    private static final int FLIGHT_TICKS = 9;
    private static final int LARGEST_CARGO = 24;
    /** Anteile der Phasen am Fortschritt, entsprechend ihrer Dauer. */
    private static final double CLEAR_SHARE = 0.1;
    private static final double PAVE_SHARE = 0.18;
    private static final int BAR_LENGTH = 12;
    /** Spalten je Schritt beim Untersuchen des Platzes. */
    private static final int COLUMNS_PER_STEP = 64;
    /** Räumen geht schneller als Bauen. */
    private static final double CLEAR_WEIGHT = 0.25;
    /** So weit werfen fremde Hände, sonst gehen sie erst hin. */
    private static final double REACH = 14;
    private static final double AT_STAND = 1.8;
    private static final int LARGEST_ARMFUL = 6;
    private static final int EVACUATE_EVERY = 20;
    private static final int SOUND_EVERY = 4;

    private static final BlockData AIR = Material.AIR.createBlockData();
    private static final BlockData FILL = FILLING.createBlockData();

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
        boolean reported;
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

    /** Fremde Hand, die gerade mithilft. */
    private static final class Helper {
        final Hand hand;
        int pause;
        int throwsLeft;

        Helper(Hand hand) {
            this.hand = hand;
        }
    }

    /** Wo man stehen kann, um an einer Stelle zu arbeiten. */
    @FunctionalInterface
    public interface Footing {
        /** null, wenn es keinen besseren Platz gibt. */
        Pos near(Pos target, Hand hand);
    }

    /** Ein Block, der gerade vom Villager zur Baustelle fliegt. */
    private static final class Flight {
        final BlockDisplay display;
        final Location from;
        final Location to;
        final List<Work> cargo;
        final Job job;
        /** Hierhin kommt die Ladung zurück, wenn sie nicht landen kann. */
        final Deque<Work> source;
        int age;

        Flight(BlockDisplay display, Location from, Location to, List<Work> cargo, Job job, Deque<Work> source) {
            this.display = display;
            this.from = from;
            this.to = to;
            this.cargo = cargo;
            this.job = job;
            this.source = source;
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
    private final Map<Hand, Helper> helpers = new LinkedHashMap<>();
    /** Kommt beim Umbau erst weg, danach fehlt dort der neue Block. */
    private final Set<Pos> stripped = new HashSet<>();
    private final Map<String, BlockData> dataCache = new HashMap<>();
    /** Was vor dem ersten Spatenstich noch zu untersuchen ist, in kleinen Schritten. */
    private final Deque<Runnable> preparation = new ArrayDeque<>();
    private final long prepareNanos;
    private int clearTotal;
    private int paveTotal;
    /** Blöcke aller Abschnitte, auch der schon stehenden. */
    private int blocks;
    private int batch;
    /** Blöcke, um die der Trupp hinter seinem Zeitplan liegt. Nur bei großen Bauten. */
    private double behind;
    private Phase phase = Phase.CLEAR;
    private boolean evacuated;
    private int tick;
    private double reach;
    /** Blöcke, die fremde Hände gerade werfen dürfen. */
    private double credit;
    private int rushes;
    /** So viele Blöcke darf {@link #drain} in diesem Durchgang noch setzen. */
    private int left;

    public Builder(Ground site, BuildPlan plan) {
        this(site, plan, Long.MAX_VALUE);
    }

    /** Für große Bauten: Der Platz wird erst in {@link #tick} untersucht, je Tick höchstens so lange. */
    public Builder(Ground site, BuildPlan plan, long prepareNanos) {
        this.site = site;
        this.plan = plan;
        this.prepareNanos = prepareNanos;
        extent = plan.extent();
        size = plan.crew();
        planGround();
        plan.parts().forEach(part -> preparation.add(() -> {
            List<Work> missing = new ArrayList<>();
            for (var entry : part.buildOrder()) {
                addIfMissing(missing, entry.getKey(), entry.getValue());
            }
            jobs.add(new Job(part, missing, plan.spots(part)));
        }));
        preparation.add(() -> {
            clearTotal = clearing.size();
            paveTotal = paving.size();
            blocks = jobs.stream().mapToInt(job -> job.total).sum();
            int work = jobs.stream().mapToInt(job -> job.open.size()).sum();
            // Etwa ein Drittel der Zeit geht fürs Laufen drauf
            batch = Math.max(1, (int) Math.ceil(work / (plan.duration() / (double) THROW_PAUSE * size * 0.67)));
        });
        if (prepareNanos == Long.MAX_VALUE) {
            prepare(prepareNanos);
        }
    }

    /** Liefert true, wenn der ganze Platz untersucht ist. */
    private boolean prepare(long nanos) {
        long start = System.nanoTime();
        while (!preparation.isEmpty() && System.nanoTime() - start < nanos) {
            preparation.poll().run();
        }
        return preparation.isEmpty();
    }

    public boolean isPreparing() {
        return !preparation.isEmpty();
    }

    private void addIfMissing(List<Work> target, Pos pos, String state) {
        BlockData data = data(state);
        if (stripped.contains(pos) || site.block(pos).getType() != data.getMaterial()) {
            target.add(new Work(pos, data));
        }
    }

    private BlockData data(String state) {
        return dataCache.computeIfAbsent(state, Bukkit::createBlockData);
    }

    /** Beim Umbau: Steht hier noch das Alte? Am Bild des Blocks erkannt, die Art allein verrät eine gedrehte Treppe nicht. */
    private void planRemoval(Map.Entry<Pos, String> old) {
        Block block = site.block(old.getKey());
        String next = plan.blockAt(old.getKey());
        if (block.getType() == data(old.getValue()).getMaterial() && (next == null || !block.getBlockData().equals(data(next)))) {
            stripped.add(old.getKey());
            clearing.add(new Work(old.getKey(), site.beneath(old.getKey())));
        }
    }

    /** Spalte für Spalte von innen nach außen: Bewuchs und Hügel weg, Löcher auffüllen, pflastern. */
    private void planGround() {
        List<Map.Entry<Pos, String>> removed = plan.removed();
        for (int from = 0; from < removed.size(); from += COLUMNS_PER_STEP) {
            var step = removed.subList(from, Math.min(from + COLUMNS_PER_STEP, removed.size()));
            preparation.add(() -> step.forEach(this::planRemoval));
        }
        List<Pos> columns = plan.columns();
        for (int from = 0; from < columns.size(); from += COLUMNS_PER_STEP) {
            List<Pos> step = columns.subList(from, Math.min(from + COLUMNS_PER_STEP, columns.size()));
            preparation.add(() -> step.forEach(this::planColumn));
        }
        var floor = plan.floorOrder();
        for (int from = 0; from < floor.size(); from += COLUMNS_PER_STEP) {
            var step = floor.subList(from, Math.min(from + COLUMNS_PER_STEP, floor.size()));
            preparation.add(() -> {
                List<Work> missing = new ArrayList<>();
                step.forEach(entry -> addIfMissing(missing, entry.getKey(), plan.blockAt(entry.getKey())));
                paving.addAll(missing);
            });
        }
    }

    private void planColumn(Pos column) {
        int x = column.x();
        int z = column.z();
        Block ground = site.block(new Pos(x, 0, z));
        // Mit Gras und Laub, die in der üblichen Höhenkarte fehlen
        int highest = site.world().getHighestBlockYAt(ground.getX(), ground.getZ(), HeightMap.WORLD_SURFACE) - site.floor();
        for (int y = highest; y > column.y(); y--) {
            Pos pos = new Pos(x, y, z);
            Material type = site.block(pos).getType();
            String planned = plan.blockAt(pos);
            if (!type.isAir() && (plan.fills(x, z) || !site.block(pos).isLiquid()) && (planned == null
                || data(planned).getMaterial() != type) && !stripped.contains(pos)) {
                clearing.add(new Work(pos, AIR));
            }
        }
        for (int y = -plan.depth(); y < column.y() && plan.fills(x, z); y++) {
            Pos pos = new Pos(x, y, z);
            if (!site.block(pos).getType().isSolid()) {
                clearing.add(new Work(pos, FILL));
            }
        }
    }

    // -------------------------------------------------------------------- Ablauf

    /** Baut einen Tick lang weiter. Liefert true, sobald alles steht. */
    public boolean tick() {
        if (!prepare(prepareNanos)) {
            return false;
        }
        if (crew.size() < size) {
            if (crew.isEmpty()) {
                evacuate();
            }
            arrive(prepareNanos == Long.MAX_VALUE ? size : 1);
            if (crew.size() < size) {
                return false;
            }
        }
        tick++;
        switch (phase) {
            case CLEAR -> {
                circle(clearing, clearTotal, CLEAR_TICKS * pace());
                if (clearing.isEmpty()) {
                    phase = Phase.PAVE;
                }
            }
            case PAVE -> {
                circle(paving, paveTotal, PAVE_TICKS * pace());
                if (paving.isEmpty() && flights.isEmpty()) {
                    phase = Phase.PARTS;
                    crew.forEach(worker -> worker.figure.walk(List.of(
                        plan.routes().nearest(worker.figure.x(), worker.figure.z()))));
                }
            }
            case PARTS -> {
                if (prepareNanos != Long.MAX_VALUE) {
                    // Auf großen Plätzen sind die Wege lang, wer hinterherhinkt, wirft mehr auf einmal
                    behind += blocks / (double) plan.duration();
                    batch = Math.clamp((int) Math.ceil(behind / size), 1, LARGEST_CARGO);
                }
                crew.forEach(this::work);
                updateLabels();
                reportFinished();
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

    /** Lange Baustellen dürfen sich auch beim Räumen und Pflastern Zeit lassen. */
    private double pace() {
        return Math.max(1, Math.sqrt(plan.duration() / 1900.0));
    }

    /** Der Trupp erscheint in der Mitte, ein großer nach und nach. */
    private void arrive(int amount) {
        for (int i = crew.size(), end = i + amount; i < end; i++) {
            double angle = 2 * Math.PI * i / size;
            double x = Math.cos(angle) * 4;
            double z = Math.sin(angle) * 4;
            Figure figure = Figure.villager(site, x, site.standingHeight(x, z), z, 0, false, 1,
                i % 3 == 0 ? Material.GREEN_WOOL : Material.RED_WOOL);
            site.world().spawnParticle(Particle.CLOUD, figure.head(), 12, 0.3, 0.6, 0.3, 0.02);
            crew.add(new Worker(figure));
        }
    }

    private void evacuate() {
        evacuated = true;
        int height = Math.max(12, plan.depth());
        for (Entity entity : site.world().getNearbyEntities(site.center(), extent + 1, height, extent + 1)) {
            if (entity instanceof Mob mob && mob.isPersistent() && !site.isAtHome(mob)) {
                evacuate(mob);
            }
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
    private void circle(Deque<Work> open, int total, double duration) {
        int amount = Math.max(2, (int) Math.ceil(total / duration));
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
            Worker nearest = crew.stream().min(Comparator.comparingDouble(worker ->
                Math.hypot(worker.figure.x() - first.pos().x(), worker.figure.z() - first.pos().z()))).orElseThrow();
            launch(nearest.figure, thrown, null, open);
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
        behind = Math.max(0, behind - cargo.size());
        Pos target = cargo.getFirst().pos();
        figure.hop();
        figure.lookAt(target.x(), target.z());
        launch(figure, cargo, worker.job, worker.job.open);
        worker.pause = THROW_PAUSE - 1;
    }

    private void assign(Worker worker) {
        if (worker.job != null) {
            worker.job.workers--;
            worker.job = null;
        }
        Job next = null;
        int turn = turn();
        for (Job job : jobs) {
            if (job.part.turn == turn && !job.open.isEmpty() && job.workers < job.part.crew) {
                next = job;
                break;
            }
        }
        if (next == null) {
            // Alles besetzt: dort helfen, wo am meisten offen ist
            for (Job job : jobs) {
                if (job.part.turn == turn && !job.open.isEmpty() && (next == null || job.open.size() > next.open.size())) {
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

    /** Welche Abschnitte gerade dran sind. */
    private int turn() {
        return jobs.stream().filter(job -> job.landed < job.total).mapToInt(job -> job.part.turn).min().orElse(0);
    }

    private void sendTo(Worker worker, Job job) {
        var random = ThreadLocalRandom.current();
        Pos from = plan.routes().nearest(worker.figure.x(), worker.figure.z());
        // Von ein paar Plätzen den mit dem kürzesten Weg nehmen, sonst wird mehr gelaufen als gebaut
        List<Pos> best = null;
        for (int i = 0; i < 4 && (best == null || !best.isEmpty()); i++) {
            List<Pos> path = plan.routes().path(from, job.spots.get(random.nextInt(job.spots.size())));
            if (best == null || path.size() < best.size()) {
                best = path;
            }
        }
        worker.figure.walk(best);
        worker.throwsLeft = random.nextInt(6, 12);
    }

    // ------------------------------------------------------------- Fliegende Blöcke

    private void launch(Hand hand, List<Work> cargo, Job job, Deque<Work> source) {
        Location from = hand.head();
        Location to = site.block(cargo.getFirst().pos()).getLocation().add(0.5, 0.5, 0.5);
        BlockData data = cargo.getFirst().data();
        if (data.getMaterial().isItem()) {
            hand.carry(data.getMaterial());
        }
        BlockDisplay display = site.world().spawn(from, BlockDisplay.class, spawned -> {
            spawned.setPersistent(false);
            spawned.setBlock(data);
            spawned.setTeleportDuration(1);
            spawned.setTransformation(new Transformation(new Vector3f(-0.3f, -0.3f, -0.3f), new Quaternionf(),
                new Vector3f(0.6f, 0.6f, 0.6f), new Quaternionf()));
        });
        flights.add(new Flight(display, from, to, cargo, job, source));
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
        int blocked = 0;
        for (Work work : flight.cargo) {
            if (site.isOccupied(work.pos(), work.data())) {
                flight.source.addLast(work);
                blocked++;
            } else {
                set(work);
            }
        }
        if (flight.job != null) {
            flight.job.landed += flight.cargo.size() - blocked;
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
        if (site.spares(work.pos(), work.data())) {
            return;
        }
        Block block = site.block(work.pos());
        site.replacing(work.pos(), block, work.data());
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
        if (isPreparing()) {
            return 0;
        }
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
        if (isPreparing()) {
            return "Der Platz wird vermessen";
        }
        return switch (phase) {
            case CLEAR -> "Der Platz wird vorbereitet";
            case PAVE -> "Das Pflaster wird verlegt";
            case PARTS -> {
                int turn = turn();
                List<Job> current = jobs.stream().filter(job -> job.part.turn == turn).toList();
                long done = current.stream().filter(job -> job.landed >= job.total).count();
                yield plan.activity(turn, (int) done, current.size());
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
        // Ging schon immer ohne, Tiere bleiben dabei stehen
        evacuated = true;
        rush(Long.MAX_VALUE);
    }

    /**
     * Baut ohne Schauspiel weiter, höchstens so lange. Bis zum Ende immer wieder rufen, statt {@link #tick}.
     * Liefert true, sobald alles steht.
     */
    public boolean rush(long nanos) {
        return hurry(nanos, Integer.MAX_VALUE);
    }

    /** Dasselbe, aber nur bis zu diesem Anteil. Liefert true, sobald alles steht. */
    public boolean rush(long nanos, double share) {
        if (isPreparing() && !prepare(nanos)) {
            return false;
        }
        recall();
        int allowed = allowed(share);
        if (allowed > 0 && rushes++ % EVACUATE_EVERY == 0) {
            // Zwischen zwei Portionen kann wieder jemand hineingelaufen sein
            evacuate();
        }
        return allowed == 0 ? isDone() : hurry(nanos, allowed);
    }

    private boolean hurry(long nanos, int most) {
        long start = System.nanoTime();
        flights.forEach(this::land);
        flights.clear();
        if (!prepare(nanos)) {
            return false;
        }
        left = most;
        if (!drain(clearing, nanos, start) || !drain(paving, nanos, start)) {
            return false;
        }
        phase = Phase.PARTS;
        if (!evacuated) {
            evacuate();
        }
        for (Job job : jobs) {
            boolean done = drain(job.open, nanos, start);
            job.landed = job.total - job.open.size();
            if (!done) {
                return false;
            }
            reportFinished();
        }
        phase = Phase.DONE;
        return true;
    }

    private boolean drain(Deque<Work> open, long nanos, long start) {
        for (int i = 1; !open.isEmpty() && left > 0; i++) {
            set(open.poll());
            left--;
            // Ein einziger Block kann viel kosten, wenn Mobs in der Nähe deshalb ihren Weg neu suchen
            if (i % 2 == 0 && System.nanoTime() - start > nanos) {
                return open.isEmpty();
            }
        }
        return open.isEmpty();
    }

    // ---------------------------------------------------------------- Fremde Hände

    /**
     * Ein Tick mit Leuten, die nicht dem Bautrupp gehören. Jeder Block kommt aus einer Hand, ohne Hände ruht der Bau.
     *
     * @param hands  wer gerade da ist, darf sich jederzeit ändern
     * @param share  bis zu diesem Anteil wird gebaut
     * @param pace   höchstens so viele Blöcke je Tick
     * @return true, sobald alles steht
     */
    public boolean tend(Collection<? extends Hand> hands, double share, double pace, Footing footing) {
        if (!prepare(prepareNanos)) {
            return false;
        }
        tick++;
        fly();
        helpers.keySet().retainAll(hands);
        hands.forEach(hand -> helpers.computeIfAbsent(hand, Helper::new));
        credit = Math.min(credit + pace, LARGEST_ARMFUL);
        for (Helper helper : helpers.values()) {
            help(helper, share, footing);
        }
        reportFinished();
        return isDone();
    }

    private void help(Helper helper, double share, Footing footing) {
        Hand hand = helper.hand;
        if (hand.isWalking()) {
            hand.stroll();
            return;
        }
        Deque<Work> open = next();
        if (helper.pause-- > 0) {
            return;
        }
        if (open == null || allowed(share) == 0) {
            // Für heute ist alles getan oder der Rest ist schon in der Luft
            helper.pause = ThreadLocalRandom.current().nextInt(60, 140);
            hand.carry(null);
            return;
        }
        Pos target = open.peek().pos();
        double away = Math.hypot(target.x() - hand.x(), target.z() - hand.z());
        if (helper.throwsLeft <= 0 || away > REACH) {
            helper.throwsLeft = ThreadLocalRandom.current().nextInt(5, 10);
            Pos stand = footing.near(target, hand);
            if (stand != null && Math.hypot(stand.x() - hand.x(), stand.z() - hand.z()) > AT_STAND) {
                hand.walk(List.of(stand));
                return;
            }
            if (away > 2 * REACH) {
                helper.pause = 40;
                return;
            }
        }
        hand.lookAt(target.x(), target.z());
        if (credit < 1) {
            return;
        }
        helper.throwsLeft--;
        // Wer warten musste, bis er dran war, wirft gleich mehrere
        helper.pause = ThreadLocalRandom.current().nextInt(THROW_PAUSE, 3 * THROW_PAUSE);
        hand.hop();
        Work first = open.peek();
        if (first.data().getMaterial().isAir()) {
            credit--;
            dust(first);
            set(open.poll());
            return;
        }
        List<Work> cargo = new ArrayList<>();
        int most = Math.min((int) credit, allowed(share));
        for (int looked = open.size(); looked > 0 && cargo.size() < most; looked--) {
            if (open.peek().data().getMaterial().isAir()) {
                break;
            }
            Work work = open.poll();
            if (site.isOccupied(work.pos(), work.data())) {
                open.addLast(work);
            } else {
                cargo.add(work);
            }
        }
        if (!cargo.isEmpty()) {
            credit -= cargo.size();
            launch(hand, cargo, jobOf(open), open);
        }
    }

    /** Setzt einen einzelnen Block ohne Figur, für Zuschauer aus der Ferne. Liefert true, sobald alles steht. */
    public boolean single(double share) {
        if (!prepare(prepareNanos)) {
            return false;
        }
        recall();
        Deque<Work> open = next();
        if (open != null && allowed(share) > 0) {
            Work work = open.poll();
            if (site.isOccupied(work.pos(), work.data())) {
                open.addLast(work);
            } else {
                Job job = jobOf(open);
                set(work);
                if (job != null) {
                    job.landed++;
                }
            }
        }
        reportFinished();
        return isDone();
    }

    /**
     * Zügig, aber Block für Block, auch für Zuschauer in der Nähe. Nur für den Anfang eines Orts. Liefert true, sobald alles steht.
     *
     * @param most so viele Blöcke in diesem Tick
     */
    public boolean hasten(double share, int most) {
        if (!isPreparing() && rushes++ % (5 * EVACUATE_EVERY) == 0) {
            evacuate();
        }
        for (int i = 0; i < most; i++) {
            Deque<Work> open = isPreparing() ? null : next();
            Work first = open == null ? null : open.peek();
            if (single(share)) {
                return true;
            }
            if (i == 0 && first != null && !first.data().getMaterial().isAir() && rushes % SOUND_EVERY == 0) {
                Location spot = site.block(first.pos()).getLocation().add(0.5, 0.5, 0.5);
                site.world().spawnParticle(Particle.BLOCK, spot, 6, 0.3, 0.3, 0.3, first.data());
                site.world().playSound(spot, first.data().getSoundGroup().getPlaceSound(), SoundCategory.BLOCKS, 0.5f, 0.9f);
            }
        }
        return false;
    }

    /** Was noch fliegt, kommt zurück auf den Stapel. Nötig, bevor der Ort entladen wird oder anders weitergebaut wird. */
    public void recall() {
        for (Flight flight : flights) {
            flight.display.remove();
            flight.cargo.reversed().forEach(flight.source::addFirst);
        }
        flights.clear();
    }

    /** Woran jetzt gearbeitet wird, null wenn nichts offen ist oder erst noch etwas landen muss. */
    private Deque<Work> next() {
        if (!clearing.isEmpty()) {
            return clearing;
        }
        boolean landing = flights.stream().anyMatch(flight -> flight.source == clearing);
        if (landing || !paving.isEmpty()) {
            return landing ? null : paving;
        }
        if (flights.stream().anyMatch(flight -> flight.source == paving)) {
            return null;
        }
        phase = Phase.PARTS;
        int turn = turn();
        return jobs.stream().filter(job -> job.part.turn == turn && !job.open.isEmpty()).map(job -> job.open).findFirst().orElse(null);
    }

    private Job jobOf(Deque<Work> open) {
        return jobs.stream().filter(job -> job.open == open).findFirst().orElse(null);
    }

    private boolean isDone() {
        return !isPreparing() && flights.isEmpty() && clearing.isEmpty() && paving.isEmpty()
            && jobs.stream().allMatch(job -> job.landed >= job.total);
    }

    /** So viel steht, 0 bis 1. Zählt anders als {@link #progress} Blöcke statt Zeit. */
    public double built() {
        return isPreparing() ? 0 : isDone() ? 1 : Math.min(1, done() / whole());
    }

    /** Alle Blöcke zusammen, Räumen zählt weniger. */
    public double whole() {
        return Math.max(1, CLEAR_WEIGHT * clearTotal + plan.floorOrder().size() + blocks);
    }

    private double done() {
        int landed = jobs.stream().mapToInt(job -> job.landed).sum();
        return CLEAR_WEIGHT * (clearTotal - clearing.size()) + plan.floorOrder().size() - paving.size() + landed;
    }

    /** So viele Blöcke dürfen bis zu diesem Anteil noch gesetzt werden. */
    private int allowed(double share) {
        if (share >= 1) {
            return Integer.MAX_VALUE;
        }
        int flying = flights.stream().filter(flight -> flight.job != null).mapToInt(flight -> flight.cargo.size()).sum();
        double room = share * whole() - done() - flying;
        return (int) Math.max(0, Math.ceil(clearing.isEmpty() ? room : room / CLEAR_WEIGHT));
    }

    private void reportFinished() {
        for (Job job : jobs) {
            if (!job.reported && job.landed >= job.total) {
                job.reported = true;
                site.finished(job.part);
            }
        }
    }

    /** Räumt Anzeigen weg und übergibt die Villager. */
    public List<Figure> release() {
        List<Figure> figures = new ArrayList<>();
        for (Worker worker : crew) {
            worker.figure.carry(null);
            figures.add(worker.figure);
        }
        helpers.keySet().forEach(hand -> hand.carry(null));
        helpers.clear();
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
