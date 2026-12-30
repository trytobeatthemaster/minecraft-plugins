package io.github.trytobeatthemaster.serverplugin.schneeball;

import io.github.trytobeatthemaster.serverplugin.musik.MusicPlayer;
import io.github.trytobeatthemaster.serverplugin.musik.Songs;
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
    private final NamespacedKey giftKey;
    private final NamespacedKey avalancheKey;

    private final Set<UUID> invited = new LinkedHashSet<>();
    private final Map<UUID, Fighter> fighters = new LinkedHashMap<>();
    /** Alles, was das Spiel selbst in die Welt setzt, damit es am Ende wieder verschwindet. */
    private final Set<Entity> props = new HashSet<>();
    private Phase phase = Phase.IDLE;
    private int tick;
    private int phaseEnd;
    private BukkitTask task;
    private Scoring scoring = new Scoring();
    private BossBar bossBar;
    private Objective sidebar;
    private Snowman target;
    private UUID shownKing;
    private Vector wind = new Vector();
    private boolean spawningExtraBalls;

    SnowballGame(Plugin plugin, Arena arena, SnapshotStore snapshots, MusicPlayer music) {
        this.plugin = plugin;
        this.arena = arena;
        this.snapshots = snapshots;
        this.music = music;
        this.giftKey = new NamespacedKey(plugin, "geschenk");
        this.avalancheKey = new NamespacedKey(plugin, "lawine");
    }

    // ------------------------------------------------------------ Einladung

    /** Startet eine Einladung oder tritt der laufenden bei. */
    void join(Player player) {
        if (fighters.containsKey(player.getUniqueId())) {
            player.sendMessage(info("Du spielst schon mit!"));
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

    void leave(Player player) {
        if (invited.remove(player.getUniqueId())) {
            player.sendMessage(info("Du bist nicht mehr dabei."));
        } else if (fighters.containsKey(player.getUniqueId())) {
            release(player);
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
        player.getInventory().addItem(new ItemStack(Material.SNOWBALL, MAX_SNOWBALLS));
        player.setScoreboard(sidebar.getScoreboard());
        player.showBossBar(bossBar);
    }

    private void tickCountdown(int remaining) {
        if (remaining > 0) {
            if (remaining % SECOND == 0) {
                title(Component.text(remaining / SECOND, NamedTextColor.AQUA),
                    Component.text("3 Treffer frieren ein. Der Führende trägt die Krone!", NamedTextColor.WHITE));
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
        if (isFrozen(fighter)) {
            player.setFreezeTicks(player.getMaxFreezeTicks());
        } else if (fighter.ice != null) {
            thaw(fighter);
        }
    }

    private void tickBlizzard() {
        if (tick % 2 != 0) {
            return;
        }
        for (Fighter fighter : fighters.values()) {
            if (isFrozen(fighter)) {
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
                .append(Component.text("  " + scoring.points(id) + " Punkte", NamedTextColor.GOLD));
        }
        for (Player player : players()) {
            player.sendMessage(result);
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
            release(player);
        }
        clearProps();
        arena.remove();
    }

    private void clearProps() {
        props.forEach(Entity::remove);
        props.clear();
        target = null;
    }

    /** Nimmt einen Spieler aus der Runde und gibt ihm alles zurück. */
    void release(Player player) {
        Fighter fighter = forget(player);
        if (fighter == null) {
            return;
        }
        player.hideBossBar(bossBar);
        player.setScoreboard(fighter.previousBoard);
        player.resetPlayerTime();
        music.setFast(player, false);
        if (!snapshots.restore(player)) {
            player.sendMessage(info("Rückkehr hat nicht geklappt. Verbinde dich neu, dein Inventar ist gesichert."));
        }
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
        if (fighter == null || phase != Phase.RUNNING || isFrozen(fighter)) {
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

    void onImpact(Player shooter, Snowball ball, Entity hitEntity) {
        Fighter attacker = fighters.get(shooter.getUniqueId());
        if (attacker == null || phase != Phase.RUNNING) {
            return;
        }
        Location impact = ball.getLocation();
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
                    hit(attacker, victim, false);
                }
            }
        } else if (hitEntity instanceof Player player) {
            Fighter victim = fighters.get(player.getUniqueId());
            if (victim != null && victim != attacker) {
                hit(attacker, victim, false);
            }
        }
    }

    private void hit(Fighter attacker, Fighter victim, boolean reflected) {
        if (isFrozen(victim) || tick < victim.protectedUntil || tick - victim.lastHitAt < HIT_COOLDOWN) {
            attacker.player.playSound(attacker.player, Sound.ITEM_SHIELD_BLOCK, 0.4f, 1.8f);
            return;
        }
        if (victim.mirror && !reflected) {
            victim.mirror = false;
            arena.world().playSound(victim.player.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 1.6f);
            attacker.player.sendMessage(info("Eisspiegel! Dein Ball kam zurück."));
            hit(victim, attacker, true);
            return;
        }
        victim.lastHitAt = tick;
        victim.lastAttacker = attacker.player.getUniqueId();

        Scoring.Hit result = scoring.hit(attacker.player.getUniqueId(), victim.player.getUniqueId(), isFinale());
        knockBack(attacker.player, victim.player);
        victim.player.playSound(victim.player, Sound.ENTITY_PLAYER_HURT_FREEZE, 0.8f, 1.2f);
        attacker.player.playSound(attacker.player, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.4f);
        attacker.player.sendActionBar(Component.text(
            "+" + result.points() + (result.kingHit() ? "  Königstreffer!" : ""), NamedTextColor.GOLD));
        if (result.frozen()) {
            freeze(victim);
            tell(attacker.player.getName() + " hat " + victim.player.getName() + " eingefroren!");
        }
        updateCrown();
        updateSidebar();
    }

    private void knockBack(Player from, Player to) {
        Vector push = to.getLocation().toVector().subtract(from.getLocation().toVector()).setY(0);
        if (push.lengthSquared() > 0.01) {
            to.setVelocity(push.normalize().multiply(0.55).setY(0.3));
        }
    }

    private void freeze(Fighter fighter) {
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
        player.showTitle(Title.title(Component.text("Eingefroren!", NamedTextColor.AQUA), Component.empty(),
            Title.Times.times(Duration.ZERO, Duration.ofSeconds(2), Duration.ofMillis(500))));
        arena.world().playSound(corner, Sound.BLOCK_GLASS_BREAK, 1f, 0.6f);
    }

    private void thaw(Fighter fighter) {
        fighter.frozenUntil = 0;
        fighter.player.setFreezeTicks(0);
        if (fighter.ice != null) {
            fighter.ice.getWorld().spawnParticle(Particle.SNOWFLAKE, fighter.player.getLocation().add(0, 1, 0), 30, 0.4, 0.8, 0.4, 0.05);
            fighter.ice.remove();
            fighter.ice = null;
        }
    }

    private void fell(Fighter fighter) {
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
        if (fighter == null || phase != Phase.RUNNING || isFrozen(fighter)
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
            var score = sidebar.getScore(id.toString());
            score.setScore(scoring.points(id));
            score.customName(Component.text((king ? "♛ " : "") + fighter.player.getName(),
                king ? NamedTextColor.GOLD : NamedTextColor.WHITE));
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
            if (tick - fighter.lastHitAt < SECOND) {
                continue;
            }
            int hits = scoring.hitsTaken(fighter.player.getUniqueId());
            Component status = Component.text("❄".repeat(hits), NamedTextColor.AQUA)
                .append(Component.text("❄".repeat(Scoring.HITS_TO_FREEZE - hits), NamedTextColor.DARK_GRAY));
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
            if (!isFrozen(fighter) && !fighter.player.getInventory().contains(Material.SNOWBALL, MAX_SNOWBALLS)) {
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

    private void sound(Sound sound, float volume, float pitch) {
        players().forEach(player -> player.playSound(player, sound, volume, pitch));
    }

    static Component info(String text) {
        return Component.text("❄ ", NamedTextColor.AQUA).append(Component.text(text, NamedTextColor.WHITE));
    }
}
