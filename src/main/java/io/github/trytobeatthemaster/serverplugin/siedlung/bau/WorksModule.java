package io.github.trytobeatthemaster.serverplugin.siedlung.bau;

import io.github.trytobeatthemaster.serverplugin.auftrag.Action;
import io.github.trytobeatthemaster.serverplugin.auftrag.Body;
import io.github.trytobeatthemaster.serverplugin.auftrag.Skill;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Backup;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Blueprint.Pos;
import io.github.trytobeatthemaster.serverplugin.bewohner.Labour;
import io.github.trytobeatthemaster.serverplugin.bewohner.Resident;
import io.github.trytobeatthemaster.serverplugin.hausbau.Den;
import io.github.trytobeatthemaster.serverplugin.hausbau.Dens;
import io.github.trytobeatthemaster.serverplugin.siedlung.Draftsman;
import io.github.trytobeatthemaster.serverplugin.siedlung.Grounds;
import io.github.trytobeatthemaster.serverplugin.siedlung.Parcel;
import io.github.trytobeatthemaster.serverplugin.siedlung.Town;
import io.github.trytobeatthemaster.serverplugin.siedlung.Works;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.Deed.Doing;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.Planner.Design;
import io.github.trytobeatthemaster.serverplugin.siedlung.bau.Planner.Request;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Work;
import io.github.trytobeatthemaster.serverplugin.wald.PlacedLogs;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Alle Baustellen der Orte. Das Soll kommt über {@link #aim}, den Rest macht das Modul allein: Es sucht sich die nächste Arbeit, lässt
 * im Hintergrund zeichnen, baut je nach Zuschauern und bessert aus.
 */
public final class WorksModule implements Works, Listener {

    /** So viele Baustellen gibt es höchstens gleichzeitig, dazu eine für Nachholen und Ausbessern. */
    private static final int YARDS = 3;
    private static final int LOOK_AROUND = 20;
    private static final long DAY = 24_000;
    /** Pflöcke erscheinen nur, wenn niemand so nah steht. */
    private static final double PEG_SIGHT = 24;
    /** So lange bleiben die Baustellen geladen, wenn der Letzte geht. */
    private static final int EVENING_TICKS = 45 * 20;
    private static final int CLOSE_SECONDS = 20;

    private final JavaPlugin plugin;
    private final PlacedLogs logs;
    private final Dens dens;
    private final Catalog catalog;
    private final Grounds grounds;
    private final BiFunction<Town, Goal, String> looks;
    private final Studio studio;
    private final Planner planner;
    /** Ein Thread: So kommen Dateien in der Reihenfolge auf die Platte, in der sie entstanden. */
    private final ExecutorService background = Executors.newSingleThreadExecutor(task -> new Thread(task, "Siedlungsbau"));
    private final Map<String, Map<Integer, Project>> towns = new LinkedHashMap<>();
    private final Map<String, Long> inspected = new HashMap<>();
    private final List<Founding> foundings = new ArrayList<>();
    private final Set<Ticket> tickets = new HashSet<>();
    private final BukkitTask task;
    private Survey survey;
    private int ticketsUntil;
    private int turn;
    private boolean closed;

    private record Ticket(World world, int x, int z) {
    }

    /** Aufnahme eines Bauplatzes, ein Chunk je Tick. */
    private static final class Survey {
        final Project project;
        final Look target;
        final Deque<int[]> open;
        final Map<Long, ChunkSnapshot> chunks = new HashMap<>();

        Survey(Project project, Look target) {
            this.project = project;
            this.target = target;
            open = new ArrayDeque<>(Marks.chunks(project.parcel));
        }
    }

    /** Lädt einen Bauplatz nach dem anderen. */
    private static final class Founding {
        final Town town;
        final World world;
        final Deque<Project> open;
        final CompletableFuture<Void> done = new CompletableFuture<>();
        boolean loading;

        Founding(Town town, World world, List<Project> projects) {
            this.town = town;
            this.world = world;
            open = new ArrayDeque<>(projects);
        }
    }

    /**
     * @param catalog alle Gebäudearten
     * @param looks   gewünschtes Aussehen aus dem Stadtentwurf, sonst ""
     * @param more    Zeichner für Wege, Laternen und Ähnliches
     */
    public WorksModule(JavaPlugin plugin, PlacedLogs logs, Dens dens, Catalog catalog, Grounds grounds, BiFunction<Town, Goal, String> looks,
                       List<Draftsman> more) {
        this.plugin = plugin;
        this.logs = logs;
        this.dens = dens;
        this.catalog = catalog;
        this.grounds = grounds;
        this.looks = looks;
        studio = new Studio(catalog, more);
        planner = new Planner(studio);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    /** Für {@link Catalog#only}: Was niemand zeichnen kann, soll auch niemand beschließen. */
    public boolean draws(Work work) {
        return studio.draws(work.id());
    }

    public void disable() {
        closed = true;
        task.cancel();
        all().forEach(project -> {
            if (project.yard != null) {
                project.yard.close();
            }
            if (project.pegs != null) {
                project.pegs.remove();
            }
        });
        releaseTickets();
        background.shutdown();
        try {
            if (!background.awaitTermination(CLOSE_SECONDS, TimeUnit.SECONDS)) {
                plugin.getLogger().warning("Der Siedlungsbau ist beim Beenden nicht fertig geworden, beim nächsten Start geht es weiter");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // --------------------------------------------------------------------- Works

    private Map<Integer, Project> projects(Town town) {
        return towns.computeIfAbsent(town.id(), id -> load(town));
    }

    /** Beim ersten Aufruf nach dem Start, ein paar kleine Dateien. */
    private Map<Integer, Project> load(Town town) {
        Map<Integer, Project> projects = new LinkedHashMap<>();
        try {
            for (Path file : Archive.of(town).deeds()) {
                try {
                    Deed deed = Deed.read(file);
                    Project project = new Project(town, deed.building());
                    project.deed = deed;
                    project.parcel = deed.parcel();
                    projects.put(deed.building(), project);
                } catch (IOException e) {
                    int number = Integer.parseInt(file.getFileName().toString().replace(".json", ""));
                    projects.put(number, new Project(town, number));
                    projects.get(number).broken = true;
                    plugin.getLogger().log(Level.WARNING, "Bau " + number + " von " + town.name() + " ist nicht lesbar und bleibt, wie er ist", e);
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Die Bauten von " + town.name() + " sind nicht lesbar", e);
        }
        return projects;
    }

    @Override
    public void aim(Town town, List<Goal> goals) {
        Map<Integer, Project> projects = projects(town);
        projects.values().forEach(project -> project.goal = null);
        for (Goal goal : goals) {
            projects.computeIfAbsent(goal.number(), number -> new Project(town, number)).goal = goal;
        }
        projects.values().stream().filter(project -> project.goal == null && project.pegs != null).forEach(this::pullPegs);
        // Beschlossen und wieder verworfen, bevor der erste Block lag
        projects.values().removeIf(project -> project.goal == null && project.deed == null && project.isIdle() && !project.broken);
    }

    @Override
    public Set<Integer> standing(Town town) {
        Set<Integer> standing = new HashSet<>();
        projects(town).forEach((number, project) -> {
            if (!project.isHopeless() && (project.deed == null || project.deed.isOurs())) {
                standing.add(number);
            }
        });
        return standing;
    }

    @Override
    public Optional<Parcel> finished(Town town, int building) {
        Project project = projects(town).get(building);
        return project != null && project.deed != null && project.deed.doing() == Deed.Doing.STEHT
            && !project.deed.target().ruin() && !project.torn && project.isIdle() && project.goal != null
            ? Optional.of(project.deed.parcel()) : Optional.empty();
    }

    @Override
    public Optional<Rooms> rooms(Town town, int building) {
        Project project = projects(town).get(building);
        World world = Bukkit.getWorld(town.world());
        if (project == null || project.deed == null || world == null || project.deed.rooms().isEmpty()) {
            return Optional.empty();
        }
        Furnishing rooms = project.deed.rooms();
        Parcel parcel = project.deed.parcel();
        return Optional.of(new Rooms(rooms.door() == null ? null : spot(world, parcel, rooms.door()), spots(world, parcel, rooms.beds()),
            spots(world, parcel, rooms.workplaces()), spots(world, parcel, rooms.stores())));
    }

    private static List<Location> spots(World world, Parcel parcel, List<Pos> places) {
        return places.stream().map(pos -> spot(world, parcel, pos)).toList();
    }

    private static Location spot(World world, Parcel parcel, Pos pos) {
        return new Location(world, parcel.x() + pos.x() + 0.5, parcel.floor() + pos.y(), parcel.z() + pos.z() + 0.5);
    }

    @Override
    public List<Site> sites(Town town) {
        List<Site> sites = new ArrayList<>();
        for (Project project : projects(town).values()) {
            boolean mine = project.deed == null || project.deed.isOurs();
            if (mine && project.goal != null && (project.yard != null || project.planning || project.wish().isPresent())) {
                sites.add(new Site(project.building, state(project), project.yard == null || project.mending ? 0 : project.yard.built(),
                    project.yard == null ? 0 : project.yard.present().size()));
            }
        }
        return sites;
    }

    private State state(Project project) {
        if (project.planning) {
            return State.BAUT;
        }
        if (project.yard == null) {
            boolean collecting = project.wish().filter(wish -> wish.share() > 0).isEmpty();
            return collecting && Bukkit.getCurrentTick() >= project.restUntil ? State.SAMMELT : State.RUHT;
        }
        if (Bukkit.getCurrentTick() < project.restUntil || !project.yard.isLoaded() || audience(project.yard) == Audience.RUHE) {
            return State.RUHT;
        }
        return project.yard.isWaiting() ? State.WARTET : State.BAUT;
    }

    /** Setzt jemand hier einen Block, hilft er beim Bauen und zieht nicht ein. */
    public boolean isHelping(Block block) {
        return towns.values().stream().flatMap(projects -> projects.values().stream()).anyMatch(project -> project.yard != null
            && project.town.world().equals(block.getWorld().getName()) && project.yard.plans(block));
    }

    @Override
    public boolean takeBack(Town town, int building) {
        Project project = projects(town).get(building);
        if (project == null || project.deed == null || project.deed.doing() == Doing.WEG) {
            return false;
        }
        if (project.deed.doing() != Doing.KOMMT_WEG) {
            project.deed = project.deed.doing(Doing.KOMMT_WEG);
            closeYard(project);
            // Sofort notieren, der Platz ist vielleicht nicht geladen
            save(town, project.deed);
        }
        return true;
    }

    @Override
    public CompletableFuture<Void> found(Town town, List<Goal> goals) {
        aim(town, goals);
        World world = Bukkit.getWorld(town.world());
        if (world == null) {
            return CompletableFuture.failedFuture(new IllegalStateException("Die Welt von " + town.name() + " ist nicht geladen"));
        }
        Founding founding = new Founding(town, world, goals.stream().filter(goal -> goal.stage() > 0)
            .map(goal -> projects(town).get(goal.number())).toList());
        foundings.add(founding);
        return founding.done;
    }

    // -------------------------------------------------------------------- Ablauf

    private List<Project> all() {
        return towns.values().stream().flatMap(projects -> projects.values().stream()).toList();
    }

    private void tick() {
        int now = Bukkit.getCurrentTick();
        List<Project> all = all();
        if (survey != null) {
            advance(survey);
        }
        List<Project> open = all.stream().filter(project -> project.yard != null).toList();
        // Leise bauen darf je Tick nur eine, damit der Server ruhig bleibt
        turn++;
        for (int i = 0; i < open.size(); i++) {
            work(open.get(i), i == turn % open.size(), now);
        }
        if (now % LOOK_AROUND == 0) {
            if (now >= ticketsUntil && foundings.isEmpty()) {
                releaseTickets();
            }
            foundings.removeIf(this::found);
            all.forEach(this::peg);
            assign(all, now);
        }
    }

    private void work(Project project, boolean mayRush, int now) {
        Yard yard = project.yard;
        if (now < project.restUntil) {
            return;
        }
        if (!yard.isLoaded()) {
            // Was schon steht, wird mit dem Chunk gespeichert. Später wird neu verglichen und weitergebaut
            closeYard(project);
            return;
        }
        if (project.goal == null && !project.mending && !yard.deed().isLeaving()) {
            // Daraus wird nichts mehr, etwa weil hier inzwischen gepflastert wird
            closeYard(project);
            return;
        }
        if (now % (5 * LOOK_AROUND) == 0 && !yard.deed().isLeaving()) {
            String trouble = trouble(yard);
            if (trouble != null) {
                yard.pause();
                rest(project, trouble);
                return;
            }
        }
        Audience audience = audience(yard);
        if ((audience == Audience.STILL || yard.deed().isLeaving()) && !mayRush) {
            return;
        }
        if (yard.tick(audience, project.share())) {
            finish(project);
        }
    }

    private static String trouble(Yard yard) {
        if (yard.isOverrun()) {
            return "Hier bauen jetzt Spieler";
        }
        return yard.decoration() == null ? null : "Hier hängt ein Bild oder steht ein Rüstungsständer";
    }

    private Audience audience(Yard yard) {
        Audience audience = Audience.of(nearest(yard.world(), yard.deed().parcel()), Audience.isNight(yard.world().getTime()));
        boolean founding = foundings.stream().anyMatch(each -> each.town.id().equals(yard.town().id()));
        return audience != Audience.STILL && founding ? Audience.EILIG : audience;
    }

    private static double nearest(World world, Parcel parcel) {
        double least = Double.POSITIVE_INFINITY;
        for (Player player : world.getPlayers()) {
            least = Math.min(least, Tract.distance(parcel, player.getLocation()));
        }
        return least;
    }

    private void rest(Project project, String trouble) {
        project.restUntil = Bukkit.getCurrentTick() + Project.RETRY;
        if (!trouble.equals(project.trouble)) {
            project.trouble = trouble;
            plugin.getLogger().info("Bau " + project.building + " in " + project.town.name() + " ruht: " + trouble);
        }
    }

    // ------------------------------------------------------------- Neue Baustellen

    /** Sucht die nächste Arbeit. Vermessen wird immer nur ein Platz. */
    private void assign(List<Project> all, int now) {
        if (survey != null || all.stream().anyMatch(project -> project.planning)) {
            return;
        }
        long busy = all.stream().filter(project -> project.yard != null).count();
        if (busy > YARDS) {
            return;
        }
        for (Project project : all) {
            if (project.isIdle() && now >= project.restUntil && isReachable(project) && open(project, busy < YARDS)) {
                return;
            }
        }
        inspect(all);
    }

    private boolean isReachable(Project project) {
        World world = Bukkit.getWorld(project.town.world());
        if (world == null || project.broken || project.deed == null && project.goal == null || project.parcel == null && !allot(project)) {
            return false;
        }
        return Marks.isLoaded(world, project.parcel);
    }

    /** Fragt nach einem Bauplatz. Ohne wird später wieder gefragt. */
    private boolean allot(Project project) {
        project.parcel = grounds.parcel(project.town, project.goal).orElse(null);
        if (project.parcel == null) {
            refuse(project, "Es gibt noch keinen Bauplatz");
            return false;
        }
        if (new Tract(project.parcel).extent() > Tract.LARGEST) {
            refuse(project, "Der Bauplatz ist zu groß");
            return false;
        }
        return true;
    }

    /**
     * Noch liegt kein Block, und hier geht es nicht. Der Platz wird frei, beim nächsten Versuch gibt es einen anderen. Ein Weg oder Laternen
     * ohne Platz sind nur eine Zahl zu viel, sonst plante der Ort sie immer wieder. Sie warten, bis ihr Platz frei ist.
     */
    private void refuse(Project project, String trouble) {
        pullPegs(project);
        if (project.goal != null && catalog.find(project.goal.work()).filter(work -> work.size() > 0).isPresent()) {
            grounds.giveUp(project.town, project.building);
            project.refused++;
        }
        project.parcel = null;
        rest(project, trouble);
    }

    /** Fängt an zu planen, wenn hier etwas zu tun ist. */
    private boolean open(Project project, boolean mayStart) {
        World world = Bukkit.getWorld(project.town.world());
        if (project.deed != null && project.deed.doing() == Doing.SPIELER) {
            return false;
        }
        if (project.deed != null && !project.checked) {
            project.checked = true;
            Map<Long, Integer> marks = Marks.read(plugin, world, project.town, project.building, project.parcel);
            project.torn = (project.deed.doing() == Doing.STEHT || project.deed.doing() == Doing.WEG)
                && marks.values().stream().anyMatch(mark -> mark != project.deed.mark());
        }
        if (project.deed != null && project.deed.isLeaving()) {
            if (project.deed.doing() == Doing.WEG && !project.torn) {
                return false;
            }
            Deed deed = project.deed;
            plan(project, Marks.read(plugin, world, project.town, project.building, project.parcel), () -> planner.undo(project.town, deed));
            return true;
        }
        Look.Wish wish = project.wish().filter(open -> open.share() > 0).orElse(null);
        if (wish == null || !mayStart && wish.share() < 1) {
            return false;
        }
        if (project.deed == null) {
            if (grounds.isTaken(project.town, project.building)) {
                refuse(project, "Hier wohnt ein Spieler");
                return false;
            }
            survey = new Survey(project, wish.look());
        } else {
            draw(project, wish.look(), Map.of());
        }
        project.planning = true;
        return true;
    }

    private void advance(Survey survey) {
        World world = Bukkit.getWorld(survey.project.town.world());
        int[] next = survey.open.poll();
        if (world == null || next != null && !world.isChunkLoaded(next[0], next[1])) {
            survey.project.planning = false;
            this.survey = null;
        } else if (next != null) {
            survey.chunks.put(Backup.chunkKey(next[0] << 4, next[1] << 4), world.getChunkAt(next[0], next[1]).getChunkSnapshot(false, false, false));
        } else {
            this.survey = null;
            if (Marks.isLoaded(world, survey.project.parcel)) {
                draw(survey.project, survey.target, survey.chunks);
            } else {
                survey.project.planning = false;
            }
        }
    }

    private void draw(Project project, Look target, Map<Long, ChunkSnapshot> chunks) {
        World world = Bukkit.getWorld(project.town.world());
        Map<Long, Integer> marks = Marks.read(plugin, world, project.town, project.building, project.parcel);
        List<Deed> others = projects(project.town).values().stream().filter(other -> other != project && other.deed != null)
            .map(other -> other.deed).toList();
        String work = project.deed == null ? project.goal.work() : project.deed.work();
        String look = project.deed == null ? looks.apply(project.town, project.goal) : project.deed.look();
        // Mehr als einer im Ort wäre nichts Besonderes mehr
        boolean mayDen = project.deed == null && others.stream().noneMatch(deed -> deed.den() && !deed.isLeaving())
            && dens.near(spot(world, project.parcel, new Pos(0, 1, 0)), Dens.SPACING).isEmpty();
        Request request = new Request(project.town, project.building, work, look, target, project.parcel, project.deed, chunks, marks, others, mayDen,
            world.getMinHeight(), world.getMaxHeight());
        plan(project, marks, () -> planner.build(request));
    }

    @FunctionalInterface
    private interface Planning {
        Design run() throws IOException, Planner.Unfit;
    }

    private void plan(Project project, Map<Long, Integer> marks, Planning planning) {
        project.planning = true;
        background.execute(() -> {
            Design design = null;
            Exception failure = null;
            try {
                design = planning.run();
            } catch (IOException | Planner.Unfit | RuntimeException e) {
                failure = e;
            }
            Design ready = design;
            Exception problem = failure;
            if (!closed && plugin.isEnabled()) {
                Bukkit.getScheduler().runTask(plugin, () -> begin(project, ready, marks, problem));
            }
        });
    }

    private void begin(Project project, Design design, Map<Long, Integer> marks, Exception problem) {
        project.planning = false;
        World world = Bukkit.getWorld(project.town.world());
        if (closed || world == null) {
            return;
        }
        if (problem != null) {
            if (!(problem instanceof Planner.Unfit)) {
                plugin.getLogger().log(Level.WARNING, "Bau " + project.building + " in " + project.town.name() + " lässt sich nicht planen", problem);
            }
            if (project.deed == null && problem instanceof Planner.Unfit) {
                // Auch ein Weg bekommt hier keine zweite Gelegenheit, dort steht etwas
                grounds.giveUp(project.town, project.building);
                refuse(project, problem.getMessage());
            } else {
                rest(project, String.valueOf(problem.getMessage()));
            }
            return;
        }
        if (project.deed != null && project.deed.doing() == Doing.KOMMT_WEG && !design.deed().isLeaving()) {
            // Inzwischen soll er weg. Der Plan hat aber schon einen neuen Zustand notiert, auch der gehört zurückgenommen
            project.deed = design.deed().doing(Doing.KOMMT_WEG);
            save(project.town, project.deed);
            return;
        }
        project.deed = design.deed();
        project.yard = new Yard(plugin, logs, world, design, marks);
        project.trouble = null;
        project.refused = 0;
        if (project.deed.isLeaving()) {
            report(world, project.deed);
        }
        pullPegs(project);
    }

    private void finish(Project project) {
        Yard yard = project.yard;
        Deed deed = yard.deed();
        boolean mended = project.mending;
        closeYard(project);
        if (mended) {
            return;
        }
        project.deed = deed.doing(deed.isLeaving() ? Doing.WEG : Doing.STEHT);
        project.torn = false;
        project.checked = true;
        Marks.write(plugin, yard.world(), project.town, project.building, deed.parcel(), project.deed.mark());
        save(project.town, project.deed);
        report(yard.world(), project.deed);
    }

    /** Nur wo der Ort selbst wirtschaftet, treffen sich abends welche zum Pokern. */
    private void report(World world, Deed deed) {
        Parcel parcel = deed.parcel();
        dens.forget(world, table -> parcel.owns(table.x(), table.z()));
        Den den = deed.isOurs() ? deed.states().getLast().den() : null;
        if (den != null) {
            dens.remember(world, den.moved(parcel.x(), parcel.floor(), parcel.z()));
        }
    }

    private void closeYard(Project project) {
        if (project.yard != null) {
            project.yard.close();
            project.yard = null;
            project.mending = false;
        }
    }

    private void save(Town town, Deed deed) {
        background.execute(() -> {
            try {
                deed.write(Archive.of(town).deed(deed.building()));
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Bau " + deed.building() + " in " + town.name() + " lässt sich nicht speichern", e);
            }
        });
    }

    // ------------------------------------------------------------------- Pflöcke

    private void peg(Project project) {
        boolean wanted = project.deed == null && !project.broken && project.isIdle() && project.goal != null && project.goal.stage() == 0
            && project.goal.share() == 0;
        if (!wanted) {
            pullPegs(project);
            return;
        }
        World world = Bukkit.getWorld(project.town.world());
        if (Bukkit.getCurrentTick() < project.restUntil || project.pegs != null && project.pegs.isStanding() || !isReachable(project)
            || nearest(world, project.parcel) < PEG_SIGHT) {
            return;
        }
        pullPegs(project);
        project.pegs = new Pegs(world, project.parcel);
        project.pegs.place();
    }

    private void pullPegs(Project project) {
        if (project.pegs != null) {
            project.pegs.remove();
            project.pegs = null;
        }
    }

    // --------------------------------------------------------------- Instandhalten

    /** Höchstens ein Bau je Ort und Dorftag, der Reihe nach. */
    private void inspect(List<Project> all) {
        for (Project project : all) {
            World world = Bukkit.getWorld(project.town.world());
            if (world == null) {
                continue;
            }
            long day = world.getFullTime() / DAY;
            Long last = inspected.get(project.town.id());
            if (last == null || last < day) {
                inspected.put(project.town.id(), day);
                List<Project> standing = all.stream().filter(other -> other.town.id().equals(project.town.id()) && other.isIdle() && other.checked
                    && other.deed != null && other.deed.doing() == Doing.STEHT && other.goal != null && Marks.isLoaded(world, other.parcel))
                    .sorted(Comparator.comparingInt(other -> other.building)).toList();
                if (last != null && !standing.isEmpty()) {
                    // Ein großer Schaden geht vor, bis er behoben ist
                    inspect(standing.stream().filter(other -> other.damaged).findFirst()
                        .orElseGet(() -> standing.get((int) Math.floorMod(day, (long) standing.size()))));
                    return;
                }
            }
        }
    }

    private void inspect(Project project) {
        project.planning = true;
        Deed deed = project.deed;
        background.execute(() -> {
            try {
                Design design = planner.inspect(project.town, deed);
                if (!closed && plugin.isEnabled()) {
                    Bukkit.getScheduler().runTask(plugin, () -> mend(project, design));
                }
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Bau " + project.building + " in " + project.town.name() + " lässt sich nicht nachsehen", e);
                Bukkit.getScheduler().runTask(plugin, () -> project.planning = false);
            }
        });
    }

    private void mend(Project project, Design design) {
        project.planning = false;
        World world = Bukkit.getWorld(project.town.world());
        if (closed || world == null || project.deed != design.deed() || !Marks.isLoaded(world, project.parcel)) {
            return;
        }
        // Wo ein Tor über der Straße steht, hat kein Spieler das Pflaster geändert
        List<Parcel> above = studio.needsVirginSoil(project.deed.work()) ? List.of() : projects(project.town).values().stream()
            .map(other -> other.deed).filter(other -> other != null && !other.isLeaving() && studio.needsVirginSoil(other.work())).map(Deed::parcel)
            .toList();
        Upkeep.Survey survey = new Yard(plugin, logs, world, design, Map.of()).survey(above);
        project.damaged = survey.isMore();
        if (survey.belongsToPlayers()) {
            project.deed = project.deed.doing(Doing.SPIELER);
            save(project.town, project.deed);
            report(world, project.deed);
            plugin.getLogger().info("Bau " + project.building + " in " + project.town.name() + " gehört jetzt Spielern, so viel haben sie umgebaut");
        } else if (!survey.missing().isEmpty()) {
            project.mending = true;
            project.yard = new Yard(plugin, logs, world, design.mending(survey.today()), Map.of());
        }
    }

    // ------------------------------------------------------------ Gründung, Feierabend

    /** Liefert true, sobald alles steht. */
    private boolean found(Founding founding) {
        Project next = founding.open.peek();
        while (next != null && (next.goal == null || Bukkit.getCurrentTick() < next.restUntil && next.yard == null
            || next.isIdle() && next.wish().filter(wish -> wish.share() > 0).isEmpty())) {
            founding.open.poll();
            founding.loading = false;
            releaseTickets();
            next = founding.open.peek();
        }
        if (next == null) {
            founding.done.complete(null);
            return true;
        }
        if (founding.loading || next.parcel == null && !allot(next)) {
            return false;
        }
        founding.loading = true;
        Parcel parcel = next.parcel;
        // Erst laden, dann festhalten: Festhalten allein lädt sofort und hält den Server an
        CompletableFuture.allOf(Marks.chunks(parcel).stream().map(chunk -> founding.world.getChunkAtAsync(chunk[0], chunk[1]))
            .toArray(CompletableFuture[]::new)).thenRun(() -> {
                if (!closed) {
                    hold(founding.world, parcel);
                }
            });
        return false;
    }

    /** Der Letzte geht: Was heute noch werden soll, wird leise fertig, solange die Welt noch läuft. */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (Bukkit.getOnlinePlayers().stream().anyMatch(player -> !player.equals(event.getPlayer()))) {
            return;
        }
        ticketsUntil = Bukkit.getCurrentTick() + EVENING_TICKS;
        for (Project project : all()) {
            World world = Bukkit.getWorld(project.town.world());
            if (world != null && project.parcel != null && project.wish().isPresent() && Marks.isLoaded(world, project.parcel)) {
                hold(world, project.parcel);
            }
        }
    }

    private void hold(World world, Parcel parcel) {
        for (int[] chunk : Marks.chunks(parcel)) {
            if (tickets.add(new Ticket(world, chunk[0], chunk[1]))) {
                world.addPluginChunkTicket(chunk[0], chunk[1], plugin);
            }
        }
    }

    private void releaseTickets() {
        tickets.forEach(ticket -> ticket.world.removePluginChunkTicket(ticket.x, ticket.z, plugin));
        tickets.clear();
    }

    // ------------------------------------------------------------------ Bewohner

    /** Damit Bewohner im Auftrag bauen können, siehe {@link Action.Build}. */
    public Labour labour() {
        return new Labour() {
            @Override
            public Set<Skill> skills() {
                return Set.of(Skill.BUILD);
            }

            @Override
            public List<Location> sites() {
                return all().stream().filter(project -> project.yard != null).map(WorksModule.this::place)
                    .filter(Objects::nonNull).map(BuildAct.Place::gate).toList();
            }

            @Override
            public Body.Act begin(Action action, Resident resident) {
                Project project = action instanceof Action.Build(String site) ? project(site) : null;
                return project == null ? null : new BuildAct(() -> place(project), resident.hand());
            }
        };
    }

    private Project project(String site) {
        return all().stream().filter(project -> project.town.building(site) == project.building).findFirst().orElse(null);
    }

    /** null, wenn es dort nichts mehr zu tun gibt, weil der Bau nicht mehr dem Ort gehört. */
    private BuildAct.Place place(Project project) {
        World world = Bukkit.getWorld(project.town.world());
        if (world == null || project.parcel == null || project.deed != null && !project.deed.isOurs()) {
            return null;
        }
        Tract tract = new Tract(project.parcel);
        Location gate = spot(world, project.parcel, new Pos(tract.gateX(), 1, tract.gateZ()));
        boolean finished = project.isIdle() && project.wish().isEmpty();
        return new BuildAct.Place(project.yard, gate, finished);
    }
}
