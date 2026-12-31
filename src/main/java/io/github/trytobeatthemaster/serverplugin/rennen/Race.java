package io.github.trytobeatthemaster.serverplugin.rennen;

import io.github.trytobeatthemaster.serverplugin.AbortCommand;
import io.github.trytobeatthemaster.serverplugin.GameMenu;
import io.github.trytobeatthemaster.serverplugin.HomeFlight;
import io.github.trytobeatthemaster.serverplugin.Menu;
import io.github.trytobeatthemaster.serverplugin.musik.MusicPlayer;
import io.github.trytobeatthemaster.serverplugin.musik.Songs;
import io.github.trytobeatthemaster.serverplugin.schneeball.SnapshotStore;
import io.github.trytobeatthemaster.serverplugin.welten.WorldModule;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.logging.Level;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;

/** Gemeinsamer Ablauf aller Rennen: Einladung, Countdown, Runden, Platzierung, Siegerehrung, Rückkehr. */
abstract class Race<R extends Racer> {

    enum Phase { IDLE, INVITE, COUNTDOWN, RUNNING, CEREMONY }

    static final int SECOND = 20;
    private static final int INVITE_TICKS = 15 * SECOND;
    private static final int COUNTDOWN_TICKS = 6 * SECOND;
    private static final int CEREMONY_TICKS = 9 * SECOND;
    /** So lange dürfen die anderen noch fahren, wenn der erste Spieler im Ziel ist. */
    private static final int FINISH_WINDOW = 40 * SECOND;
    private static final int MAX_RACE_TICKS = 8 * 60 * SECOND;

    final Plugin plugin;
    final RaceWorld raceWorld;
    /** Alles, was das Rennen in die Welt setzt, damit es am Ende wieder verschwindet. */
    final Set<Entity> props = new HashSet<>();
    final List<R> racers = new ArrayList<>();
    final String command;
    Phase phase = Phase.IDLE;
    Track track;
    int tick;
    /** Ticks seit dem Startsignal. */
    int raceTicks;

    private final String title;
    private final List<Track> tracks;
    private final SnapshotStore snapshots;
    private final MusicPlayer music;
    private final Records records;
    private Predicate<Player> busyElsewhere = player -> false;
    private Predicate<Player> mayPlay = player -> true;
    private HomeFlight homeFlight;
    private final Set<UUID> invited = new LinkedHashSet<>();
    private int phaseEnd;
    private BukkitTask task;
    private Objective sidebar;
    /** Absteigen ist gesperrt, außer das Spiel selbst setzt jemanden ab. */
    private boolean dismounting;

    Race(Plugin plugin, RaceWorld raceWorld, SnapshotStore snapshots, MusicPlayer music, Records records,
         String title, String command, List<Track> tracks) {
        this.plugin = plugin;
        this.raceWorld = raceWorld;
        this.snapshots = snapshots;
        this.music = music;
        this.records = records;
        this.title = title;
        this.command = command;
        this.tracks = tracks;
    }

    /** Wer woanders mitspielt oder angemeldet ist, darf hier nicht beitreten. */
    /** Wer gerade in der Kreativwelt ist. Nur dort gibt es die Spiele. */
    void setMayPlay(Predicate<Player> mayPlay) {
        this.mayPlay = mayPlay;
    }

    void setBusyElsewhere(Predicate<Player> busyElsewhere) {
        this.busyElsewhere = busyElsewhere;
    }

    void setHomeFlight(HomeFlight homeFlight) {
        this.homeFlight = homeFlight;
    }

    // ----------------------------------------------------- Eigenheiten der Spiele

    abstract R createRacer(Player player, String name, int number);

    /** Startaufstellung: Abstand zur Mitte und hinter der Linie. */
    abstract double[] gridSpot(int number);

    /** Setzt den Teilnehmer auf sein Gefährt. */
    abstract void mount(R racer, double[] gridSpot);

    abstract void removeMount(R racer);

    void addComputers() {
    }

    void placeProps() {
    }

    void tickProps() {
    }

    void tickCountdown(R racer, int remaining) {
    }

    void onGo(R racer) {
    }

    /** Ein Tick im Rennen, auch nach dem Zieleinlauf. */
    abstract void tickRacer(R racer);

    void afterRacers() {
    }

    void onUse(R racer) {
    }

    abstract Component status(R racer);

    abstract String hint();

    // ------------------------------------------------------------ Einladung

    /** Ohne laufende Einladung erst die Strecke wählen, sonst direkt mitmachen. */
    void open(Player player) {
        if (phase == Phase.IDLE && mayPlay.test(player) && tracks.size() > 1) {
            Menu menu = new Menu(Component.text(title, NamedTextColor.DARK_AQUA), 3);
            for (int i = 0; i < tracks.size(); i++) {
                Track choice = tracks.get(i);
                menu.button(11 + i * 4, new ItemStack(icon(i)),
                    Component.text(choice.title, NamedTextColor.GOLD), List.of(
                        Component.text(choice.blurb, NamedTextColor.GRAY),
                        Component.text(choice.laps + " Runden", NamedTextColor.GRAY),
                        Component.text(records.describe(choice), NamedTextColor.AQUA)), false,
                    clicker -> {
                        clicker.closeInventory();
                        join(clicker, choice);
                    });
            }
            menu.open(player);
        } else {
            join(player, tracks.getFirst());
        }
    }

    private void join(Player player, Track wanted) {
        if (find(player) != null) {
            player.sendMessage(info("Du bist schon im Rennen!"));
            return;
        }
        if (snapshots.exists(player) || busyElsewhere.test(player)) {
            player.sendMessage(info("Du steckst noch in einem anderen Spiel."));
            return;
        }
        if (!mayPlay.test(player)) {
            player.sendMessage(WorldModule.creativeOnly());
            return;
        }
        if (phase != Phase.IDLE && phase != Phase.INVITE) {
            player.sendMessage(info("Es läuft gerade ein Rennen. Gleich danach kannst du wieder starten."));
            return;
        }
        if (player.isDead()) {
            player.sendMessage(info("Du musst erst wieder aufstehen."));
            return;
        }
        if (phase == Phase.IDLE) {
            if (!raceWorld.isReady(wanted)) {
                player.sendMessage(info("Die Strecke wird gerade noch gebaut. Versuch es gleich noch einmal."));
                return;
            }
            track = wanted;
            phase = Phase.INVITE;
            tick = 0;
            phaseEnd = INVITE_TICKS;
            raceWorld.keepLoaded(track, true);
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
            Bukkit.broadcast(Component.text()
                .append(Component.text("❄ ", NamedTextColor.AQUA))
                .append(Component.text(player.getName(), NamedTextColor.GOLD))
                .append(Component.text(" startet " + title + " auf \"" + track.title + "\"! ", NamedTextColor.WHITE))
                .append(Component.text("[MITMACHEN]", NamedTextColor.GREEN, TextDecoration.BOLD)
                    .clickEvent(ClickEvent.runCommand("/" + command))
                    .hoverEvent(HoverEvent.showText(Component.text("Klick! Dein Inventar wird gesichert."))))
                .build());
            for (Player online : Bukkit.getOnlinePlayers()) {
                online.playSound(online, Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1.5f);
            }
        }
        if (!invited.add(player.getUniqueId())) {
            player.sendMessage(info("Du bist schon dabei, gleich geht es los."));
            return;
        }
        Bukkit.broadcast(info(player.getName() + " ist dabei (" + invited.size() + ")"));
    }

    private Material icon(int number) {
        return tracks.size() == 1 ? Material.SPRUCE_SAPLING : number == 0 ? Material.CANDLE : Material.BLUE_ICE;
    }

    /** Für das Menü /spiel: ein Eintrag je Strecke. */
    List<GameMenu.Entry> entries() {
        List<GameMenu.Entry> entries = new ArrayList<>();
        for (int i = 0; i < tracks.size(); i++) {
            Track choice = tracks.get(i);
            entries.add(new GameMenu.Entry(title + ": " + choice.title, choice.blurb, icon(i), "rennen.play",
                "/" + command + " verlassen", () -> problem(choice), this::isPlaying, player -> join(player, choice),
                players -> startWith(players, choice)));
        }
        return entries;
    }

    /** Warum auf dieser Strecke gerade niemand starten kann, sonst null. */
    private String problem(Track wanted) {
        if (phase == Phase.IDLE) {
            return raceWorld.isReady(wanted) ? null : "Die Strecke wird gerade noch gebaut.";
        }
        return phase == Phase.INVITE && track == wanted ? null : "Hier läuft gerade ein Rennen.";
    }

    /** Nimmt alle ohne Nachfrage auf und startet in wenigen Sekunden. */
    private void startWith(List<Player> players, Track wanted) {
        players.forEach(player -> join(player, wanted));
        if (phase == Phase.INVITE) {
            phaseEnd = Math.min(phaseEnd, tick + 3 * SECOND);
        }
    }

    void leave(Player player) {
        R racer = find(player);
        if (racer != null) {
            release(racer, true);
            player.sendMessage(info("Du hast das Rennen verlassen."));
        } else if (invited.remove(player.getUniqueId())) {
            player.sendMessage(info("Du bist nicht mehr dabei."));
        } else {
            player.sendMessage(info("Du fährst gerade nicht mit."));
        }
    }

    // --------------------------------------------------------------- Ablauf

    private void tick() {
        tick++;
        int remaining = phaseEnd - tick;
        switch (phase) {
            case INVITE -> tickInvite(remaining);
            case COUNTDOWN -> tickCountdown(remaining);
            case RUNNING -> tickRace();
            case CEREMONY -> tickCeremony(remaining);
            case IDLE -> { }
        }
    }

    private void tickInvite(int remaining) {
        invited.removeIf(id -> {
            Player player = Bukkit.getPlayer(id);
            return player == null || !mayPlay.test(player);
        });
        if (invited.isEmpty()) {
            stop();
            return;
        }
        boolean everyoneIn = invited.size() == Bukkit.getOnlinePlayers().stream().filter(mayPlay).count();
        if (remaining <= 0 || everyoneIn && tick >= 3 * SECOND) {
            begin();
        } else if (remaining % SECOND == 0) {
            for (UUID id : invited) {
                Player player = Bukkit.getPlayer(id);
                if (player != null) {
                    player.sendActionBar(Component.text("Start in " + remaining / SECOND + " s", NamedTextColor.AQUA));
                }
            }
        }
    }

    private void begin() {
        List<Player> players = invited.stream().map(Bukkit::getPlayer)
            .filter(player -> player != null && !player.isDead()).toList();
        invited.clear();
        raceTicks = 0;
        sidebar = Bukkit.getScoreboardManager().getNewScoreboard().registerNewObjective("rennen", Criteria.DUMMY,
            Component.text("❄ " + track.title + " ❄", NamedTextColor.AQUA, TextDecoration.BOLD));
        sidebar.setDisplaySlot(DisplaySlot.SIDEBAR);
        sidebar.numberFormat(NumberFormat.blank());
        // Erst danach laufen Abmeldungen über stop(), solange die Aufstellung noch läuft
        phase = Phase.COUNTDOWN;
        phaseEnd = tick + COUNTDOWN_TICKS;
        for (Player player : players) {
            enter(player);
        }
        if (racers.isEmpty()) {
            stop();
            return;
        }
        addComputers();
        placeProps();
        updateSidebar();
        players().forEach(player -> player.sendMessage(AbortCommand.hint()));
    }

    private void enter(Player player) {
        if (snapshots.exists(player)) {
            // Eine alte Sicherung nie überschreiben, darin liegt das echte Inventar
            player.sendMessage(info("Du steckst noch in einem anderen Spiel."));
            return;
        }
        int number = racers.size();
        double[] grid = gridSpot(number);
        Location start = raceWorld.at(track.point(-grid[1], grid[0]), track.yaw(-grid[1]));
        player.closeInventory();
        player.leaveVehicle();
        player.eject();
        if (!snapshots.save(player)) {
            player.sendMessage(info("Dein Inventar konnte nicht gesichert werden, deshalb bleibst du hier."));
            return;
        }
        if (!player.teleport(start)) {
            snapshots.discard(player);
            player.sendMessage(info("Teleport zur Strecke wurde verhindert."));
            return;
        }
        player.getInventory().clear();
        player.clearActivePotionEffects();
        player.setGameMode(GameMode.ADVENTURE);
        player.setAllowFlight(false);
        player.setFireTicks(0);
        player.setGlowing(false);
        player.setFoodLevel(20);
        player.getInventory().setHeldItemSlot(0);

        R racer = createRacer(player, player.getName(), number);
        racer.previousBoard = player.getScoreboard();
        racer.bar = BossBar.bossBar(Component.text(title, NamedTextColor.AQUA), 0f,
            BossBar.Color.BLUE, BossBar.Overlay.NOTCHED_12);
        player.setScoreboard(sidebar.getScoreboard());
        player.showBossBar(racer.bar);
        line(racer, number);
        player.showTitle(Title.title(Component.text(track.title, NamedTextColor.AQUA, TextDecoration.BOLD),
            Component.text(hint(), NamedTextColor.WHITE), Title.Times.times(Duration.ofMillis(200),
                Duration.ofMillis(2400), Duration.ofMillis(300))));
    }

    /** Stellt jemanden an die Startlinie. Auch für Computergegner. */
    void line(R racer, int number) {
        double[] grid = gridSpot(number);
        racer.placeAt(track, -grid[1]);
        racers.add(racer);
        mount(racer, grid);
    }

    private void tickCountdown(int remaining) {
        for (R racer : List.copyOf(racers)) {
            tickCountdown(racer, remaining);
        }
        if (remaining > 0) {
            if (remaining % SECOND == 0 && remaining <= 3 * SECOND) {
                title(Component.text(remaining / SECOND, NamedTextColor.RED, TextDecoration.BOLD), Component.empty());
                sound(Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 0.8f);
            }
            return;
        }
        phase = Phase.RUNNING;
        phaseEnd = tick + MAX_RACE_TICKS;
        title(Component.text("LOS!", NamedTextColor.GREEN, TextDecoration.BOLD), Component.empty());
        sound(Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1.6f);
        racers.forEach(this::onGo);
    }

    private void tickRace() {
        raceTicks++;
        for (R racer : List.copyOf(racers)) {
            if (racer.isHuman() && !racer.player.getWorld().equals(raceWorld.world())) {
                release(racer, false); // hat sich wegteleportiert
            } else {
                tickRacer(racer);
                if (phase == Phase.RUNNING) {
                    countLaps(racer);
                }
            }
        }
        if (phase != Phase.RUNNING) {
            return;
        }
        afterRacers();
        tickProps();
        rank();
        if (raceTicks % 5 == 0) {
            showStatus();
        }
        if (raceTicks % 10 == 0) {
            updateSidebar();
            snowfall();
        }
        boolean everyoneDone = racers.stream().filter(Racer::isHuman).allMatch(Racer::isFinished);
        if (everyoneDone || tick >= phaseEnd) {
            startCeremony();
        }
    }

    private void countLaps(R racer) {
        int lap = (int) Math.floor(racer.progress / track.length);
        if (racer.isFinished() || lap <= racer.lap) {
            return;
        }
        racer.lap = lap;
        if (lap >= track.laps) {
            finish(racer);
        } else if (racer.isHuman()) {
            boolean last = lap == track.laps - 1;
            title(racer.player, Component.text(last ? "Letzte Runde!" : "Runde " + (lap + 1),
                last ? NamedTextColor.RED : NamedTextColor.AQUA, TextDecoration.BOLD), Component.empty());
            racer.player.playSound(racer.player, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, last ? 1.6f : 1.2f);
            music.setFast(racer.player, last);
        }
    }

    private void finish(R racer) {
        racer.finishTicks = raceTicks;
        rank();
        String time = Records.time(racer.finalTicks());
        tell(racer.name + " ist im Ziel: " + time);
        if (!racer.isHuman()) {
            return;
        }
        if (racers.stream().filter(other -> other.isHuman() && other.isFinished()).count() == 1) {
            phaseEnd = Math.min(phaseEnd, tick + FINISH_WINDOW);
        }
        music.setFast(racer.player, false);
        title(racer.player, Component.text("Ziel! Platz " + racer.place, NamedTextColor.GOLD, TextDecoration.BOLD),
            Component.text(time, NamedTextColor.WHITE));
        racer.player.playSound(racer.player, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
        if (records.submit(track, racer.name, racer.finalTicks())) {
            tell("★ Neuer Streckenrekord von " + racer.name + ": " + time);
        }
    }

    void rank() {
        List<R> order = standings();
        for (int i = 0; i < order.size(); i++) {
            order.get(i).place = i + 1;
        }
    }

    List<R> standings() {
        return racers.stream().sorted(Racer.ORDER).toList();
    }

    private void startCeremony() {
        phase = Phase.CEREMONY;
        phaseEnd = tick + CEREMONY_TICKS;
        rank();
        updateSidebar();
        List<R> order = standings();
        title(Component.text(order.getFirst().name, NamedTextColor.GOLD, TextDecoration.BOLD),
            Component.text("gewinnt auf " + track.title + "!", NamedTextColor.AQUA));
        Component result = Component.text("❄ Ergebnis: " + track.title, NamedTextColor.AQUA);
        for (R racer : order) {
            String time = racer.isFinished() ? Records.time(racer.finalTicks())
                + (racer.bonusTicks() > 0 ? " (-" + racer.bonusTicks() / SECOND + " s Bonus)" : "") : "nicht im Ziel";
            result = result.appendNewline()
                .append(Component.text(racer.place + ". ", NamedTextColor.GRAY))
                .append(Component.text(racer.name, racer.isHuman() ? NamedTextColor.WHITE : NamedTextColor.GRAY))
                .append(Component.text("  " + time, NamedTextColor.GOLD));
        }
        for (Player player : players()) {
            player.sendMessage(result);
            player.sendMessage(info(records.describe(track)));
            music.setFast(player, false);
            music.interlude(player, Songs.WE_WISH_YOU);
        }
    }

    private void tickCeremony(int remaining) {
        if (remaining <= 0) {
            stop();
            return;
        }
        for (R racer : List.copyOf(racers)) {
            if (racer.isHuman() && !racer.player.getWorld().equals(raceWorld.world())) {
                release(racer, false);
            } else if (phase == Phase.CEREMONY) {
                tickRacer(racer);
            }
        }
        if (phase == Phase.CEREMONY && remaining % SECOND == 0 && remaining > 2 * SECOND) {
            for (Player player : players()) {
                firework(player.getLocation().add(0, 3, 0));
            }
        }
    }

    // ---------------------------------------------------------------- Abschied

    /** Beendet alles und bringt jeden zurück. Auch beim Herunterfahren des Servers sicher. */
    void stop() {
        if (phase == Phase.IDLE) {
            return;
        }
        phase = Phase.IDLE;
        task.cancel();
        invited.clear();
        for (R racer : List.copyOf(racers)) {
            try {
                release(racer, true);
            } catch (RuntimeException e) {
                // Ein Fehler bei einem Spieler darf die anderen nicht festhalten
                plugin.getLogger().log(Level.SEVERE, "Rückkehr von " + racer.name + " fehlgeschlagen", e);
            }
        }
        props.forEach(Entity::remove);
        props.clear();
        raceWorld.keepLoaded(track, false);
    }

    /** Nimmt jemanden aus dem Rennen und gibt ihm alles zurück, mit Rückflug oder sofort. */
    void release(R racer, boolean fly) {
        if (!forget(racer)) {
            return;
        }
        if (racer.isHuman()) {
            Player player = racer.player;
            player.hideBossBar(racer.bar);
            player.setScoreboard(racer.previousBoard);
            music.setFast(player, false);
            if (fly) {
                homeFlight.start(player);
            } else if (!snapshots.restore(player)) {
                player.sendMessage(info("Rückkehr hat nicht geklappt. Verbinde dich neu, dein Inventar ist gesichert."));
            }
        }
        stopIfDeserted();
    }

    /** Beim Verbindungsabbruch: Das Inventar kommt beim nächsten Beitritt aus der Sicherung zurück. */
    void disconnected(Player player) {
        invited.remove(player.getUniqueId());
        R racer = find(player);
        if (racer != null && forget(racer)) {
            stopIfDeserted();
        }
    }

    private boolean forget(R racer) {
        if (!racers.remove(racer)) {
            return false;
        }
        dismounting = true;
        try {
            if (racer.isHuman()) {
                racer.player.leaveVehicle();
            }
            removeMount(racer);
        } finally {
            dismounting = false;
        }
        sidebar.getScoreboard().resetScores(racer.name);
        return true;
    }

    private void stopIfDeserted() {
        if (phase != Phase.IDLE && racers.stream().noneMatch(Racer::isHuman)) {
            stop();
        }
    }

    // --------------------------------------------------------------- Anzeige

    private void showStatus() {
        for (R racer : racers) {
            if (!racer.isHuman()) {
                continue;
            }
            racer.player.sendActionBar(racer.backwards > SECOND && !racer.isFinished()
                ? Component.text("⟲ Falsche Richtung!", NamedTextColor.RED, TextDecoration.BOLD) : status(racer));
            racer.bar.progress((float) Math.clamp(racer.progress / (track.length * track.laps), 0, 1));
            racer.bar.name(Component.text("Platz " + racer.place + "/" + racers.size() + "   Runde "
                + Math.min(racer.lap + 1, track.laps) + "/" + track.laps + "   " + Records.time(
                    racer.isFinished() ? racer.finishTicks : raceTicks), NamedTextColor.AQUA));
            racer.bar.color(racer.place == 1 ? BossBar.Color.YELLOW : BossBar.Color.BLUE);
        }
    }

    private void updateSidebar() {
        for (R racer : racers) {
            var score = sidebar.getScore(racer.name);
            score.setScore(100 - racer.place);
            score.customName(Component.text(racer.place + ". ", NamedTextColor.GRAY)
                .append(Component.text(racer.name, racer.isHuman() ? NamedTextColor.WHITE : NamedTextColor.GRAY))
                .append(Component.text(racer.isFinished() ? "  Ziel" : "  R" + (racer.lap + 1), NamedTextColor.GOLD)));
        }
    }

    private void snowfall() {
        for (Player player : players()) {
            player.spawnParticle(org.bukkit.Particle.SNOWFLAKE, player.getLocation().add(0, 5, 0), 20, 10, 3, 10, 0.01);
        }
    }

    private void firework(Location location) {
        props.add(raceWorld.world().spawn(location, Firework.class, firework -> {
            var meta = firework.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.STAR)
                .withColor(Color.RED, Color.GREEN, Color.WHITE).withFade(Color.AQUA).withTrail().build());
            meta.setPower(1);
            firework.setFireworkMeta(meta);
            firework.setPersistent(false);
        }));
    }

    // --------------------------------------------------------------- Abfragen

    R find(Entity player) {
        for (R racer : racers) {
            if (racer.isHuman() && racer.player.getUniqueId().equals(player.getUniqueId())) {
                return racer;
            }
        }
        return null;
    }

    String title() {
        return title;
    }

    boolean isActive() {
        return phase != Phase.IDLE;
    }

    boolean isRacing(Entity player) {
        return find(player) != null;
    }

    boolean isPlaying(Player player) {
        return invited.contains(player.getUniqueId()) || isRacing(player);
    }

    boolean mayDismount(Entity player) {
        return dismounting || !isRacing(player);
    }

    void use(Player player) {
        R racer = find(player);
        if (racer != null && phase == Phase.RUNNING && !racer.isFinished()) {
            onUse(racer);
        }
    }

    List<Player> players() {
        return racers.stream().filter(Racer::isHuman).map(racer -> racer.player).toList();
    }

    void tell(String text) {
        players().forEach(player -> player.sendMessage(info(text)));
    }

    private void title(Component title, Component subtitle) {
        players().forEach(player -> title(player, title, subtitle));
    }

    static void title(Player player, Component title, Component subtitle) {
        player.showTitle(Title.title(title, subtitle,
            Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1200), Duration.ofMillis(300))));
    }

    private void sound(Sound sound, float volume, float pitch) {
        players().forEach(player -> player.playSound(player, sound, volume, pitch));
    }

    static Component info(String text) {
        return Component.text("❄ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE));
    }
}
