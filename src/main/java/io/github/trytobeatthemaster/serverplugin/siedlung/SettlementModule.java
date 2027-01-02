package io.github.trytobeatthemaster.serverplugin.siedlung;

import io.github.trytobeatthemaster.serverplugin.SurvivalWorld;
import io.github.trytobeatthemaster.serverplugin.bewohner.Actor;
import io.github.trytobeatthemaster.serverplugin.bewohner.BewohnerModule;
import io.github.trytobeatthemaster.serverplugin.bewohner.Labour;
import io.github.trytobeatthemaster.serverplugin.bewohner.Residents;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Mind;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Point;
import io.github.trytobeatthemaster.serverplugin.bewohner.verstand.Section;
import io.github.trytobeatthemaster.serverplugin.geld.Purse;
import io.github.trytobeatthemaster.serverplugin.hausbau.Style;
import io.github.trytobeatthemaster.serverplugin.ki.AiPlanner;
import io.github.trytobeatthemaster.serverplugin.siedlung.entwurf.Drafts;
import io.github.trytobeatthemaster.serverplugin.siedlung.lager.Depot;
import io.github.trytobeatthemaster.serverplugin.siedlung.lager.Helpers;
import io.github.trytobeatthemaster.serverplugin.siedlung.leute.Inhabitants;
import io.github.trytobeatthemaster.serverplugin.siedlung.leute.Townspeople;
import io.github.trytobeatthemaster.serverplugin.siedlung.planer.PlanRules;
import io.github.trytobeatthemaster.serverplugin.siedlung.planer.Situation;
import io.github.trytobeatthemaster.serverplugin.siedlung.rat.Helping;
import io.github.trytobeatthemaster.serverplugin.siedlung.rat.NoticeBoard;
import io.github.trytobeatthemaster.serverplugin.siedlung.rat.SettlementCommand;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Bulletin;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Catalog;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Change;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Citizen;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Folk;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Founding;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Goal;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Nature;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Outside;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Realm;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Settlement;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Spot;
import io.github.trytobeatthemaster.serverplugin.siedlung.regeln.Terrain;
import io.github.trytobeatthemaster.serverplugin.siedlung.sammeln.Gathering;
import io.github.trytobeatthemaster.serverplugin.wald.Woodland;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Lässt Orte von selbst wachsen. Ihre Pläne kommen mit der Karte in den Ordner {@code siedlung/orte}, ohne sie passiert nichts. Jeden
 * Morgen wird ein Tag gerechnet und sofort gespeichert, danach zieht die Welt bis zum Abend nach.
 */
public final class SettlementModule implements Listener {

    private static final Set<SpawnReason> UNBIDDEN = Set.of(SpawnReason.NATURAL, SpawnReason.VILLAGE_INVASION, SpawnReason.PATROL);
    private static final int TICKS = 20;
    /** So weit weg muss jeder sein, wenn ein Ort von selbst gegründet wird */
    private static final double ALONE = 160;
    /** Geht niemand weg, entsteht der Ort nach so vielen Sekunden vor aller Augen. Sonst fehlte er den ganzen Abend */
    private static final int PATIENCE = 120;
    private static final int SAVE_SECONDS = 300;
    /** Nach der Gründung bleiben höchstens so lange Chunks geladen, bis alles steht */
    private static final int RETRY_SECONDS = 30;

    /** Alles, was an einem bestimmten {@link Residents} hängt. Schaltet jemand die Bewohner ab, ruhen auch die Orte. */
    private final class Life {
        final Residents residents;
        final Townspeople people;
        final Pulse pulse;
        final Surroundings surroundings;
        final Inhabitants inhabitants;
        final Helping helping;
        final Map<String, NoticeBoard> boards = new HashMap<>();
        /** Alle Gedächtnisse sind da */
        boolean ready;
        int waited;

        Life(Residents residents) {
            this.residents = residents;
            people = new Townspeople(residents.minds(), residents.chronicle(), residents.clock(), () -> bell);
            Realm realm = new Realm(book.state, catalog);
            surroundings = new Surroundings(residents, people);
            pulse = new Pulse(book, realm, people, surroundings, id -> works.standing(towns.get(id).town()));
            inhabitants = new Inhabitants(residents, works, realm, towns, key, logger, gathering);
            helping = new Helping(residents.real(), purse, pulse, new Helpers(book.helpers), works, survey, key, () -> ledger.save(book, false));
            Bukkit.getPluginManager().registerEvents(inhabitants, plugin);
        }

        /** Holt alle Bürger ins Gedächtnis. Ohne sie würde der Ort glauben, sie seien fort. */
        void gather() {
            waited = 0;
            List<CompletableFuture<Optional<Mind>>> all = towns.values().stream().flatMap(town -> town.settlement().citizens().stream()
                .map(citizen -> residents.minds().keep(citizen.id(), town.id()))).toList();
            CompletableFuture.allOf(all.toArray(CompletableFuture[]::new)).whenComplete((done, problem) -> {
                if (life != this) {
                    return;
                }
                if (problem != null) {
                    logger.log(Level.WARNING, "Nicht alle Bürger ließen sich laden, die Orte warten", problem);
                    return;
                }
                long lost = all.stream().filter(mind -> mind.join().isEmpty()).count();
                if (lost > 0) {
                    logger.warning(lost + " Bürger gibt es nicht mehr, ihre Orte merken es beim nächsten Rechnen");
                }
                ready = true;
                towns.values().forEach(inhabitants::rename);
            });
        }

        NoticeBoard board(Township town) {
            return boards.computeIfAbsent(town.id(), id -> new NoticeBoard(pulse.realm(), people, pulse::shown, key,
                () -> drafts.get(id).plan().history().latest()));
        }

        void close() {
            HandlerList.unregisterAll(inhabitants);
            inhabitants.close();
            gathering.cancel();
            helping.close();
            boards.values().forEach(NoticeBoard::clear);
        }
    }

    /** Was die Rechnung von der Welt sieht. */
    private final class Surroundings implements Outside {
        private final Residents residents;
        private final Folk folk;
        private final Set<String> known;

        Surroundings(Residents residents, Folk folk) {
            this.residents = residents;
            this.folk = folk;
            known = Stream.of(Bukkit.getOfflinePlayers()).map(OfflinePlayer::getName).filter(Objects::nonNull).collect(Collectors.toSet());
        }

        @Override
        public boolean open() {
            return SurvivalWorld.isOpen();
        }

        @Override
        public boolean visited(String place) {
            return book.page(place).visited || !present(place).isEmpty();
        }

        @Override
        public Terrain terrain(String place) {
            return survey.terrain(towns.get(place).town());
        }

        @Override
        public Folk folk() {
            return folk;
        }

        @Override
        public Set<String> players() {
            Bukkit.getOnlinePlayers().forEach(player -> known.add(player.getName()));
            return Set.copyOf(known);
        }

        @Override
        public List<Actor> present(String place) {
            Township town = towns.get(place);
            return Bukkit.getOnlinePlayers().stream().filter(town::visitedBy).map(residents.real()::actor).flatMap(Optional::stream).toList();
        }
    }

    /** Ein Ort, dessen Plan mit der Karte kam. */
    private record Draft(Town town, Drafts.Plan plan) {
    }

    private static final String BUSY = "Es läuft schon eine Stadtplanung.";
    private static final int ATTEMPTS = 30;
    private static final int BETWEEN_ATTEMPTS = 40;
    private final AiPlanner planner;
    private volatile boolean closed;
    private final Map<String, CompletableFuture<String>> pending = new ConcurrentHashMap<>();
    private final JavaPlugin plugin;
    private final Logger logger;
    private final Survey survey;
    private final Works works;
    private final BewohnerModule dwellers;
    private final Purse purse;
    private final Catalog catalog;
    private final Path folder;
    private final NamespacedKey key;
    private final Ledger ledger;
    private Ledger.Book book;
    /** null, solange gerechnet werden darf */
    private String blocked;
    private final Map<String, Draft> drafts = new LinkedHashMap<>();
    private final Map<String, Township> towns = new LinkedHashMap<>();
    private final Map<String, Depot> depots = new HashMap<>();
    /** Orte, deren Anfang gerade gebaut wird */
    private final Set<String> raising = new HashSet<>();
    /** Mit so vielen Zielen wurde der Anfang eines Orts zuletzt gebaut */
    private final Map<String, Integer> founded = new HashMap<>();
    private final Set<String> founding = new HashSet<>();
    /** So viele Sekunden wartet ein Ort schon darauf, dass niemand zusieht */
    private final Map<String, Integer> waited = new HashMap<>();
    /** Wer weiß, dass hier gerade ein Ort entsteht */
    private final Map<String, Set<UUID>> told = new HashMap<>();
    private final Map<String, List<String>> notes = new LinkedHashMap<>();
    /** Glocke des Orts, um den es gerade geht */
    private Point bell = new Point(0, 64, 0);
    private Life life;
    private BukkitTask task;
    private BukkitTask searches;
    private Gathering gathering;
    private int seconds;
    private boolean dirty;

    /**
     * @param building Hände für die Baustellen, {@link Labour#NONE} solange niemand wirklich Blöcke setzt
     * @param catalog  alles, was gebaut werden kann
     */
    public SettlementModule(JavaPlugin plugin, Survey survey, Works works, Labour building, Catalog catalog, BewohnerModule dwellers,
                            Purse purse, Woodland woodland, AiPlanner planner) {
        this.planner = planner;
        this.plugin = plugin;
        this.survey = survey;
        this.works = works;
        this.catalog = catalog;
        this.dwellers = dwellers;
        this.purse = purse;
        logger = plugin.getLogger();
        folder = plugin.getDataFolder().toPath().resolve("siedlung");
        key = new NamespacedKey(plugin, "siedlung");
        ledger = new Ledger(folder, logger);
        SettlementCommand command = new SettlementCommand(this);
        plugin.getCommand("siedlung").setExecutor(command);
        plugin.getCommand("siedlung").setTabCompleter(command);
        if (!plugin.getConfig().getBoolean("siedlungen.aktiv", true)) {
            blocked = "Die Orte sind in der config.yml abgeschaltet.";
            return;
        }
        gathering = new Gathering(plugin, survey, works, woodland);
        dwellers.setLabour(Inhabitants.labour(gathering).and(building));
        Ledger.Loaded loaded = ledger.load();
        book = loaded.book() == null ? new Ledger.Book() : loaded.book();
        if (loaded.problem() != null) {
            logger.severe("Stand der Siedlungen: " + loaded.problem() + (loaded.book() == null ? "" : ". Es gilt der Stand vom Tag davor"));
        }
        if (loaded.blocked()) {
            blocked = "Der Stand der Orte ist nicht lesbar, sie ruhen. Eine gute stand.json nach " + folder + " legen, die mit"
                + " stand-kaputt im Namen löschen und neu starten.";
            logger.severe(blocked);
            return;
        }
        read();
        towns.values().forEach(gathering::open);
        if (!drafts.isEmpty()) {
            Warmup.start(ledger, logger);
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, TICKS, TICKS);
        searches = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (life != null && life.ready && life.residents == dwellers.residents() && blocked == null && !life.pulse.resting()) {
                gathering.tick(towns.values(), life.residents, book.state.lastDay(), town -> Section.workTime((int) town.world().getTime()));
            }
        }, 1, 1);
    }

    // --------------------------------------------------------------- Pläne

    private void read() {
        Path places = folder.resolve("orte");
        if (!Files.isDirectory(places)) {
            return;
        }
        try (Stream<Path> all = Files.list(places)) {
            for (Path place : all.filter(Files::isDirectory).sorted().toList()) {
                read(place);
            }
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Pläne der Orte nicht lesbar", e);
        }
        for (Settlement settlement : book.state.places()) {
            if (!towns.containsKey(settlement.id())) {
                blocked = "Zu " + settlement.name() + " fehlt der Plan im Ordner orte/" + settlement.id() + ", alle Orte ruhen.";
                logger.severe(blocked);
            }
        }
    }

    private void read(Path place) {
        String id = place.getFileName().toString();
        Settlement settlement = book.state.find(id);
        Set<String> players = Stream.of(Bukkit.getOfflinePlayers()).map(OfflinePlayer::getName).filter(Objects::nonNull)
            .map(name -> name.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        Drafts.Loaded loaded = Drafts.load(place, catalog, settlement == null ? Set.of() : settlement.begun(), players);
        notes.put(id, loaded.notes());
        loaded.notes().forEach(note -> logger.warning("Ort " + id + ": " + note));
        Drafts.Plan plan = loaded.plan().orElse(null);
        if (plan == null) {
            return;
        }
        Style style = Style.byId(plan.style()).orElse(Style.values()[0]);
        Town town = new Town(id, plan.name(), SurvivalWorld.world().getName(), plan.layout().bellX(), plan.layout().bellZ(), style,
            place);
        drafts.put(id, new Draft(town, plan));
        survey.open(town, plan);
        if (settlement != null) {
            if (!settlement.plan().equals(plan.town().plan())) {
                settlement.restorePlan(plan.town().plan());
            }
            towns.put(id, new Township(town, settlement, book.page(id)));
            // Lädt nur, was noch nie vermessen wurde. Ohne ganze Karte ruht der Ort, das Warum steht in survey.problems
            survey.prepare(town);
        }
    }

    // ----------------------------------------------------------------- Takt

    private void tick() {
        Residents residents = dwellers.residents();
        if (life != null && life.residents != residents) {
            life.close();
            life = null;
        }
        if (blocked != null || residents == null) {
            return;
        }
        if (life == null) {
            life = new Life(residents);
            life.gather();
        }
        if (!life.ready) {
            if (++life.waited >= RETRY_SECONDS) {
                life.gather();
            }
            return;
        }
        guard(this::beat);
    }

    private void guard(Runnable work) {
        try {
            work.run();
        } catch (RuntimeException e) {
            // Lieber anhalten als einen halb gerechneten Tag speichern
            blocked = "Beim Rechnen gab es einen Fehler, die Orte ruhen bis zum Neustart. Er steht im Server-Log.";
            logger.log(Level.SEVERE, blocked, e);
        }
    }

    /** Der Rest dieser Sekunde kommt ein paar Ticks später, damit nie alles in einen einzigen fällt. */
    private void later(int ticks, Runnable work) {
        Life now = life;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // Wurden die Bewohner inzwischen abgeschaltet, gehört der Rest niemandem mehr
            if (life == now && now.residents == dwellers.residents() && blocked == null) {
                guard(work);
            }
        }, ticks);
    }

    private void beat() {
        seconds++;
        World world = SurvivalWorld.world();
        int dayTime = (int) world.getTime();
        drafts.values().stream().filter(draft -> !towns.containsKey(draft.town().id())).toList().forEach(this::foundAlone);
        if (towns.isEmpty()) {
            return;
        }
        towns.values().forEach(town -> town.page().visited |= Bukkit.getOnlinePlayers().stream().anyMatch(player ->
            town.visitedBy(player) && life.residents.real().actor(player).isPresent()));
        if (towns.values().stream().allMatch(town -> survey.isReady(town.town()))) {
            aimBell(towns.values().iterator().next());
            int before = book.state.lastDay();
            reckoned(life.pulse.tick(life.residents.clock().time(), dayTime));
            if (book.state.lastDay() > before) {
                morning(List.copyOf(towns.values()), book.state.lastDay());
            }
        }
        later(3, () -> towns.values().forEach(this::aim));
        later(6, () -> towns.values().forEach(this::show));
        later(9, () -> towns.values().forEach(town ->
            dirty |= life.inhabitants.tick(town, Bukkit.getCurrentTick(), dayTime, depot(town).standing())));
        later(12, () -> {
            life.helping.tick();
            if (dirty || seconds % SAVE_SECONDS == 0) {
                dirty = false;
                ledger.save(book, false);
            }
        });
    }

    // ---------------------------------------------------------- Stadtplanung

    /** Jeder Ort kommt einmal an die Reihe. Nach dem nächsten Tag verfällt der Rest. */
    private void morning(List<Township> waiting, int day) {
        for (int i = 0; i < waiting.size() && book.state.lastDay() == day; i++) {
            if (plan(waiting.get(i), false, waiting.subList(i + 1, waiting.size())) == null) {
                return;
            }
        }
    }

    public String plan(Township town) {
        String problem = plan(town, true, List.of());
        return problem != null ? problem : "Die Leute beraten. Das Ergebnis steht unter /siedlung stand.";
    }

    private String paused(Township town) {
        if (closed || problem() != null || life.residents != dwellers.residents() || life.pulse.resting()
            || !town.settlement().grows() || Bulletin.waitsForVisit(town.settlement()) && !town.page().visited) {
            return "Der Ort ruht gerade.";
        }
        return !life.residents.real().anyone() ? "Gerade spielt niemand in Survival." : null;
    }

    private String plan(Township town, boolean manual, List<Township> waiting) {
        try {
            String place = town.town().world() + "/" + town.id();
            String problem = planner.problem(place, manual);
            if (problem == null) {
                problem = paused(town);
            }
            if (problem == null && !survey.isReady(town.town())) {
                problem = "Das Gelände wird gerade vermessen, gleich noch einmal versuchen.";
            }
            if (problem == null && pending.containsKey(town.id())) {
                problem = BUSY;
            }
            if (problem != null) {
                return problem;
            }
            Situation morning = situation(town);
            Life now = life;
            int started = planner.generation();
            if (!planner.start()) {
                return BUSY;
            }
            String name = town.town().name();
            Thread.ofVirtual().start(() -> {
                AiPlanner.Answer answer = planner.ask(place, manual, started, morning);
                if (closed) {
                    logPlan(name, "Karte geschlossen.", answer.cost());
                    return;
                }
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (closed || life != now || started != planner.generation()) {
                        logPlan(name, "Planung inzwischen ausgeschaltet.", answer.cost());
                        return;
                    }
                    settle(town, answer.judge()).thenAccept(result -> {
                        logPlan(name, result, answer.cost());
                        if (!closed && life == now && started == planner.generation()) {
                            morning(waiting, morning.day());
                        }
                    });
                });
            });
            return null;
        } catch (RuntimeException | LinkageError e) {
            return record(town, "Stadtplanung nicht verfügbar (" + e.getClass().getSimpleName() + ").");
        }
    }

    private void logPlan(String name, String result, double cost) {
        logger.info(String.format(Locale.GERMANY, "Stadtplanung %s, %s (%.6f USD)", name, result.replaceAll("\\p{Cntrl}", " "), cost));
    }

    private Set<String> playerNames() {
        return life.surroundings.players().stream().map(name -> name.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
    }

    public Situation situation(Township town) {
        return Situation.capture(life.pulse.realm(), town.settlement(), drafts.get(town.id()).plan(), survey.land(town.town()), playerNames());
    }

    /**
     * Prüft einen Vorschlag gegen den Stand von jetzt und übernimmt ihn. Ändert sich dabei etwas am Ort, prüft er ihn noch einmal:
     * In einem belebten Ort setzt ständig jemand einen Block, und jedes Mal wird neu vermessen.
     *
     * @param judge läuft im Hintergrund
     */
    public CompletableFuture<String> settle(Township town, Function<Situation, PlanRules.Result> judge) {
        CompletableFuture<String> done = new CompletableFuture<>();
        if (closed || life == null || towns.get(town.id()) != town) {
            done.complete("Ort inzwischen geschlossen.");
        } else if (pending.putIfAbsent(town.id(), done) != null) {
            return CompletableFuture.completedFuture(record(town, BUSY));
        } else {
            done.whenComplete((status, failure) -> pending.remove(town.id(), done));
            settle(new Attempt(town, judge, life, planner.generation(), done), ATTEMPTS);
        }
        return done;
    }

    private record Attempt(Township town, Function<Situation, PlanRules.Result> judge, Life life, int generation,
                           CompletableFuture<String> done) {
    }

    private void settle(Attempt attempt, int left) {
        Township town = attempt.town();
        if (isOver(attempt)) {
            return;
        }
        String problem = paused(town);
        if (problem != null) {
            attempt.done().complete(record(town, problem));
            return;
        }
        if (left == 0) {
            attempt.done().complete(record(town, "Am Ort ändert sich gerade zu viel, es bleibt beim alten Plan."));
            return;
        }
        if (!survey.isReady(town.town())) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> settle(attempt, left - 1), BETWEEN_ATTEMPTS);
            return;
        }
        Situation fresh = situation(town);
        CompletableFuture.supplyAsync(() -> attempt.judge().apply(fresh), command -> Thread.ofVirtual().start(command))
            .thenCompose(result -> result.next() == null ? CompletableFuture.completedFuture(new Checked(result, null))
                : ledger.prepare(town.town().folder(), result.encoded()).thenApply(prepared -> new Checked(result, prepared)))
            .whenComplete((checked, failure) -> {
                if (!closed) {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (isOver(attempt)) {
                            return;
                        }
                        if (failure != null) {
                            attempt.done().complete(record(town, "Plan konnte nicht gesichert werden."));
                        } else if (checked.prepared() == null) {
                            attempt.done().complete(record(town, checked.result().status()));
                        } else if (paused(town) != null || isOutdated(town, fresh)) {
                            settle(attempt, left - 1);
                        } else {
                            attempt.done().complete(install(town, checked.result(), checked.prepared()));
                        }
                    });
                }
            });
    }

    /** @param prepared null, wenn nichts zu übernehmen ist */
    private record Checked(PlanRules.Result result, Drafts.Prepared prepared) {
    }

    private boolean isOver(Attempt attempt) {
        if (closed || life != attempt.life() || planner.generation() != attempt.generation()) {
            attempt.done().complete("Planung unterbrochen.");
        }
        return attempt.done().isDone();
    }

    private boolean isOutdated(Township town, Situation seen) {
        return !survey.isReady(town.town()) || survey.terrain(town.town()) != seen.land().terrain()
            || !seen.current(life.pulse.realm(), town.settlement(), drafts.get(town.id()).plan(), playerNames());
    }

    private String install(Township town, PlanRules.Result result, Drafts.Prepared prepared) {
        try {
            prepared.install();
        } catch (IOException | RuntimeException e) {
            return record(town, "Plan konnte nicht gesichert werden.");
        }
        town.settlement().restorePlan(result.next().town().plan());
        drafts.put(town.id(), new Draft(town.town(), result.next()));
        survey.open(town.town(), result.next());
        return record(town, result.status());
    }

    private String record(Township town, String status) {
        town.page().planning = Instant.now().truncatedTo(ChronoUnit.SECONDS) + " " + status;
        dirty = true;
        return status;
    }

    private void aimBell(Township town) {
        Location place = town.bell();
        bell = new Point(town.town().x(), place == null ? bell.y() : place.getBlockY(), town.town().z());
    }

    private void reckoned(List<Change> changes) {
        if (!changes.isEmpty()) {
            towns.values().forEach(life.inhabitants::rename);
            life.people.save();
            ledger.save(book, true);
        }
    }

    private void aim(Township town) {
        if (survey.isReady(town.town())) {
            works.aim(town.town(), survey.withPaths(town.town(), life.pulse.goals(town.id())));
        }
        raise(town);
    }

    private Depot depot(Township town) {
        return depots.computeIfAbsent(town.id(), id -> new Depot(key));
    }

    private void show(Township town) {
        Depot depot = depot(town);
        Location place = depot.place(town, works);
        if (place == null) {
            depot.clear();
        } else {
            depot.show(town, place, life.helping.hasSite(town));
        }
        if (town.page().board == null) {
            town.page().board = Depot.search(town, 2, 9, 1, 1);
        }
        life.board(town).show(town, Depot.resolve(town, town.page().board));
    }

    // ------------------------------------------------------------- Gründung

    /** Am liebsten, wenn niemand in der Nähe ist. Der Startpunkt der Karte liegt aber im Ort, ewig kann er nicht warten. */
    private void foundAlone(Draft draft) {
        Town town = draft.town();
        if (near(town).isEmpty() || waited.merge(town.id(), 1, Integer::sum) > PATIENCE) {
            found(town.id());
        }
    }

    private static List<Player> near(Town town) {
        return Bukkit.getWorld(town.world()).getPlayers().stream()
            .filter(player -> Math.hypot(player.getX() - town.x(), player.getZ() - town.z()) < ALONE).toList();
    }

    /** Wer dabei ist, soll wissen, warum um ihn herum Häuser wachsen. */
    private void explain(Town town) {
        Set<UUID> known = told.computeIfAbsent(town.id(), id -> new HashSet<>());
        near(town).stream().filter(player -> known.add(player.getUniqueId())).forEach(player -> player.sendMessage(
            Component.text(town.name() + " entsteht gerade. In ein paar Minuten steht der Anfang.", NamedTextColor.GOLD)));
    }

    private void announce(Town town) {
        told.getOrDefault(town.id(), Set.of()).stream().map(Bukkit::getPlayer).filter(Objects::nonNull).forEach(player ->
            player.sendMessage(Component.text("Der Anfang von " + town.name() + " steht. Alles Weitere bauen die Leute dort selbst.",
                NamedTextColor.GREEN)));
        told.remove(town.id());
    }

    /** @return ein Satz, was jetzt geschieht */
    public String found(String id) {
        Draft draft = drafts.get(id);
        if (draft == null) {
            return "Für „" + id + "“ gibt es keinen Plan. Bekannt: " + String.join(", ", drafts.keySet());
        }
        if (towns.containsKey(id)) {
            return draft.town().name() + " gibt es schon.";
        }
        if (life == null || !life.ready) {
            return blocked != null ? blocked : "Dafür müssen die Bewohner an sein: /bewohner an";
        }
        if (!founding.add(id)) {
            return draft.town().name() + " wird gerade vermessen.";
        }
        Life now = life;
        survey.prepare(draft.town()).whenComplete((done, problem) -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (problem != null) {
                logger.log(Level.SEVERE, draft.town().name() + " ließ sich nicht vermessen", problem);
            } else if (life == now && !towns.containsKey(id)) {
                start(draft);
            }
            founding.remove(id);
        }));
        return draft.town().name() + " wird vermessen und dann gegründet.";
    }

    private void start(Draft draft) {
        Town town = draft.town();
        try {
            Drafts.freeze(town.folder(), draft.plan());
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Der Plan von " + town.name() + " ließ sich nicht festhalten, deshalb keine Gründung", e);
            return;
        }
        int day = Math.max(0, book.state.lastDay());
        boolean harbour = draft.plan().town().plan().lots().stream().anyMatch(lot -> lot.spot() == Spot.WASSERKANTE);
        Settlement settlement = Founding.start(book.state, town.id(), UUID.randomUUID(), town.name(), harbour ? Nature.HAFEN : Nature.MARKT,
            draft.plan().town().plan(), day, adult -> life.people.settler(town.id(), adult),
            place -> draft.plan().town().found(place, day - Founding.SETTLED, day), id -> life.people.mind(id).name());
        life.people.acquaint(settlement.citizens().stream().map(Citizen::id).toList());
        life.pulse.begin(life.residents.clock().time(), (int) Bukkit.getWorld(town.world()).getTime());
        life.pulse.settle(town.id());
        towns.put(town.id(), new Township(town, settlement, book.page(town.id())));
        gathering.open(towns.get(town.id()));
        life.people.save();
        ledger.save(book, true);
        logger.info(town.name() + " ist gegründet: " + settlement.heads() + " Leute, " + settlement.buildings().size() + " Bauten");
    }

    /** Was am Anfang dasteht, entsteht auch ohne Spieler. Nach einem Neustart mittendrin geht es einfach weiter. */
    private void raise(Township town) {
        if (town.page().raised) {
            return;
        }
        explain(town.town());
        if (!survey.isReady(town.town()) || !raising.add(town.id())) {
            return;
        }
        List<Goal> goals = survey.withPaths(town.town(), life.pulse.goals(town.id()));
        int known = founded.getOrDefault(town.id(), 0);
        founded.put(town.id(), goals.size());
        works.found(town.town(), goals).whenComplete((done, problem) -> {
            if (problem != null) {
                logger.log(Level.WARNING, "Der Anfang von " + town.town().name() + " ließ sich nicht bauen", problem);
                return;
            }
            if (goals.size() > known) {
                // Jeder neue Bauplatz braucht einen Weg zur Tür, und der wird erst jetzt vermessen
                raising.remove(town.id());
                return;
            }
            // Ohne Glocke finden sich die Bewohner nicht, und nicht jede Karte bringt eine mit
            town.world().getChunkAtAsync(town.town().x() >> 4, town.town().z() >> 4).thenRun(() -> {
                if (towns.get(town.id()) != town || task.isCancelled()) {
                    return;
                }
                town.hangBell();
                logger.info("Der Anfang von " + town.town().name() + " steht");
                town.page().raised = true;
                announce(town.town());
                dirty = true;
            });
        });
    }

    // --------------------------------------------------------------- Klicks

    @EventHandler
    public void onClick(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || life == null || !life.ready || blocked != null) {
            return;
        }
        Entity clicked = event.getRightClicked();
        for (Township town : towns.values()) {
            if (depots.containsKey(town.id()) && depots.get(town.id()).isButton(clicked)) {
                life.helping.open(event.getPlayer(), town);
            } else if (life.boards.containsKey(town.id()) && life.boards.get(town.id()).isButton(clicked)) {
                event.getPlayer().openBook(life.board(town).book(town));
            }
        }
    }

    /** Die Leute halten ihre Wege frei. Sonst wäre nach ein paar Wochen Schneefall keiner mehr zu sehen. */
    @EventHandler(ignoreCancelled = true)
    public void onSnow(BlockFormEvent event) {
        Block block = event.getBlock();
        if (event.getNewState().getType() == Material.SNOW && survey.isRoad(block.getRelative(BlockFace.DOWN))
            && towns.values().stream().anyMatch(town -> town.owns(block.getLocation()))) {
            event.setCancelled(true);
        }
    }

    /** Was von selbst kommt, bleibt draußen. Ein Ereignis darf seine Gegner trotzdem in den Ort schicken. */
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (event.getEntity() instanceof Monster && UNBIDDEN.contains(event.getSpawnReason())
            && towns.values().stream().anyMatch(town -> town.guards(event.getLocation()))) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------- Auskunft

    public Collection<Township> towns() {
        return List.copyOf(towns.values());
    }

    /** Orte mit Plan, die noch nicht gegründet sind. */
    public List<String> unfounded() {
        return drafts.keySet().stream().filter(id -> !towns.containsKey(id)).toList();
    }

    /** null, solange alles läuft. */
    public String problem() {
        return blocked != null ? blocked : life == null ? "Die Bewohner sind aus, solange ruhen auch die Orte: /bewohner an"
            : life.ready ? null : "Die Bürger werden noch geladen.";
    }

    /** null, wenn {@link #problem} etwas sagt. */
    public Pulse pulse() {
        return problem() == null ? life.pulse : null;
    }

    public NoticeBoard board(Township town) {
        return life.board(town);
    }

    public List<String> travelling(Township town) {
        return life.inhabitants.travelling(town);
    }

    public String gathering(Township town) {
        return gathering.status(town);
    }

    public Works works() {
        return works;
    }

    /** Was an diesem Ort gerade klemmt. */
    public List<String> problems(Township town) {
        return Stream.concat(survey.problems(town.town()).stream(), notes.getOrDefault(town.id(), List.of()).stream()).toList();
    }

    /** Hält alles an oder lässt es weitergehen. */
    public void rest(boolean resting) {
        life.pulse.rest(resting);
        ledger.save(book, false);
    }

    /** Jede Änderung steht danach im Stand und im Serverlog. Nur aufrufen, wenn {@link #problem} nichts sagt. */
    public void setPace(Township town, Ledger.PaceChange change) {
        life.pulse.setPace(town.id(), change);
        ledger.save(book, false);
        logger.info("Wachstum von " + town.town().name() + ": " + change.to() + " Prozent, vorher " + change.from() + ", geändert von " + change.who()
            + (change.why().isEmpty() ? "" : ", Grund: " + change.why()));
    }

    /** Rechnet sofort so viele Tage. */
    public int advance(int days) {
        int before = book.state.lastDay();
        aimBell(towns.values().iterator().next());
        for (int i = 0; i < days; i++) {
            reckoned(life.pulse.advance(life.residents.clock().time()));
        }
        return book.state.lastDay() - before;
    }

    public boolean takeBack(Township town, int building) {
        if (!works.takeBack(town.town(), building)) {
            return false;
        }
        life.pulse.takenBack(town.id(), building);
        ledger.save(book, false);
        return true;
    }

    /** Vor den Bewohnern abschalten, sonst fehlt ihr letzter Stand. */
    public void disable() {
        closed = true;
        List.copyOf(pending.values()).forEach(done -> done.complete("Karte geschlossen."));
        pending.clear();
        if (task != null) {
            task.cancel();
            searches.cancel();
        }
        if (life != null) {
            life.close();
            life = null;
        }
        if (gathering != null) {
            gathering.close();
        }
        depots.values().forEach(Depot::clear);
        if (blocked == null && !towns.isEmpty()) {
            ledger.save(book, false);
        }
        ledger.close();
    }
}
