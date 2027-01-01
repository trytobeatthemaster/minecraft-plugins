package io.github.trytobeatthemaster.serverplugin.hausbau;

import io.github.trytobeatthemaster.serverplugin.bautrupp.Backup;
import io.github.trytobeatthemaster.serverplugin.bautrupp.Premises;
import io.github.trytobeatthemaster.serverplugin.gebiet.RegionModule;
import io.github.trytobeatthemaster.serverplugin.hausbau.Lot.Work;
import io.github.trytobeatthemaster.serverplugin.hausbau.Worksite.Design;
import io.github.trytobeatthemaster.serverplugin.wald.PlacedLogs;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.stream.Stream;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Häuser zum Ausprobieren: nimmt den Platz auf, lässt planen und bauen, baut um und nimmt alles wieder zurück. Macht
 * nach Neuladen und Neustart weiter. Es wird immer nur an einem Haus gearbeitet.
 */
public final class HouseModule implements Listener {

    private static final double AUDIENCE = 60;
    private static final double DEN_DISTANCE = 200;

    private final JavaPlugin plugin;
    private final PlacedLogs logs;
    private final RegionModule regions;
    private final Dens dens;
    private final Path folder;
    private final Executor background;
    private final Executor mainThread;
    private final BossBar bar = BossBar.bossBar(Component.empty(), 0, BossBar.Color.YELLOW, BossBar.Overlay.NOTCHED_20);
    /** Alle Häuser nach Kennung, das zuletzt gebaute am Ende, auch das im Bau. */
    private final Map<String, Lot> lots = new LinkedHashMap<>();
    /** Beim Start noch nachzusehen: Ist die Arbeit in der Welt angekommen? */
    private final Deque<Lot> pending = new ArrayDeque<>();
    /** Beim Serverstart kommen die Chunks von der Platte. Wird nur das Plugin neu geladen, beweisen sie nichts. */
    private final boolean fromDisk = Bukkit.getCurrentTick() <= 1;

    private Worksite site;
    private boolean preparing;
    /** Gleich steht hier vielleicht eine andere Karte, dann darf nichts Angefangenes mehr in ihren Ordner. */
    private volatile boolean closed;
    private int tick;
    /** Längster Tick der laufenden Arbeit in Nanosekunden, landet zum Schluss im Log. */
    private long slowest;

    public HouseModule(JavaPlugin plugin, PlacedLogs logs, RegionModule regions, Dens dens) {
        this.plugin = plugin;
        this.logs = logs;
        this.regions = regions;
        this.dens = dens;
        folder = plugin.getDataFolder().toPath().resolve("haeuser");
        background = task -> {
            if (!closed) {
                Bukkit.getScheduler().runTaskAsynchronously(plugin, task);
            }
        };
        mainThread = task -> {
            if (plugin.isEnabled() && !closed) {
                Bukkit.getScheduler().runTask(plugin, task);
            }
        };
        HouseCommand command = new HouseCommand(this);
        plugin.getCommand("haus").setExecutor(command);
        plugin.getCommand("haus").setTabCompleter(command);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
        load();
    }

    /** Figuren und Anzeigen wegnehmen, der Rohbau bleibt für das nächste Mal. */
    public void disable() {
        closed = true;
        hideBar();
        if (site != null) {
            site.dismissCrew();
        }
    }

    private void load() {
        if (!Files.isDirectory(folder)) {
            return;
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> found = Files.list(folder)) {
            found.filter(file -> file.toString().endsWith(".properties")).forEach(files::add);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Häuser nicht gelesen", e);
        }
        List<Lot> found = new ArrayList<>();
        for (Path file : files) {
            try {
                found.add(Lot.read(file));
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Haus nicht lesbar: " + file.getFileName(), e);
            }
        }
        // In der Reihenfolge, in der sie entstanden: Wo heute ein Haus steht, wurde vielleicht gerade erst eines weggenommen
        found.sort(Comparator.comparingLong(Lot::built));
        for (Lot lot : found) {
            lots.put(lot.id(), lot);
            if (lot.work() != Work.FERTIG) {
                pending.add(lot);
            }
        }
    }

    private Path order(Lot lot) {
        return folder.resolve(lot.id() + ".properties");
    }

    private Path before(Lot lot) {
        return folder.resolve(lot.id() + ".gz");
    }

    private void save(Lot lot) {
        lots.put(lot.id(), lot);
        try {
            lot.write(order(lot));
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Stand des Hauses nicht gespeichert", e);
        }
    }

    // -------------------------------------------------------------------- Ablauf

    private void tick() {
        tick++;
        if (site == null) {
            if (!preparing && !pending.isEmpty()) {
                work(null, pending.poll());
            }
            return;
        }
        long start = System.nanoTime();
        try {
            if (site.tick()) {
                complete();
            } else if (tick % 5 == 0) {
                updateBar();
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.SEVERE, "Arbeit am Haus angehalten, nach einem Neustart geht es weiter", e);
            leave();
        }
        slowest = Math.max(slowest, System.nanoTime() - start);
    }

    /** Die Baustelle verlassen, ohne etwas zu löschen. */
    private void leave() {
        site.dismissCrew();
        site.keepLoaded(false);
        site = null;
        hideBar();
    }

    private void updateBar() {
        bar.progress((float) Math.clamp(site.progress(), 0, 1));
        bar.name(Component.text(site.lot().title() + "  ", NamedTextColor.GOLD, TextDecoration.BOLD)
            .append(Component.text(site.activity(), NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false)));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (site.distance(player.getLocation()) < AUDIENCE) {
                player.showBossBar(bar);
            } else {
                player.hideBossBar(bar);
            }
        }
    }

    private void hideBar() {
        Bukkit.getOnlinePlayers().forEach(player -> player.hideBossBar(bar));
    }

    private void complete() {
        Lot lot = site.lot();
        boolean gone = lot.work() == Work.WEG;
        World world = site.world();
        Location center = site.center();
        for (Player player : world.getPlayers()) {
            if (site.distance(player.getLocation()) < AUDIENCE) {
                tell(player, gone ? "Das Haus ist weg, alles sieht aus wie vorher." : lot.title() + " ist fertig. Schau dich um!");
                if (!gone) {
                    player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.BLOCKS, 0.7f, 1);
                }
            }
        }
        if (!gone) {
            world.spawnParticle(Particle.HAPPY_VILLAGER, center.add(0, 3, 0), 40, 6, 3, 6);
        }
        site.mark();
        site.report(dens);
        leave();
        plugin.getLogger().info(lot.title() + (gone ? " zurückgenommen bei " : " fertig bei ") + place(lot) + ", längster Tick "
            + slowest / 1_000_000 + " ms");
        // In der Datei bleibt die Arbeit offen: Ob die Welt gespeichert ist, zeigt sich erst beim nächsten Start
        if (gone) {
            lots.remove(lot.id());
        } else {
            lots.put(lot.id(), lot.finished());
        }
    }

    /** Alle Chunks auf der Platte zeigen das Ergebnis, die Sicherung für den Fall eines Absturzes hat ausgedient. */
    private void settle(World world, Lot lot) {
        if (lot.work() != Work.WEG) {
            if (fromDisk) {
                save(lot.settled());
            } else {
                lots.put(lot.id(), lot.finished());
            }
            return;
        }
        lots.remove(lot.id());
        if (fromDisk) {
            Worksite.unmark(plugin, world, lot);
            try {
                Files.deleteIfExists(order(lot));
                Files.deleteIfExists(before(lot));
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Haus nicht gelöscht", e);
            }
        }
    }

    static String place(Lot lot) {
        return lot.place().x() + " " + (lot.place().floor() + 1) + " " + lot.place().z();
    }

    // ------------------------------------------------------------------- Neues Haus

    /** Steht in der Umgebung schon ein Pokerraum? Mehr als einer im Ort wäre nichts Besonderes mehr. */
    boolean hasDenNear(Location spot) {
        return !dens.near(spot, DEN_DISTANCE).isEmpty()
            || lots.values().stream().anyMatch(lot -> lot.den() && Worksite.distance(lot, spot) < DEN_DISTANCE);
    }

    private static Terrain.Unfit noDen(House house) {
        boolean later = House.plan(house.order().at(Commission.STAGES)).flatMap(House::den).isPresent();
        return new Terrain.Unfit(later ? "Der Pokerraum käme hier erst mit einer höheren Stufe, nimm gleich eine oder einen anderen Seed"
            : "In dieses Haus passt kein Pokerraum, versuch es mit mehr Breite oder einem anderen Seed");
    }

    /**
     * Die Höhe steht in lot noch nicht fest. Alles Weitere erfährt sender über Nachrichten.
     *
     * @param needsDen    lieber gar nicht bauen als ohne Pokerraum
     * @param needsGarden oder ohne den bestellten Garten
     */
    void start(CommandSender sender, Lot lot, boolean needsDen, boolean needsGarden) {
        if (isBusy(sender)) {
            return;
        }
        if (lots.values().stream().anyMatch(other -> other.seed() == lot.seed() && other.place().at(0).equals(lot.place()))) {
            tell(sender, "Genau hier steht schon dieses Haus.");
            return;
        }
        World world = Bukkit.getWorld(lot.place().world());
        if (isOffLimits(sender, world, lot.place())) {
            return;
        }
        preparing = true;
        tell(sender, "Der Platz wird vermessen …");
        snapshots(world, lot.place()).thenApplyAsync(chunks -> {
            var survey = Terrain.survey(chunks, world, lot.place());
            Lot placed = lot.at(survey.getKey().floor());
            Terrain.check(survey.getValue(), placed.place());
            Map<Long, Integer> marks = new HashMap<>();
            chunks.keySet().forEach(chunk -> marks.put(chunk, 0));
            Design design = Worksite.design(placed, survey.getValue(), marks);
            if (needsDen && design.house().den().isEmpty()) {
                throw noDen(design.house());
            }
            if (needsGarden && design.house().gardenColumns().isEmpty()) {
                throw new Terrain.Unfit("Neben oder hinter dieses Haus passt kein Garten, versuch es mit mehr Breite, einem anderen Seed oder ebenerem Boden");
            }
            try {
                design.before().write(before(placed));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return design;
        }, background).whenCompleteAsync((design, error) -> {
            preparing = false;
            if (error != null) {
                refuse(sender, error);
                return;
            }
            Lot planned = design.lot().planned(design.house());
            begin(world, design, planned);
            Block log = placedLog(world, design);
            String objection = log != null ? "Hier hat schon jemand Stämme gesetzt (" + log.getX() + " " + log.getY() + " " + log.getZ() + ")."
                : decoration("Hier steht oder hängt schon Deko", ".");
            if (objection != null) {
                leave();
                tell(sender, objection);
                background.execute(() -> deleteQuietly(before(planned)));
                return;
            }
            save(planned);
            regions.built(sender, world, planned.place().x(), planned.place().z(), design.placed().size());
            tell(sender, planned.title() + ", Wohlstand " + planned.wealth() + ", Stufe " + planned.now().stage() + ", Seed " + planned.seed()
                + " entsteht bei " + place(planned) + ".");
        }, mainThread);
    }

    private void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Sicherung nicht gelöscht", e);
        }
    }

    /** Bilder und Rüstungsständer hat immer jemand aufgehängt. Liefert die Nachricht oder null. */
    private String decoration(String text, String end) {
        Location spot = site.decoration();
        return spot == null ? null : text + " (" + spot.getBlockX() + " " + spot.getBlockY() + " " + spot.getBlockZ() + ")" + end;
    }

    private void begin(World world, Design design, Lot lot) {
        slowest = 0;
        site = new Worksite(plugin, logs, world, design);
        site.change(lot);
    }

    private void refuse(CommandSender sender, Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        if (cause instanceof Terrain.Unfit) {
            tell(sender, cause.getMessage() + ".");
        } else {
            plugin.getLogger().log(Level.SEVERE, "Am Haus kann nicht gearbeitet werden", cause);
            tell(sender, "Das hat nicht geklappt, Näheres steht im Server-Log.");
        }
    }

    /** Eine Wand aus Stämmen sieht für {@link Terrain} aus wie Wald. Wer sie gesetzt hat, will sie behalten. */
    private Block placedLog(World world, Design design) {
        return Premises.rememberedLogs(logs, Worksite.spot(world, design.lot().place()), design.plan()).stream()
            .filter(log -> Tag.LOGS.isTagged(log.getType())).findFirst().orElse(null);
    }

    /** Lädt den Platz und hält ihn fest. Im Haupt-Thread aufrufen. */
    private static CompletableFuture<Map<Long, ChunkSnapshot>> snapshots(World world, Lot.Place place) {
        int reach = place.extent() + 1;
        Map<Long, ChunkSnapshot> chunks = new HashMap<>();
        List<CompletableFuture<Void>> loading = new ArrayList<>();
        for (int x = place.x() - reach >> 4; x <= place.x() + reach >> 4; x++) {
            for (int z = place.z() - reach >> 4; z <= place.z() + reach >> 4; z++) {
                long key = Backup.chunkKey(x << 4, z << 4);
                loading.add(world.getChunkAtAsync(x, z).thenAccept(chunk ->
                    chunks.put(key, chunk.getChunkSnapshot(false, false, false))));
            }
        }
        return CompletableFuture.allOf(loading.toArray(CompletableFuture[]::new)).thenApply(nothing -> chunks);
    }

    // ------------------------------------------------------ Umbau und Zurücknehmen

    /** Plant die Arbeit an einem Haus neu und fängt an. sender ist null nach einem Neustart. */
    private void work(CommandSender sender, Lot lot) {
        World world = Bukkit.getWorld(lot.place().world());
        if (world == null) {
            plugin.getLogger().warning("Die Welt des angefangenen Hauses ist nicht geladen, es bleibt liegen");
            return;
        }
        if (lot.work() == Work.WEG) {
            undo(sender, world, lot, true);
            return;
        }
        prepare(sender, Worksite.marks(plugin, world, lot), marks -> isSettled(sender, lot, marks) ? null
            : Worksite.design(lot, Backup.read(before(lot)), marks), design -> {
            if (design == null) {
                settle(world, lot);
                return;
            }
            // Beim neuen Umbau hat change() den alten Plan schon verglichen
            if (sender == null && design.house().fingerprint() != lot.fingerprint()) {
                plugin.getLogger().warning("Der Bauplan des angefangenen Hauses hat sich geändert, es bleibt liegen. /haus weg nimmt es zurück");
                return;
            }
            begin(world, design, lot.planned(design.house()));
            String objection = sender == null ? null : site.objection();
            if (objection == null && sender != null) {
                objection = decoration("Wo angebaut werden soll, steht oder hängt Deko", "");
            }
            if (objection != null) {
                leave();
                tell(sender, objection + ", deshalb bleibt es, wie es ist.");
                return;
            }
            save(site.lot());
        });
    }

    /** Beim Start: Ist die Arbeit schon überall in der Welt angekommen? */
    private static boolean isSettled(CommandSender sender, Lot lot, Map<Long, Integer> marks) {
        return sender == null && marks.values().stream().allMatch(mark -> mark == lot.stand());
    }

    /** sure: auch dann, wenn in den Truhen noch etwas liegt. sender ist null nach einem Neustart. */
    private void undo(CommandSender sender, World world, Lot last, boolean sure) {
        Lot lot = last.undo();
        prepare(sender, Worksite.marks(plugin, world, lot), marks -> isSettled(sender, lot, marks) ? null
            : Worksite.undo(lot, Backup.read(before(lot)), marks), design -> {
            if (design == null) {
                settle(world, lot);
                return;
            }
            begin(world, design, lot);
            String belongings = sure ? null : site.belongings();
            if (belongings != null) {
                leave();
                tell(sender, "Im Haus liegen noch Sachen" + belongings + ". Räum sie aus, oder /haus weg trotzdem legt sie vor das Haus auf die Straße.");
                if (last.work() != Work.FERTIG) {
                    work(null, last);
                }
                return;
            }
            save(lot);
            if (sender != null) {
                tell(sender, "Das Haus kommt weg, die Landschaft kommt zurück.");
            }
        });
    }

    /** Rechnet im Hintergrund, darf dabei Dateien lesen. */
    private interface Plan<A, B> {
        B from(A known) throws IOException;
    }

    /** Lesen und Planen im Hintergrund, dann im Haupt-Thread weiter. */
    private <A, B> void prepare(CommandSender sender, CompletableFuture<A> first, Plan<A, B> plan, Consumer<B> then) {
        preparing = true;
        first.thenApplyAsync(known -> {
            try {
                return plan.from(known);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }, background).whenCompleteAsync((result, error) -> {
            preparing = false;
            if (error != null) {
                refuse(sender == null ? Bukkit.getConsoleSender() : sender, error);
            } else {
                then.accept(result);
            }
        }, mainThread);
    }

    // ------------------------------------------------------------------- Befehle

    /**
     * Ein fertiges Haus ändern.
     *
     * @param next    bekommt den jetzigen Plan und liefert den neuen Zustand, leer wenn nichts zu tun ist
     * @param nothing Nachricht dafür
     */
    void change(CommandSender sender, Lot lot, boolean quick, Function<House, Optional<Lot.State>> next, String nothing) {
        if (isBusy(sender)) {
            return;
        }
        if (lot.work() != Work.FERTIG) {
            tell(sender, "An diesem Haus ist noch etwas offen, nach einem Neustart geht es weiter. /haus weg nimmt es zurück.");
            return;
        }
        if (isOffLimits(sender, Bukkit.getWorld(lot.place().world()), lot.place())) {
            return;
        }
        prepare(sender, CompletableFuture.completedFuture(lot), known -> {
            House house = House.plan(lot.commission(Terrain.site(Backup.read(before(lot)), lot.place()), lot.now())).orElse(null);
            if (house == null || house.fingerprint() != lot.fingerprint()) {
                throw new Terrain.Unfit("Der Bauplan hat sich seit dem Bau geändert, das Haus lässt sich nur noch mit /haus weg zurücknehmen");
            }
            return next.apply(house);
        }, state -> {
            if (state.isEmpty()) {
                tell(sender, nothing);
            } else {
                work(sender, lot.rebuild(state.get(), quick));
            }
        });
    }

    void remove(CommandSender sender, Lot lot, boolean sure) {
        World world = Bukkit.getWorld(lot.place().world());
        if (preparing || !pending.isEmpty()) {
            tell(sender, "Moment, es wird gerade noch geplant.");
        } else if (site != null && !site.lot().id().equals(lot.id())) {
            tell(sender, "Es wird gerade an einem anderen Haus gearbeitet.");
        } else if (site != null && lot.work() == Work.WEG) {
            tell(sender, "Das Haus kommt schon weg.");
        } else if (world == null) {
            tell(sender, "Die Welt des Hauses ist nicht geladen.");
        } else if (!isOffLimits(sender, world, lot.place())) {
            if (site != null) {
                leave();
            }
            undo(sender, world, lot, sure);
        }
    }

    /** Das laufende Haus ohne Bautrupp zu Ende bringen. Liefert false, wenn gerade keines gebaut wird. */
    boolean hurry() {
        if (site == null || site.lot().work() == Work.WEG) {
            return false;
        }
        site.change(site.lot().hurried());
        save(site.lot());
        return true;
    }

    /** Reicht das Grundstück in ein gesperrtes Gebiet der Insel? */
    private boolean isOffLimits(CommandSender sender, World world, Lot.Place place) {
        int reach = place.extent();
        String problem = world == null ? null
            : regions.objection(sender, world, place.x() - reach, place.z() - reach, place.x() + reach, place.z() + reach);
        if (problem != null) {
            tell(sender, problem + ".");
        }
        return problem != null;
    }

    private boolean isBusy(CommandSender sender) {
        if (preparing || site != null || !pending.isEmpty()) {
            tell(sender, "Es wird schon an einem Haus gearbeitet. /haus sofort macht es ohne den Bautrupp fertig, /haus weg nimmt es zurück.");
            return true;
        }
        return false;
    }

    JavaPlugin plugin() {
        return plugin;
    }

    Collection<Lot> lots() {
        return Collections.unmodifiableCollection(lots.values());
    }

    double progress(Lot lot) {
        return site != null && site.lot().id().equals(lot.id()) ? site.progress() : 0;
    }

    static void tell(CommandSender receiver, String text) {
        receiver.sendMessage(Component.text("⌂ ", NamedTextColor.GOLD).append(Component.text(text, NamedTextColor.WHITE)));
    }

    // ------------------------------------------------------------ Bautrupp schützen

    @EventHandler(ignoreCancelled = true)
    public void onClick(PlayerInteractEntityEvent event) {
        if (site != null && site.employs(event.getRightClicked())) {
            event.setCancelled(true);
            event.getPlayer().sendActionBar(Component.text("Keine Zeit, hier wird gebaut!", NamedTextColor.GOLD));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (site != null && site.employs(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (site != null && event.getTarget() != null && site.employs(event.getTarget())) {
            event.setCancelled(true);
        }
    }
}
