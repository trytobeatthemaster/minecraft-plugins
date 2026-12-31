package io.github.trytobeatthemaster.serverplugin.schneeball;

import io.github.trytobeatthemaster.serverplugin.AbortCommand;
import io.github.trytobeatthemaster.serverplugin.HomeFlight;
import io.github.trytobeatthemaster.serverplugin.geld.GameReward;
import io.github.trytobeatthemaster.serverplugin.geld.Purse;
import io.github.trytobeatthemaster.serverplugin.geld.Source;
import io.github.trytobeatthemaster.serverplugin.musik.MusicPlayer;
import io.github.trytobeatthemaster.serverplugin.musik.Songs;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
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
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Snowman;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.util.Vector;

/** Ablauf einer Runde "Frostkönig": Einladung, Hochwurf, Countdown, Schlacht, Siegerehrung, Rückkehr. */
final class SnowballGame {

    enum Phase { IDLE, INVITE, FLIGHT, COUNTDOWN, RUNNING, CEREMONY }

    private static final int SECOND = 20;
    private static final int INVITE_TICKS = 15 * SECOND;
    private static final int COUNTDOWN_TICKS = 4 * SECOND;
    private static final int FLIGHT_TICKS = 6 * SECOND;
    private static final int LANDING_TICKS = 3 * SECOND;
    private static final int DROP_HEIGHT = 13;
    private static final double MAX_FLIGHT_SPEED = 2.2;
    private static final double MAX_FLIGHT_DISTANCE = 90;
    private static final double ARENA_LEAVE_DISTANCE = 60;
    private static final int ROUND_TICKS = 120 * SECOND;
    private static final int CEREMONY_TICKS = 8 * SECOND;
    private static final int FINALE_TICKS = 30 * SECOND;
    private static final int BLIZZARD_START = 70 * SECOND;
    private static final int BLIZZARD_END = 50 * SECOND;

    private static final int MAX_SNOWBALLS = 16;
    private static final int FREEZE_TICKS = 3 * SECOND;
    private static final int PROTECTION_TICKS = 2 * SECOND;
    private static final int HIT_COOLDOWN = 4;
    /** So viele Leben kostet eine Salve aus Bogen oder Flinte höchstens. */
    private static final int MAX_VOLLEY_HITS = 2;
    private static final double MIN_BOW_FORCE = 0.2;
    private static final int TOSS_MIN_TICKS = 8;
    private static final int TOSS_MAX_TICKS = 3 * SECOND;
    private static final int PUSH_CREDIT_TICKS = 5 * SECOND;
    private static final double AVALANCHE_RADIUS = 3.5;
    private static final int MAX_GIFTS = 4;

    /** Zustand eines Mitspielers. Alle Zeiten sind Werte von {@link #tick}. */
    private static final class Fighter {
        final Player player;
        final Location spawn;
        final Scoreboard previousBoard;
        int frozenUntil;
        int protectedUntil;
        int tripleUntil;
        int avalancheBalls;
        boolean mirror;
        UUID lastAttacker;
        int lastHitAt = -1000;
        BlockDisplay ice;
        /** Seit wann der Spieler nach dem letzten Leben durch die Luft fliegt, 0 = gar nicht. */
        int tossedAt;
        int lastVolley;
        int volleyHits;
        int hitsLanded;
        int freezes;
        int flightStart;
        int dropStart;
        boolean landed;

        Fighter(Player player, Location spawn) {
            this.player = player;
            this.spawn = spawn;
            this.previousBoard = player.getScoreboard();
        }
    }

    private final Plugin plugin;
    private final Arena arena;
    private final SnapshotStore snapshots;
    private final MusicPlayer music;
    private final HomeFlight homeFlight;
    private final Purse purse;
    private final NamespacedKey giftKey;
    private final NamespacedKey avalancheKey;
    private final NamespacedKey volleyKey;

    private final Set<UUID> invited = new LinkedHashSet<>();
    private final Map<UUID, Fighter> fighters = new LinkedHashMap<>();
    /** Alles, was das Spiel selbst in die Welt setzt, damit es am Ende wieder verschwindet. */
    private final Set<Entity> props = new HashSet<>();
    private Predicate<Player> busyElsewhere = player -> false;
    private Phase phase = Phase.IDLE;
    private int tick;
    private int phaseEnd;
    private BukkitTask task;
    private Scoring scoring = new Scoring();
    private BossBar bossBar;
    private Objective sidebar;
    private Objective nameTag;
    private int volley;
    private Snowman target;
    private UUID shownKing;
    private Vector wind = new Vector();
    private boolean spawningExtraBalls;

    SnowballGame(Plugin plugin, Arena arena, SnapshotStore snapshots, MusicPlayer music, HomeFlight homeFlight,
                 Purse purse) {
        this.plugin = plugin;
        this.arena = arena;
        this.snapshots = snapshots;
        this.music = music;
        this.homeFlight = homeFlight;
        this.purse = purse;
        this.giftKey = new NamespacedKey(plugin, "geschenk");
        this.avalancheKey = new NamespacedKey(plugin, "lawine");
        this.volleyKey = new NamespacedKey(plugin, "salve");
    }

    // ------------------------------------------------------------ Einladung

    /** Wer woanders mitspielt oder angemeldet ist, darf hier nicht beitreten. */
    void setBusyElsewhere(Predicate<Player> busyElsewhere) {
        this.busyElsewhere = busyElsewhere;
    }

    /** Startet eine Einladung oder tritt der laufenden bei. */
    void join(Player player) {
        if (fighters.containsKey(player.getUniqueId())) {
            player.sendMessage(info("Du spielst schon mit!"));
            return;
        }
        if (snapshots.exists(player)) {
            player.sendMessage(info("Du steckst noch in einem anderen Spiel."));
            return;
        }
        if (busyElsewhere.test(player)) {
            player.sendMessage(info("Du bist schon bei einem anderen Spiel dabei."));
            return;
        }
        if (phase != Phase.IDLE && phase != Phase.INVITE) {
            player.sendMessage(info("Es läuft gerade eine Runde. Gleich danach kannst du wieder starten."));
            return;
        }
        if (player.isDead()) {
            player.sendMessage(info("Du musst erst wieder aufstehen."));
            return;
        }
        if (phase == Phase.IDLE) {
            if (!arena.raise(player.getLocation())) {
                player.sendMessage(info("Über dir ist kein Platz für die Schneeinsel. Versuch es ein Stück weiter."));
                return;
            }
            phase = Phase.INVITE;
            tick = 0;
            phaseEnd = INVITE_TICKS;
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
            Bukkit.broadcast(Component.text()
                .append(Component.text("❄ ", NamedTextColor.AQUA))
                .append(Component.text(player.getName(), NamedTextColor.GOLD))
                .append(Component.text(" ruft zur Schneeballschlacht! Schau nach oben! ", NamedTextColor.WHITE))
                .append(Component.text("[MITMACHEN]", NamedTextColor.GREEN, TextDecoration.BOLD)
                    .clickEvent(ClickEvent.runCommand("/schneeball"))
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

    /** Warum gerade niemand mitmachen kann, sonst null. */
    String problem() {
        return phase == Phase.IDLE || phase == Phase.INVITE ? null : "Hier läuft gerade eine Runde.";
    }

    /** Nimmt alle ohne Nachfrage auf und startet in wenigen Sekunden. */
    void startWith(List<Player> players) {
        players.forEach(this::join);
        if (phase == Phase.INVITE) {
            phaseEnd = Math.min(phaseEnd, tick + 3 * SECOND);
        }
    }

    void leave(Player player) {
        if (invited.remove(player.getUniqueId())) {
            player.sendMessage(info("Du bist nicht mehr dabei."));
        } else if (fighters.containsKey(player.getUniqueId())) {
            sendHome(player);
            player.sendMessage(info("Du hast die Schneeballschlacht verlassen."));
        } else {
            player.sendMessage(info("Du spielst gerade nicht mit."));
        }
    }

    // ---------------------------------------------------------- Rundenablauf

    private void tick() {
        tick++;
        int remaining = phaseEnd - tick;
        switch (phase) {
            case INVITE -> tickInvite(remaining);
            case FLIGHT -> tickFlight();
            case COUNTDOWN -> tickCountdown(remaining);
            case RUNNING -> tickRound(remaining);
            case CEREMONY -> tickCeremony(remaining);
            case IDLE -> { }
        }
    }

    private void tickInvite(int remaining) {
        arena.buildStep();
        invited.removeIf(id -> Bukkit.getPlayer(id) == null);
        if (invited.isEmpty()) {
            stop();
            return;
        }
        boolean everyoneIn = invited.size() == Bukkit.getOnlinePlayers().size();
        if (remaining <= 0 || (everyoneIn && tick >= 2 * SECOND)) {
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
        scoring = new Scoring();
        shownKing = null;
        arena.finishBuilding();
        setUpDisplays();
        for (int i = 0; i < players.size(); i++) {
            enter(players.get(i), arena.spawn(i, players.size()));
        }
        if (fighters.isEmpty()) {
            stop();
            return;
        }
        updateSidebar();
        phase = Phase.FLIGHT;
        title(Component.text("Festhalten!", NamedTextColor.AQUA, TextDecoration.BOLD),
            Component.text("Es geht nach oben", NamedTextColor.WHITE));
        for (Fighter fighter : fighters.values()) {
            fighter.player.getWorld().spawnParticle(Particle.CLOUD, fighter.player.getLocation(), 60, 0.6, 0.2, 0.6, 0.15);
            fighter.player.playSound(fighter.player, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1f, 0.8f);
            fighter.player.sendMessage(AbortCommand.hint());
        }
    }

    // ------------------------------------------------------------- Hochwurf

    /**
     * Im Zuschauermodus fliegt jeder durch Decken und Insel hindurch nach oben, ohne Teleport.
     * Über der Insel geht es zurück in den Abenteuermodus, und man fällt auf den Schnee.
     */
    private void tickFlight() {
        boolean everyoneLanded = true;
        for (Fighter fighter : List.copyOf(fighters.values())) {
            if (fighter.dropStart == 0) {
                rise(fighter);
            } else if (!fighter.landed) {
                drop(fighter);
            }
            everyoneLanded &= fighter.landed;
        }
        if (everyoneLanded && phase == Phase.FLIGHT) {
            phase = Phase.COUNTDOWN;
            phaseEnd = tick + COUNTDOWN_TICKS;
        }
    }

    private void rise(Fighter fighter) {
        Player player = fighter.player;
        Location top = fighter.spawn.clone().add(0, DROP_HEIGHT, 0);
        int time = tick - fighter.flightStart;
        Location now = player.getLocation();
        double distance = now.getWorld().equals(top.getWorld()) ? now.distance(top) : Double.POSITIVE_INFINITY;
        if (distance < 1.8 || time > FLIGHT_TICKS) {
            if (distance > 5) {
                top.setYaw(now.getYaw());
                top.setPitch(now.getPitch());
                player.teleport(top);
            }
            player.setGameMode(GameMode.ADVENTURE);
            player.setAllowFlight(false);
            player.setVelocity(new Vector(0, 0.15, 0));
            fighter.dropStart = tick;
            return;
        }
        // Sanft anfahren, oben sanft abbremsen
        double speed = Math.min(Math.min(0.3 + time * 0.1, MAX_FLIGHT_SPEED), 0.35 + distance * 0.18);
        player.setVelocity(top.toVector().subtract(now.toVector()).normalize().multiply(speed));
        now.getWorld().spawnParticle(Particle.SNOWFLAKE, now, 10, 0.4, 0.4, 0.4, 0.05);
        if (time % 4 == 0) {
            player.playSound(player, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, Math.min(2f, 0.6f + time * 0.03f));
        }
    }

    private void drop(Fighter fighter) {
        Player player = fighter.player;
        player.setFallDistance(0);
        boolean onSnow = player.getLocation().getY() <= arena.groundY() + 0.2;
        if (!onSnow && tick - fighter.dropStart <= LANDING_TICKS) {
            return;
        }
        if (!onSnow || arena.isBelow(player.getLocation())) {
            player.teleport(fighter.spawn);
        }
        fighter.landed = true;
        Location feet = player.getLocation();
        arena.world().spawnParticle(Particle.CLOUD, feet, 50, 0.8, 0.1, 0.8, 0.12);
        arena.world().spawnParticle(Particle.ITEM_SNOWBALL, feet, 40, 0.8, 0.3, 0.8, 0.1);
        arena.world().playSound(feet, Sound.BLOCK_SNOW_BREAK, 2f, 0.5f);
        player.setPlayerTime(13_000, false);
    }

    private void enter(Player player, Location spawn) {
        if (snapshots.exists(player)) {
            // Eine alte Sicherung nie überschreiben, darin liegt das echte Inventar
            player.sendMessage(info("Dein Inventar aus der letzten Runde ist noch gesichert. Bitte neu verbinden."));
            return;
        }
        player.closeInventory();
        player.leaveVehicle();
        player.eject();
        if (!snapshots.save(player)) {
            player.sendMessage(info("Dein Inventar konnte nicht gesichert werden, deshalb bleibst du hier."));
            return;
        }
        // Wer in der Nähe ist, fliegt direkt los. Alle anderen starten unter der Insel.
        if (arena.horizontalDistance(player.getLocation()) > MAX_FLIGHT_DISTANCE && !player.teleport(arena.launchPad())) {
            snapshots.discard(player);
            player.sendMessage(info("Teleport zur Arena wurde verhindert."));
            return;
        }
        Fighter fighter = new Fighter(player, spawn);
        fighters.put(player.getUniqueId(), fighter);
        scoring.add(player.getUniqueId());

        player.getInventory().clear();
        player.clearActivePotionEffects();
        player.setGameMode(GameMode.SPECTATOR);
        fighter.flightStart = tick;
        player.setFireTicks(0);
        player.setGlowing(false);
        player.setFoodLevel(20);
        player.getInventory().setHeldItemSlot(0);
        player.getInventory().setItem(0, new ItemStack(Material.SNOWBALL, MAX_SNOWBALLS));
        player.getInventory().setItem(1, Weapon.BOGEN.item());
        player.getInventory().setItem(2, Weapon.FLINTE.item());
        player.getInventory().setItem(9, new ItemStack(Material.ARROW));
        resetCooldowns(player);
        showLives(fighter);
        player.setScoreboard(sidebar.getScoreboard());
        player.showBossBar(bossBar);
    }

    private void tickCountdown(int remaining) {
        if (remaining > 0) {
            if (remaining % SECOND == 0) {
                title(Component.text(remaining / SECOND, NamedTextColor.AQUA),
                    Component.text("5 Leben. Slot 1 Bälle, Slot 2 Bogen, Slot 3 Flinte", NamedTextColor.WHITE));
                sound(Sound.BLOCK_NOTE_BLOCK_BELL, 1f, 1f);
            }
            return;
        }
        phase = Phase.RUNNING;
        phaseEnd = tick + ROUND_TICKS;
        title(Component.text("Schneeballschlacht!", NamedTextColor.GREEN, TextDecoration.BOLD),
            Component.text("Fang die Geschenke vom Himmel", NamedTextColor.WHITE));
        sound(Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.4f);
        spawnTarget();
    }

    private void tickRound(int remaining) {
        if (remaining <= 0) {
            startCeremony();
            return;
        }
        boolean finale = remaining <= FINALE_TICKS;
        for (Fighter fighter : List.copyOf(fighters.values())) {
            tickFighter(fighter);
        }
        if (remaining % 10 == 0) {
            refillSnowballs();
            showStatus();
            winterParticles();
            giftParticles();
        }
        if (remaining % (finale ? 5 * SECOND : 9 * SECOND) == 0) {
            dropGift();
        }
        if (remaining % (6 * SECOND) == 0) {
            moveTarget();
        }
        if (remaining % SECOND == 0) {
            updateBossBar(remaining, finale);
        }

        if (remaining == BLIZZARD_START) {
            double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
            wind = new Vector(Math.cos(angle), 0, Math.sin(angle));
            title(Component.text("Schneesturm!", NamedTextColor.WHITE, TextDecoration.BOLD),
                Component.text("Halt dich fest, der Wind schiebt dich", NamedTextColor.GRAY));
            sound(Sound.ITEM_ELYTRA_FLYING, 0.4f, 0.8f);
        }
        if (remaining < BLIZZARD_START && remaining > BLIZZARD_END) {
            tickBlizzard();
        }
        if (remaining == FINALE_TICKS) {
            players().forEach(player -> music.setFast(player, true));
            title(Component.text("FINALE!", NamedTextColor.RED, TextDecoration.BOLD),
                Component.text("Alle Punkte zählen doppelt", NamedTextColor.GOLD));
            sound(Sound.ENTITY_PLAYER_LEVELUP, 1f, 0.8f);
        }
        if (finale && remaining <= 5 * SECOND && remaining % SECOND == 0) {
            sound(Sound.BLOCK_NOTE_BLOCK_CHIME, 1f, 1f);
        }
    }

    private void tickFighter(Fighter fighter) {
        Player player = fighter.player;
        if (arena.horizontalDistance(player.getLocation()) > ARENA_LEAVE_DISTANCE) {
            release(player); // hat sich wegteleportiert
            return;
        }
        if (arena.isBelow(player.getLocation())) {
            fell(fighter);
        }
        if (fighter.tossedAt > 0) {
            tickToss(fighter);
        } else if (isFrozen(fighter)) {
            player.setFreezeTicks(player.getMaxFreezeTicks());
            int left = fighter.frozenUntil - tick;
            if (left % SECOND == 0) {
                flash(player, Component.text("Eingefroren!", NamedTextColor.AQUA, TextDecoration.BOLD),
                    Component.text("Weiter in " + left / SECOND, NamedTextColor.WHITE), SECOND);
            }
        } else if (fighter.ice != null) {
            thaw(fighter);
            flash(player, Component.empty(), Component.text("Weiter geht's! Kurz geschützt", NamedTextColor.GREEN), SECOND);
            updateSidebar();
        } else if (tick < fighter.protectedUntil && tick % 4 == 0) {
            // Für alle sichtbar: Dieser Spieler ist gerade nicht zu treffen
            arena.world().spawnParticle(Particle.END_ROD, player.getLocation().add(0, 1, 0), 3, 0.4, 0.7, 0.4, 0.01);
        }
    }

    private void tickBlizzard() {
        if (tick % 2 != 0) {
            return;
        }
        for (Fighter fighter : fighters.values()) {
            if (isOut(fighter)) {
                continue;
            }
            Player player = fighter.player;
            player.setVelocity(player.getVelocity().add(wind.clone().multiply(0.035)));
            player.spawnParticle(Particle.CLOUD, player.getEyeLocation(), 12, 5, 2.5, 5, 0.02);
            player.spawnParticle(Particle.SNOWFLAKE, player.getEyeLocation(), 40, 6, 3, 6, 0.08);
        }
    }

    private void startCeremony() {
        phase = Phase.CEREMONY;
        phaseEnd = tick + CEREMONY_TICKS;
        fighters.values().forEach(this::thaw);
        clearProps();
        updateSidebar();

        List<UUID> winners = scoring.winners();
        String names = String.join(" & ", winners.stream().map(id -> fighters.get(id).player.getName()).toList());
        title(Component.text(names, NamedTextColor.GOLD, TextDecoration.BOLD),
            Component.text(winners.size() == 1 ? "ist der Frostkönig!" : "teilen sich die Krone!", NamedTextColor.AQUA));
        sound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
        for (Player player : players()) {
            music.setFast(player, false);
            music.interlude(player, Songs.WE_WISH_YOU);
        }

        Component result = Component.text("❄ Ergebnis der Schneeballschlacht", NamedTextColor.AQUA);
        int place = 1;
        for (UUID id : scoring.ranking()) {
            result = result.appendNewline()
                .append(Component.text(place++ + ". ", NamedTextColor.GRAY))
                .append(Component.text(fighters.get(id).player.getName(), NamedTextColor.WHITE))
                .append(Component.text("  " + scoring.points(id) + " Punkte", NamedTextColor.GOLD))
                .append(Component.text("  (" + fighters.get(id).hitsLanded + " Treffer, "
                    + fighters.get(id).freezes + "x eingefroren)", NamedTextColor.GRAY));
        }
        for (Player player : players()) {
            player.sendMessage(result);
        }
        for (Fighter fighter : fighters.values()) {
            UUID id = fighter.player.getUniqueId();
            // Wer nur herumstand, bekommt nichts
            if (fighter.hitsLanded > 0 || scoring.points(id) > 0) {
                purse.earn(fighter.player, Source.GAMES, GameReward.amount(scoring.place(id), fighters.size()), "Schneeballschlacht");
            }
        }
    }

    private void tickCeremony(int remaining) {
        if (remaining <= 0) {
            stop();
            return;
        }
        for (Fighter fighter : fighters.values()) {
            if (arena.isBelow(fighter.player.getLocation())) {
                fighter.player.setFallDistance(0);
                fighter.player.teleport(fighter.spawn);
            }
        }
        if (remaining % SECOND == 0 && remaining > 2 * SECOND) {
            for (UUID id : scoring.winners()) {
                Fighter fighter = fighters.get(id);
                if (fighter != null) {
                    firework(fighter.player.getLocation());
                }
            }
        }
    }

    /** Beendet alles und bringt jeden zurück. Auch beim Herunterfahren des Servers sicher. */
    void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        phase = Phase.IDLE;
        invited.clear();
        for (Player player : players()) {
            try {
                sendHome(player);
            } catch (RuntimeException e) {
                // Ein Fehler bei einem Spieler darf die anderen nicht festhalten
                plugin.getLogger().log(Level.SEVERE, "Rückkehr von " + player.getName() + " fehlgeschlagen", e);
            }
        }
        clearProps();
        arena.remove();
    }

    private void clearProps() {
        props.forEach(Entity::remove);
        props.clear();
        target = null;
    }

    /** Nimmt einen Spieler aus der Runde und gibt ihm sofort alles zurück. */
    void release(Player player) {
        if (takeOut(player) && !snapshots.restore(player)) {
            player.sendMessage(info("Rückkehr hat nicht geklappt. Verbinde dich neu, dein Inventar ist gesichert."));
        }
    }

    /** Wie release, aber mit Rückflug. */
    private void sendHome(Player player) {
        if (takeOut(player)) {
            homeFlight.start(player);
        }
    }

    private boolean takeOut(Player player) {
        Fighter fighter = forget(player);
        if (fighter == null) {
            return false;
        }
        player.hideBossBar(bossBar);
        player.setScoreboard(fighter.previousBoard);
        player.resetPlayerTime();
        resetCooldowns(player);
        music.setFast(player, false);
        return true;
    }

    /** Beim Verbindungsabbruch: Das Inventar kommt beim nächsten Beitritt aus der Sicherung zurück. */
    void disconnected(Player player) {
        invited.remove(player.getUniqueId());
        forget(player);
    }

    private Fighter forget(Player player) {
        Fighter fighter = fighters.remove(player.getUniqueId());
        if (fighter == null) {
            return null;
        }
        thaw(fighter);
        scoring.remove(player.getUniqueId());
        sidebar.getScoreboard().resetScores(player.getUniqueId().toString());
        sidebar.getScoreboard().resetScoresFor(player);
        if (phase == Phase.RUNNING) {
            updateCrown();
            updateSidebar();
        }
        if (fighters.isEmpty() && phase != Phase.IDLE) {
            stop();
        }
        return fighter;
    }

    // --------------------------------------------------------------- Treffer

    /** Prüft einen Wurf und ergänzt die Zusatzbälle. Liefert false, wenn er nicht erlaubt ist. */
    boolean onThrow(Player player, Snowball ball) {
        if (spawningExtraBalls) {
            return true;
        }
        Fighter fighter = fighters.get(player.getUniqueId());
        if (fighter == null || phase != Phase.RUNNING || isOut(fighter)) {
            return false;
        }
        if (fighter.avalancheBalls > 0) {
            fighter.avalancheBalls--;
            ball.getPersistentDataContainer().set(avalancheKey, PersistentDataType.BYTE, (byte) 1);
            ball.setItem(new ItemStack(Material.SNOW_BLOCK));
        }
        if (tick < fighter.tripleUntil) {
            spawningExtraBalls = true;
            try {
                for (double angle : new double[] {-0.14, 0.14}) {
                    Vector velocity = ball.getVelocity().rotateAroundY(angle);
                    arena.world().spawn(ball.getLocation(), Snowball.class, extra -> {
                        extra.setShooter(player);
                        extra.setVelocity(velocity);
                        extra.setPersistent(false);
                    });
                }
            } finally {
                spawningExtraBalls = false;
            }
        }
        return true;
    }

    /** Feuert mehrere Schneebälle auf einmal ab. force: wie weit der Bogen gespannt war, 0 bis 1. */
    void shoot(Player player, Weapon weapon, double force) {
        Fighter fighter = fighters.get(player.getUniqueId());
        if (fighter == null || phase != Phase.RUNNING || isOut(fighter)
            || player.hasCooldown(weapon.material) || force < MIN_BOW_FORCE) {
            return;
        }
        int id = ++volley;
        int balls = force > 0.95 ? weapon.balls : 1;
        var random = ThreadLocalRandom.current();
        Vector aim = player.getEyeLocation().getDirection();
        spawningExtraBalls = true;
        try {
            for (int i = 0; i < balls; i++) {
                // Der erste Ball fliegt genau, die übrigen streuen
                double spread = i == 0 ? 0 : weapon.spread;
                Vector velocity = aim.clone().add(new Vector(random.nextGaussian(), random.nextGaussian(),
                    random.nextGaussian()).multiply(spread)).normalize().multiply(weapon.speed * force);
                arena.world().spawn(player.getEyeLocation().subtract(0, 0.1, 0), Snowball.class, ball -> {
                    ball.setShooter(player);
                    ball.setVelocity(velocity);
                    ball.setPersistent(false);
                    ball.getPersistentDataContainer().set(volleyKey, PersistentDataType.INTEGER, id);
                });
            }
        } finally {
            spawningExtraBalls = false;
        }
        player.setCooldown(weapon.material, weapon.cooldownTicks);
        Location muzzle = player.getEyeLocation().add(aim);
        arena.world().spawnParticle(Particle.CLOUD, muzzle, 4 * balls, 0.15, 0.15, 0.15, 0.06);
        arena.world().playSound(muzzle, weapon == Weapon.FLINTE ? Sound.ENTITY_FIREWORK_ROCKET_BLAST
            : Sound.ENTITY_ARROW_SHOOT, 1.2f, 0.7f);
        arena.world().playSound(muzzle, Sound.ENTITY_SNOWBALL_THROW, 1.2f, 0.6f);
    }

    void onImpact(Player shooter, Snowball ball, Entity hitEntity) {
        Fighter attacker = fighters.get(shooter.getUniqueId());
        if (attacker == null || phase != Phase.RUNNING) {
            return;
        }
        Location impact = ball.getLocation();
        Vector direction = ball.getVelocity();
        int salvo = ball.getPersistentDataContainer().getOrDefault(volleyKey, PersistentDataType.INTEGER, 0);
        arena.world().spawnParticle(Particle.ITEM_SNOWBALL, impact, 12, 0.2, 0.2, 0.2, 0.05);

        if (hitEntity != null && hitEntity.equals(target)) {
            hitTarget(attacker);
        }
        if (ball.getPersistentDataContainer().has(avalancheKey)) {
            arena.world().spawnParticle(Particle.CLOUD, impact, 60, 1.5, 0.8, 1.5, 0.05);
            arena.world().playSound(impact, Sound.BLOCK_POWDER_SNOW_BREAK, 2f, 0.6f);
            for (Fighter victim : List.copyOf(fighters.values())) {
                if (victim != attacker
                    && (victim.player.equals(hitEntity)
                        || victim.player.getLocation().distanceSquared(impact) <= AVALANCHE_RADIUS * AVALANCHE_RADIUS)) {
                    Vector away = victim.player.getLocation().toVector().subtract(impact.toVector());
                    hit(attacker, victim, victim.player.equals(hitEntity) ? direction : away, 0, false);
                }
            }
        } else if (hitEntity instanceof Player player) {
            Fighter victim = fighters.get(player.getUniqueId());
            if (victim != null && victim != attacker) {
                hit(attacker, victim, direction, salvo, false);
            }
        }
    }

    /** direction: Flugrichtung des Balls. salvo: Nummer der Salve, 0 bei einem einzelnen Ball. */
    private void hit(Fighter attacker, Fighter victim, Vector direction, int salvo, boolean reflected) {
        boolean sameSalvo = salvo != 0 && salvo == victim.lastVolley;
        if (sameSalvo && (isOut(victim) || victim.volleyHits >= MAX_VOLLEY_HITS)) {
            return; // der Rest derselben Salve
        }
        if (isOut(victim) || tick < victim.protectedUntil) {
            attacker.player.sendActionBar(Component.text(victim.player.getName() + " ist gerade geschützt", NamedTextColor.GRAY));
            attacker.player.playSound(attacker.player, Sound.ITEM_SHIELD_BLOCK, 0.4f, 1.8f);
            return;
        }
        if (!sameSalvo && tick - victim.lastHitAt < HIT_COOLDOWN) {
            return;
        }
        if (victim.mirror && !reflected) {
            victim.mirror = false;
            arena.world().playSound(victim.player.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 1.6f);
            attacker.player.sendMessage(info("Eisspiegel! Dein Ball kam zurück."));
            hit(victim, attacker, direction.clone().multiply(-1), 0, true);
            return;
        }
        victim.volleyHits = sameSalvo ? victim.volleyHits + 1 : 1;
        victim.lastVolley = salvo;
        attacker.hitsLanded++;
        victim.lastHitAt = tick;
        victim.lastAttacker = attacker.player.getUniqueId();

        Scoring.Hit result = scoring.hit(attacker.player.getUniqueId(), victim.player.getUniqueId(), isFinale());
        Vector push = direction.clone().setY(0);
        push = push.lengthSquared() > 0.0001 ? push.normalize() : new Vector();
        if (result.frozen()) {
            attacker.freezes++;
            toss(victim, push);
            tell(attacker.player.getName() + " hat " + victim.player.getName() + " erledigt!");
        } else {
            victim.player.setVelocity(push.clone().multiply(0.6).setY(0.32));
        }
        showHit(attacker, victim, push, result);
        showLives(victim);
        updateCrown();
        updateSidebar();
    }

    /** Beide sollen den Treffer sofort sehen und hören, und alle anderen auch. */
    private void showHit(Fighter attacker, Fighter victim, Vector push, Scoring.Hit result) {
        Player from = attacker.player;
        Player to = victim.player;
        Location chest = to.getLocation().add(0, 1.2, 0);
        arena.world().spawnParticle(Particle.ITEM_SNOWBALL, chest, 40, 0.3, 0.5, 0.3, 0.15);
        arena.world().spawnParticle(Particle.DAMAGE_INDICATOR, chest, 4, 0.3, 0.3, 0.3, 0.1);
        arena.world().playSound(chest, Sound.BLOCK_SNOW_BREAK, 1.5f, 0.7f);

        // Rotes Aufblitzen, die Kamera kippt aus der Richtung des Treffers
        double origin = Math.toDegrees(Math.atan2(push.getX(), -push.getZ()));
        to.playHurtAnimation((float) (origin - to.getLocation().getYaw()));
        to.playSound(to, Sound.ENTITY_PLAYER_HURT_FREEZE, 1f, 1f);
        from.playSound(from, Sound.ENTITY_ARROW_HIT_PLAYER, 0.8f, result.frozen() ? 0.6f : 1.2f);

        Component points = Component.text("  +" + result.points() + (result.kingHit() ? " Königstreffer!" : ""), NamedTextColor.GOLD);
        if (result.frozen()) {
            flash(to, Component.text("Erwischt!", NamedTextColor.RED, TextDecoration.BOLD),
                Component.text(from.getName() + " hat dir das letzte Leben genommen", NamedTextColor.WHITE), 2 * SECOND);
            flash(from, Component.text("ERLEDIGT!", NamedTextColor.GREEN, TextDecoration.BOLD),
                Component.text(to.getName(), NamedTextColor.WHITE).append(points), 2 * SECOND);
            return;
        }
        Component hearts = hearts(scoring.lives(to.getUniqueId()));
        flash(to, Component.text("GETROFFEN!", NamedTextColor.RED, TextDecoration.BOLD),
            Component.text("von " + from.getName() + "  ", NamedTextColor.WHITE).append(hearts), SECOND);
        flash(from, Component.empty(), Component.text("✔ " + to.getName() + "  ", NamedTextColor.GREEN)
            .append(hearts).append(points), SECOND);
    }

    /** Letztes Leben weg: erst in die Luft, eingefroren wird man bei der Landung. */
    private void toss(Fighter fighter, Vector push) {
        fighter.tossedAt = tick;
        fighter.player.setVelocity(push.clone().multiply(0.25).setY(0.95));
        Location feet = fighter.player.getLocation();
        arena.world().spawnParticle(Particle.CLOUD, feet, 40, 0.4, 0.1, 0.4, 0.12);
        arena.world().playSound(feet, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.2f, 0.8f);
    }

    private void tickToss(Fighter fighter) {
        Player player = fighter.player;
        int time = tick - fighter.tossedAt;
        player.setFallDistance(0);
        arena.world().spawnParticle(Particle.SNOWFLAKE, player.getLocation().add(0, 1, 0), 6, 0.3, 0.6, 0.3, 0.03);
        boolean landed = time >= TOSS_MIN_TICKS && ((Entity) player).isOnGround();
        if (landed || time > TOSS_MAX_TICKS) {
            freeze(fighter);
        }
    }

    private void freeze(Fighter fighter) {
        fighter.tossedAt = 0;
        fighter.frozenUntil = tick + FREEZE_TICKS;
        fighter.protectedUntil = fighter.frozenUntil + PROTECTION_TICKS;
        Player player = fighter.player;
        player.setVelocity(new Vector());
        Location corner = player.getLocation().add(-0.5, 0, -0.5);
        corner.setYaw(0);
        corner.setPitch(0);
        fighter.ice = arena.world().spawn(corner, BlockDisplay.class, display -> {
            display.setBlock(Material.ICE.createBlockData());
            var transformation = display.getTransformation();
            transformation.getScale().set(1f, 2.1f, 1f);
            display.setTransformation(transformation);
            display.setPersistent(false);
        });
        props.add(fighter.ice);
        // Der Eingefrorene soll noch etwas sehen können
        player.hideEntity(plugin, fighter.ice);
        flash(player, Component.text("Eingefroren!", NamedTextColor.AQUA, TextDecoration.BOLD),
            Component.text("Weiter in " + FREEZE_TICKS / SECOND, NamedTextColor.WHITE), SECOND);
        arena.world().spawnParticle(Particle.ITEM_SNOWBALL, player.getLocation().add(0, 1, 0), 60, 0.5, 0.9, 0.5, 0.1);
        arena.world().playSound(corner, Sound.BLOCK_GLASS_BREAK, 1.5f, 0.6f);
    }

    private void thaw(Fighter fighter) {
        fighter.frozenUntil = 0;
        fighter.tossedAt = 0;
        fighter.player.setFreezeTicks(0);
        showLives(fighter);
        if (fighter.ice != null) {
            fighter.ice.getWorld().spawnParticle(Particle.SNOWFLAKE, fighter.player.getLocation().add(0, 1, 0), 30, 0.4, 0.8, 0.4, 0.05);
            fighter.ice.remove();
            fighter.ice = null;
        }
    }

    private void fell(Fighter fighter) {
        if (fighter.tossedAt > 0) {
            // Beim Hochwerfen über den Rand geflogen: Die Punkte gab es schon, eingefroren wird er trotzdem
            fighter.player.setFallDistance(0);
            fighter.player.teleport(arena.randomSpot());
            freeze(fighter);
            return;
        }
        Fighter pusher = fighter.lastAttacker == null ? null : fighters.get(fighter.lastAttacker);
        if (pusher != null && tick - fighter.lastHitAt <= PUSH_CREDIT_TICKS) {
            scoring.change(fighter.lastAttacker, isFinale() ? 4 : 2);
            tell(pusher.player.getName() + " hat " + fighter.player.getName() + " von der Insel gefegt!");
        } else {
            scoring.change(fighter.player.getUniqueId(), -1);
            tell(fighter.player.getName() + " ist von der Insel gerutscht.");
        }
        fighter.lastAttacker = null;
        thaw(fighter);
        fighter.player.setFallDistance(0);
        fighter.player.setVelocity(new Vector());
        fighter.player.teleport(arena.randomSpot());
        fighter.protectedUntil = tick + PROTECTION_TICKS;
        updateCrown();
        updateSidebar();
    }

    // -------------------------------------------------------- Frecher Schneemann

    private void spawnTarget() {
        target = arena.world().spawn(arena.randomSpot(), Snowman.class, snowman -> {
            snowman.setAI(false);
            snowman.setSilent(true);
            snowman.setPersistent(false);
            snowman.customName(Component.text("Frecher Schneemann (+2)", NamedTextColor.YELLOW));
            snowman.setCustomNameVisible(true);
        });
        props.add(target);
    }

    private void moveTarget() {
        if (target == null || !target.isValid()) {
            spawnTarget();
            return;
        }
        arena.world().spawnParticle(Particle.CLOUD, target.getLocation().add(0, 1, 0), 20, 0.4, 0.8, 0.4, 0.02);
        target.teleport(arena.randomSpot());
    }

    private void hitTarget(Fighter attacker) {
        int points = isFinale() ? 4 : 2;
        scoring.change(attacker.player.getUniqueId(), points);
        attacker.player.sendActionBar(Component.text("+" + points + "  Schneemann erwischt!", NamedTextColor.YELLOW));
        attacker.player.playSound(attacker.player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.8f);
        moveTarget();
        updateCrown();
        updateSidebar();
    }

    // ------------------------------------------------------------- Geschenke

    private void dropGift() {
        if (gifts().size() >= MAX_GIFTS) {
            return;
        }
        Material wrapping = ThreadLocalRandom.current().nextBoolean() ? Material.RED_SHULKER_BOX : Material.LIME_SHULKER_BOX;
        props.add(arena.world().spawn(arena.randomSpot().add(0, 14, 0), Item.class, item -> {
            item.setItemStack(new ItemStack(wrapping));
            item.getPersistentDataContainer().set(giftKey, PersistentDataType.BYTE, (byte) 1);
            item.setVelocity(new Vector());
            item.setPersistent(false);
            item.setGlowing(true);
            item.customName(Component.text("Geschenk", NamedTextColor.GREEN));
            item.setCustomNameVisible(true);
        }));
        sound(Sound.BLOCK_NOTE_BLOCK_CHIME, 0.7f, 1.8f);
    }

    void onPickup(Player player, Item item) {
        Fighter fighter = fighters.get(player.getUniqueId());
        if (fighter == null || phase != Phase.RUNNING || isOut(fighter)
            || !item.getPersistentDataContainer().has(giftKey)) {
            return;
        }
        item.remove();
        Gift gift = Gift.values()[ThreadLocalRandom.current().nextInt(Gift.values().length)];
        switch (gift) {
            case DREIFACHWURF -> fighter.tripleUntil = tick + 10 * SECOND;
            case LAWINE -> fighter.avalancheBalls = 3;
            case RENTIER -> {
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 8 * SECOND, 1, false, false));
                player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 8 * SECOND, 1, false, false));
            }
            case SPIEGEL -> fighter.mirror = true;
            case KOHLE -> {
                player.getInventory().remove(Material.SNOWBALL);
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 4 * SECOND, 1, false, false));
            }
        }
        player.sendMessage(Component.text("★ " + gift.title + ": ", gift.color, TextDecoration.BOLD)
            .append(Component.text(gift.description, NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false)));
        player.playSound(player, gift == Gift.KOHLE ? Sound.ENTITY_VILLAGER_NO : Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.5f);
    }

    // --------------------------------------------------------------- Anzeige

    private void setUpDisplays() {
        bossBar = BossBar.bossBar(Component.text("Frostkönig", NamedTextColor.AQUA), 1f,
            BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
        Scoreboard board = Bukkit.getScoreboardManager().getNewScoreboard();
        sidebar = board.registerNewObjective("frostkoenig", Criteria.DUMMY,
            Component.text("❄ Frostkönig ❄", NamedTextColor.AQUA, TextDecoration.BOLD));
        sidebar.setDisplaySlot(DisplaySlot.SIDEBAR);
        nameTag = board.registerNewObjective("leben", Criteria.DUMMY, Component.empty());
        nameTag.setDisplaySlot(DisplaySlot.BELOW_NAME);
    }

    private void updateBossBar(int remaining, boolean finale) {
        int seconds = remaining / SECOND;
        bossBar.progress(Math.clamp(remaining / (float) ROUND_TICKS, 0f, 1f));
        bossBar.color(finale ? BossBar.Color.RED : BossBar.Color.BLUE);
        bossBar.name(Component.text("%s  %d:%02d".formatted(finale ? "FINALE x2" : "Frostkönig", seconds / 60, seconds % 60),
            finale ? NamedTextColor.RED : NamedTextColor.AQUA));
    }

    private void updateSidebar() {
        for (Fighter fighter : fighters.values()) {
            UUID id = fighter.player.getUniqueId();
            boolean king = id.equals(scoring.king());
            Component lives = isOut(fighter) ? Component.text("❄ eingefroren", NamedTextColor.AQUA) : hearts(scoring.lives(id));
            var tag = nameTag.getScoreFor(fighter.player);
            tag.setScore(scoring.lives(id));
            tag.numberFormat(NumberFormat.fixed(lives));
            var score = sidebar.getScore(id.toString());
            score.setScore(scoring.points(id));
            score.customName(Component.text((king ? "♛ " : "") + fighter.player.getName() + " ",
                king ? NamedTextColor.GOLD : NamedTextColor.WHITE).append(lives));
        }
    }

    private void updateCrown() {
        UUID king = scoring.king();
        if (java.util.Objects.equals(king, shownKing)) {
            return;
        }
        shownKing = king;
        for (Fighter fighter : fighters.values()) {
            boolean crowned = fighter.player.getUniqueId().equals(king);
            fighter.player.getInventory().setHelmet(crowned ? new ItemStack(Material.GOLDEN_HELMET) : null);
            fighter.player.setGlowing(crowned);
            if (crowned) {
                tell("♛ " + fighter.player.getName() + " ist jetzt Frostkönig. Treffer zählen doppelt!");
            }
        }
    }

    private void showStatus() {
        for (Fighter fighter : fighters.values()) {
            if (isOut(fighter)) {
                continue;
            }
            Component status = Component.text("Leben ", NamedTextColor.WHITE)
                .append(hearts(scoring.lives(fighter.player.getUniqueId())));
            if (tick < fighter.tripleUntil) {
                status = status.append(Component.text("  Dreifach", Gift.DREIFACHWURF.color));
            }
            if (fighter.avalancheBalls > 0) {
                status = status.append(Component.text("  Lawine x" + fighter.avalancheBalls, Gift.LAWINE.color));
            }
            if (fighter.mirror) {
                status = status.append(Component.text("  Spiegel", Gift.SPIEGEL.color));
            }
            fighter.player.sendActionBar(status);
        }
    }

    private static Component hearts(int lives) {
        return Component.text("❤".repeat(lives), NamedTextColor.RED)
            .append(Component.text("❤".repeat(Scoring.LIVES - lives), NamedTextColor.DARK_GRAY));
    }

    /** Die normale Herzleiste zeigt die Leben: Jeder Treffer kostet zwei Herzen. */
    private void showLives(Fighter fighter) {
        var maxHealth = fighter.player.getAttribute(Attribute.MAX_HEALTH);
        double full = maxHealth == null ? 20 : maxHealth.getValue();
        double health = fighter.tossedAt > 0 ? 1 : full * scoring.lives(fighter.player.getUniqueId()) / Scoring.LIVES;
        fighter.player.setHealth(Math.clamp(health, Math.min(1, full), full));
    }

    private static void resetCooldowns(Player player) {
        for (Weapon weapon : Weapon.values()) {
            player.setCooldown(weapon.material, 0);
        }
    }

    private void winterParticles() {
        for (Player player : players()) {
            player.spawnParticle(Particle.SNOWFLAKE, player.getLocation().add(0, 4, 0), 25, 8, 3, 8, 0.01);
        }
        arena.world().spawnParticle(Particle.END_ROD, arena.center().add(0, 13, 0), 8, 0.7, 0.7, 0.7, 0.03);
    }

    private List<Item> gifts() {
        props.removeIf(prop -> !prop.isValid());
        return props.stream().filter(Item.class::isInstance).map(Item.class::cast).toList();
    }

    private void giftParticles() {
        for (Item item : gifts()) {
            arena.world().spawnParticle(Particle.FIREWORK, item.getLocation().add(0, 0.5, 0), 4, 0.2, 0.4, 0.2, 0.02);
        }
    }

    private void refillSnowballs() {
        for (Fighter fighter : fighters.values()) {
            if (!isOut(fighter) && !fighter.player.getInventory().contains(Material.SNOWBALL, MAX_SNOWBALLS)) {
                fighter.player.getInventory().addItem(new ItemStack(Material.SNOWBALL));
            }
        }
    }

    private void firework(Location location) {
        arena.world().spawn(location, Firework.class, firework -> {
            FireworkMeta meta = firework.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.STAR)
                .withColor(Color.RED, Color.GREEN, Color.WHITE).withFade(Color.AQUA).withTrail().build());
            meta.setPower(1);
            firework.setFireworkMeta(meta);
            firework.setPersistent(false);
        });
    }

    // --------------------------------------------------------------- Abfragen

    boolean isActive() {
        return phase != Phase.IDLE;
    }

    boolean isFighting(Player player) {
        return fighters.containsKey(player.getUniqueId());
    }

    boolean isPlaying(Player player) {
        return isFighting(player) || invited.contains(player.getUniqueId());
    }

    boolean isInFlight(Player player) {
        Fighter fighter = fighters.get(player.getUniqueId());
        return fighter != null && phase == Phase.FLIGHT && fighter.dropStart == 0;
    }

    /** Eingefroren oder noch im Countdown: umsehen ja, laufen nein. */
    boolean isHeld(Player player) {
        Fighter fighter = fighters.get(player.getUniqueId());
        return fighter != null && (phase == Phase.COUNTDOWN || isFrozen(fighter));
    }

    private boolean isFrozen(Fighter fighter) {
        return tick < fighter.frozenUntil;
    }

    /** Raus, bis er wieder aufgetaut ist: fliegt gerade hoch oder ist eingefroren. */
    private boolean isOut(Fighter fighter) {
        return fighter.tossedAt > 0 || isFrozen(fighter);
    }

    private boolean isFinale() {
        return phase == Phase.RUNNING && phaseEnd - tick <= FINALE_TICKS;
    }

    private Collection<Player> players() {
        return new ArrayList<>(fighters.values().stream().map(fighter -> fighter.player).toList());
    }

    private void tell(String text) {
        players().forEach(player -> player.sendMessage(info(text)));
    }

    private void title(Component title, Component subtitle) {
        players().forEach(player -> player.showTitle(Title.title(title, subtitle,
            Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(1500), Duration.ofMillis(400)))));
    }

    /** Kurze Einblendung ohne langsames Einblenden, damit sie sofort zum Treffer passt. */
    private static void flash(Player player, Component title, Component subtitle, int ticks) {
        player.showTitle(Title.title(title, subtitle,
            Title.Times.times(Duration.ZERO, Duration.ofMillis(ticks * 50L), Duration.ofMillis(200))));
    }

    private void sound(Sound sound, float volume, float pitch) {
        players().forEach(player -> player.playSound(player, sound, volume, pitch));
    }

    static Component info(String text) {
        return Component.text("❄ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE));
    }
}
