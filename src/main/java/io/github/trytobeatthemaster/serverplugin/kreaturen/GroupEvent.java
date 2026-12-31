package io.github.trytobeatthemaster.serverplugin.kreaturen;

import com.destroystokyo.paper.entity.villager.ReputationType;
import io.github.trytobeatthemaster.serverplugin.AbortCommand;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Feature;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Formation;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.GroupPlan;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.GroupRun;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.GroupRun.Result;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.GroupRun.Situation;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Order;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Phase;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Plans;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Role;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Spawn;
import io.github.trytobeatthemaster.serverplugin.kreaturen.gruppe.Tactics;
import io.github.trytobeatthemaster.serverplugin.musik.MusicPlayer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Raider;
import org.bukkit.entity.Villager;
import org.bukkit.entity.memory.MemoryKey;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Ein laufendes Gruppenereignis: setzt den Plan mit echten Figuren in der Welt um. */
final class GroupEvent {

    private static final int GUESTS = 10;
    private static final double CIRCLE = 5;
    /** 8 Takte des Liedes, danach dreht der Reigen um. */
    private static final int DANCE_PERIOD = 256;
    private static final double SPAWN_DISTANCE = 30;
    private static final double LEASH = 20;
    /** So weit muss ein Träger kommen, damit seine Beute weg ist. */
    private static final double ESCAPE_DISTANCE = 34;
    private static final int LEAVE_TICKS = 20 * 20;
    private static final int HESITATE_TICKS = 3 * 20;
    private static final int SHUN_TICKS = 30 * 20;
    private static final int MAX_ATTACKERS = 3;
    private static final double SIGHT = 26;
    private static final double BONUS = 70;
    private static final int PARTICIPATION_SECONDS = 30;
    /** Wer weiter weg ist, hat das Ereignis verlassen, etwas mehr als der Umkreis eines Raubs */
    private static final double GONE_DISTANCE = 100;

    private static final class Member {
        final Mob mob;
        /** Gehört dem Dorf und wird am Ende nur entlassen. */
        final boolean borrowed;
        Role role;
        int index;
        /** Für Befehle, die etwas nur ab und zu tun */
        int nextAct;
        /** Ist auf dem Heimweg und zählt nicht mehr als Gegner. */
        int leavingSince;
        int hesitatesUntil;
        Order applied;
        Location spot;

        Member(Mob mob, Role role, boolean borrowed) {
            this.mob = mob;
            this.role = role;
            this.borrowed = borrowed;
        }
    }

    private final Stage stage;
    private final Bubbles bubbles;
    private final Director director;
    private final Creatures creatures;
    private final SnowedIn snowedIn;
    private final MusicPlayer music;
    private final GroupPlan plan;
    private final GroupRun run;
    /** Wer es gestartet hat und das Ergebnis samt Belohnung übernimmt, null bei Ereignissen im Dorf */
    private final Consumer<RaidReport> listener;
    private final Layer layer;
    /** Per Befehl gestartet: Auch wer im Kreativmodus ist, macht mit, dafür gibt es keine Belohnung */
    private final boolean probe;
    /** Sekunden, die jeder Spieler schon dabei ist */
    private final Map<UUID, Integer> attendance = new HashMap<>();
    private final Location center;
    private final Location bell;
    private final double heading = Creatures.random(360);
    private final Map<UUID, Member> members = new LinkedHashMap<>();
    private final Map<Feature, EventPart> parts = new EnumMap<>(Feature.class);
    private final Map<Feature, Integer> started = new EnumMap<>(Feature.class);
    private final Map<UUID, Integer> shunned = new HashMap<>();
    private final Set<Player> watchers = new HashSet<>();
    private final BossBar bar;
    private String hint = "";
    private int hintUntil;
    private Player priority;
    private boolean answered;
    private boolean blocked;
    private int giftsAtStart;
    private int reinforceAt;
    /** Stimmung beim Fest zwischen 0 und 100 */
    private double cheer;
    /** Figuren fehlen, ohne dass jemand sie besiegt hat, ein Ergebnis wäre nichts wert */
    private boolean spoiled;
    private boolean closed;
    /** Ergebnis für listener, bis es abgeholt ist */
    private RaidReport report;

    GroupEvent(Stage stage, Bubbles bubbles, Director director, Creatures creatures, SnowedIn snowedIn,
               MusicPlayer music, GroupPlan plan, Location bell, boolean probe,
               Consumer<RaidReport> listener) {
        this.stage = stage;
        this.bubbles = bubbles;
        this.director = director;
        this.creatures = creatures;
        this.snowedIn = snowedIn;
        this.music = music;
        this.plan = plan;
        this.probe = probe;
        this.listener = listener;
        this.layer = listener == null ? Layer.EVENT : Layer.STORY;
        this.run = listener == null ? new GroupRun(plan) : new GroupRun(plan, Plans.RAID_ANNOUNCED);
        this.bell = bell;
        Location middle = bell.toCenterLocation();
        Location ground = Stage.ground(middle, middle.getX() + 1, middle.getZ(), 6);
        // Glocken hängen oft, das Fest findet darunter statt
        middle.setY(ground != null ? ground.getY() : bell.getBlockY());
        this.center = middle;
        this.bar = BossBar.bossBar(Component.empty(), 1,
            layer == Layer.STORY ? BossBar.Color.YELLOW : BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
        enlistVillage();
        chat(listener == null ? plan.title() + " beginnt! " + run.phase().hint()
            : "Gleich geht es los. Stellt euch um den Tisch!");
        if (probe) {
            chat("Das ist nur eine Probe, ohne Belohnung.");
        }
        if (!plan.peaceful()) {
            present().forEach(player -> player.sendMessage(AbortCommand.hint()));
        }
        enter();
    }

    GroupPlan plan() {
        return plan;
    }

    Location center() {
        return center;
    }

    Location bell() {
        return bell;
    }

    /** Richtung in Grad, aus der die Bande kommt. */
    double heading() {
        return heading;
    }

    boolean over() {
        return closed;
    }

    boolean isBell(Location block) {
        return block.getBlock().equals(bell.getBlock());
    }

    boolean covers(Location spot) {
        return spot.getWorld() == center.getWorld() && spot.distanceSquared(center) <= plan.radius() * plan.radius();
    }

    boolean includes(Entity entity) {
        return members.containsKey(entity.getUniqueId());
    }

    boolean isFoe(Entity entity) {
        Member member = members.get(entity.getUniqueId());
        return member != null && member.role.foe();
    }

    String status() {
        return plan.title() + ", Phase " + run.phase().id() + ", noch " + run.secondsLeft() + " s, Gegner: " + foes()
            + ", Mitglieder: " + members.size() + ", Spieler: " + present().size()
            + (loot() != null ? ", Päckchen: " + loot().remaining() : "") + (plan.peaceful() ? ", Stimmung: " + (int) cheer : "");
    }

    void later(int ticks, Runnable action) {
        Bukkit.getScheduler().runTaskLater(stage.plugin, () -> {
            if (!closed) {
                action.run();
            }
        }, ticks);
    }

    // -------------------------------------------------------------- Mitglieder

    private void enlistVillage() {
        List<Villager> villagers = Stage.villagers(center, 48).stream()
            .filter(villager -> !villager.isTrading() && !stage.dwellers.untouched(villager))
            .sorted(Comparator.comparingDouble(villager -> villager.getLocation().distanceSquared(center)))
            .toList();
        boolean host = false;
        int guests = 0;
        for (Villager villager : villagers) {
            if (guests == GUESTS) {
                break;
            }
            Role role = !villager.isAdult() ? Role.CHILD : host ? Role.GUEST : Role.HOST;
            host |= role == Role.HOST;
            guests++;
            add(new Member(villager, role, true));
        }
        if (stage.settings.golems()) {
            Stage.golems(center, 48).stream().limit(2)
                .forEach(golem -> add(new Member(golem, Role.GUARD, true)));
        }
    }

    private void add(Member member) {
        member.index = (int) members.values().stream().filter(other -> ring(other.role) == ring(member.role)).count();
        members.put(member.mob.getUniqueId(), member);
    }

    /** Gastgeber und Gäste stehen gemeinsam im Kreis. */
    private static boolean ring(Role role) {
        return role == Role.HOST || role == Role.GUEST;
    }

    private int ringSize(Role role, boolean withChildren) {
        return (int) members.values().stream()
            .filter(other -> withChildren ? !other.role.foe() && other.role != Role.GUARD : ring(other.role) == ring(role))
            .count();
    }

    private void muster(Spawn spawn) {
        int count = spawn.count(present().size(), plan.memberLimit() - (int) members.values().stream()
            .filter(member -> member.role.foe()).count());
        for (int i = 0; i < count; i++) {
            Location spot = spawnSpot(side(i));
            Mob mob = spot == null ? null : creatures.spawn(Kind.of(spawn.kind()), spot, true);
            if (mob != null) {
                if (spawn.role() == Role.CAPTAIN) {
                    Creatures.health(mob, Plans.captainHealth(present().size()));
                }
                if (creatures.get(mob).spacing != null) {
                    creatures.get(mob).spacing.stayNear(center);
                }
                add(new Member(mob, spawn.role(), false));
            }
        }
    }

    /** Angriffsrichtung in Grad, bei vielen Spielern abwechselnd von zwei Seiten. */
    private double side(int index) {
        return heading + index % Plans.directions(present().size()) * 130;
    }

    /** "Norden" oder "Norden und Südosten" */
    private String directions() {
        return IntStream.range(0, Plans.directions(present().size())).mapToObj(this::side)
            .map(side -> Formation.circle(0, 1, 1, side)).map(offset -> Rumors.direction(offset.x(), offset.z()))
            .distinct().collect(Collectors.joining(" und "));
    }

    /** Aus der Angriffsrichtung, weit genug weg und auf festem Boden. */
    private Location spawnSpot(double side) {
        for (int attempt = 0; attempt < 90; attempt++) {
            double distance = attempt < 30 ? SPAWN_DISTANCE - attempt * 0.6 : 8 + Creatures.random(20);
            Formation.Offset offset = Formation.circle(0, 1, distance, side + Creatures.random(50 + attempt * 4) - 25 - attempt * 2);
            Location spot = Stage.ground(center, center.getX() + offset.x(), center.getZ() + offset.z(), 10);
            // Nicht in Häusern oder Höhlen, außer es geht gar nicht anders: Eine leere Welle wäre sofort gewonnen
            if (spot != null && (attempt >= 60 || spot.getBlock().getLightFromSky() > 7)) {
                spot.setYaw((float) side + 90);
                return spot;
            }
        }
        return null;
    }

    private Stream<Member> living(Role role) {
        return members.values().stream().filter(member -> member.role == role && member.mob.isValid());
    }

    private int foes() {
        return (int) members.values().stream()
            .filter(member -> member.role.foe() && member.mob.isValid() && member.leavingSince == 0).count();
    }

    private Member captain() {
        return living(Role.CAPTAIN).findFirst().orElse(null);
    }

    private Collection<Player> present() {
        Collection<Player> near = stage.playersNear(center, plan.radius());
        return probe ? near : near.stream().filter(stage::plays).toList();
    }

    /** Im echten Ereignis darf nur mitmachen, wer wirklich spielt. */
    boolean admits(Player player) {
        return player.getWorld() == center.getWorld() && (probe ? stage.present(player) : stage.plays(player));
    }

    boolean probe() {
        return probe;
    }

    // ------------------------------------------------------------------ Ablauf

    /** Jede Sekunde. */
    void second() {
        // Wer stirbt oder geht, wird sofort ausgetragen. Fehlt ein Gegner einfach so, hat ihn ein Befehl entfernt
        spoiled |= members.values().stream().anyMatch(member -> member.role.foe() && !member.mob.isValid())
            || parts.values().stream().anyMatch(EventPart::broken);
        boolean calm = !plan.peaceful() && center.getWorld().getDifficulty() == Difficulty.PEACEFUL;
        if (spoiled && present().isEmpty()) {
            // Sind alle weit weg, verschwinden die Figuren schon vor Ablauf der Frist mit ihren Chunks
            farewell();
            abandon();
            return;
        }
        if (spoiled || calm) {
            chat(calm ? "Auf Friedlich traut sich die Bande nicht. Schluss, das zählt nicht."
                : "Hier fehlen auf einmal Figuren. Schluss, das zählt nicht.");
            abandon();
            return;
        }
        members.values().removeIf(member -> !member.mob.isValid());
        Collection<Player> players = present();
        players.forEach(player -> attendance.merge(player.getUniqueId(), 1, Integer::sum));
        updateBlocked();
        Situation now = new Situation(players.size(), foes(), loot() != null && loot().remaining() == 0, answered, blocked);
        if (run.tick(now)) {
            if (run.result() != null) {
                if (run.result() == Result.ABANDONED) {
                    farewell();
                }
                finish();
                return;
            }
            enter();
        }
        for (Map.Entry<Feature, EventPart> part : List.copyOf(parts.entrySet())) {
            part.getValue().second(started.merge(part.getKey(), 1, Integer::sum));
        }
        if (run.phase().orders().containsValue(Order.FIGHT)) {
            aim(players);
            reinforceCarriers();
        }
        showBar();
        shunned.values().removeIf(until -> until <= Stage.now());
    }

    /** Alle paar Ticks. */
    void step() {
        for (Member member : List.copyOf(members.values())) {
            if (member.mob.isValid()) {
                follow(member);
            }
        }
        List.copyOf(parts.values()).forEach(EventPart::step);
    }

    void skip() {
        run.skip();
        if (run.result() != null) {
            finish();
        } else {
            enter();
        }
    }

    private void enter() {
        Phase phase = run.phase();
        for (Feature feature : List.copyOf(parts.keySet())) {
            if (!phase.features().contains(feature)) {
                parts.remove(feature).stop(true);
                started.remove(feature);
            }
        }
        for (Feature feature : phase.features()) {
            parts.computeIfAbsent(feature, this::build);
        }
        phase.spawns().forEach(this::muster);
        // Eine leere Welle wäre sofort besiegt
        spoiled |= phase.goal() == Phase.Goal.DEFEAT && foes() == 0;
        members.values().forEach(member -> member.applied = null);
        reinforceAt = Stage.now() + 15 * 20;
        String text = phase.hint().replace("%richtung%", directions());
        hint(text, 8);
        Member speaker = Stream.of(Role.CAPTAIN, Role.HOST).flatMap(this::living).findFirst().orElse(null);
        if (speaker != null) {
            bubbles.announce(speaker.mob, layer,
                speaker.role == Role.CAPTAIN ? Kind.CAPTAIN.title() : "Gastgeber", text);
        }
    }

    private EventPart build(Feature feature) {
        return switch (feature) {
            case CHIMES -> new Moments.Chimes(stage, this);
            case LANTERNS -> new Lanterns(stage, this);
            case MUSIC -> new Moments.Music(stage, this, music);
            case SWAP -> new SwapCircle(stage, this);
            case FIREWORKS -> new Moments.Fireworks(stage, this);
            case LETTER -> new Letter(stage, this);
            case DECORATION -> new Loot(stage, this, 3, 0.45f);
            case TREASURE -> {
                giftsAtStart = Plans.gifts(present().size());
                yield new Loot(stage, this, giftsAtStart, 0.85f);
            }
            case HORN -> new Moments.Horn(stage, this);
            case BREAD -> new Moments.Bread(stage, this);
        };
    }

    private Loot loot() {
        return parts.get(Feature.TREASURE) instanceof Loot gifts ? gifts
            : parts.get(Feature.DECORATION) instanceof Loot decoration ? decoration : null;
    }

    /** Beim Fest wartet die Uhr, solange ein Monster in der Nähe ist. */
    private void updateBlocked() {
        boolean before = blocked;
        // Monster in Höhlen unter dem Dorf stören niemanden
        blocked = plan.peaceful() && !center.getWorld().getNearbyEntitiesByType(Monster.class, center, 24, 8,
            monster -> !monster.isDead() && monster.getLocation().getBlock().getLightFromSky() > 0).isEmpty();
        if (blocked && !before) {
            hint("Ein Monster stört! Das Fest macht Pause.", 5);
        }
    }

    private void hint(String text, int seconds) {
        hint = text;
        hintUntil = run.seconds() + seconds;
    }

    private void showBar() {
        Set<Player> near = new HashSet<>(present());
        for (Player player : List.copyOf(watchers)) {
            if (!near.contains(player)) {
                player.hideBossBar(bar);
                watchers.remove(player);
            }
        }
        for (Player player : near) {
            if (watchers.add(player)) {
                player.showBossBar(bar);
            }
            if (!hint.isEmpty() && run.seconds() < hintUntil) {
                player.sendActionBar(layer.text(hint));
            }
        }
        String extra = blocked ? "Pause" : loot() != null && !plan.peaceful()
            ? parts.containsKey(Feature.TREASURE) ? "Geschenke: " + loot().remaining() : "" : "";
        bar.name(layer.title((probe ? "Probe: " : "") + plan.title() + " · " + run.phase().title() + (extra.isEmpty() ? "" : " · " + extra)));
        // Beim Fest zeigt die Leiste, wie gut die Stimmung ist, sonst was noch zu tun bleibt
        bar.progress(plan.peaceful() ? (float) Math.clamp(cheer / 100, 0, 1) : run.fill(foes()));
    }

    // ----------------------------------------------------------------- Befehle

    private void follow(Member member) {
        if (member.hesitatesUntil > Stage.now() || snowedIn.covered(member.mob)) {
            return;
        }
        Order order = member.leavingSince > 0 ? Order.LEAVE : run.phase().order(member.role);
        if (order != member.applied) {
            member.applied = order;
            member.spot = null;
            apply(member, order);
        }
        keepGoing(member, order);
    }

    /** Einmal beim Wechsel des Befehls. Die Regie erneuert Wege danach selbst. */
    private void apply(Member member, Order order) {
        Mob mob = member.mob;
        switch (order) {
            case GATHER -> director.assign(mob, new Director.Duty(() -> place(member, CIRCLE, 0), 1.2, 0.7,
                () -> face(member)));
            case DANCE -> director.assign(mob, new Director.Duty(() -> place(member, CIRCLE,
                Formation.danceTurn(Stage.now(), DANCE_PERIOD, 0.45)), 0.7, 0.75, () -> face(member)));
            case WATCH -> director.assign(mob, new Director.Duty(() -> place(member, 9.5, 45), 2, 0.7,
                () -> face(member)));
            case PLAY -> director.assign(mob, new Director.Duty(() -> member.spot, 1.5, 0.8, this::centerEye));
            case HIDE -> {
                Location home = ((Villager) mob).getMemory(MemoryKey.HOME);
                boolean near = home != null && home.getWorld() == mob.getWorld() && home.distance(center) < 80;
                if (near) {
                    director.assign(mob, new Director.Duty(() -> home, 1.8, 0.9, this::centerEye));
                } else {
                    director.release(mob);
                }
            }
            case DELIVER -> director.assign(mob, new Director.Duty(this::center, 2.5, 1.1, this::centerEye),
                90 * 20, () -> later(20, () -> {
                    if (parts.get(Feature.LETTER) instanceof Letter letter) {
                        letter.deliver();
                    }
                    leave(member);
                }));
            case LEAVE -> leave(member);
            case CHEER -> {
                mob.setTarget(null);
                director.assign(mob, new Director.Duty(() -> null, 0, 1, this::centerEye));
                if (mob instanceof Raider raider) {
                    raider.setCelebrating(true);
                }
            }
            case STEAL, FREE, FIGHT, DEFEND -> director.release(mob);
        }
    }

    /** Alle paar Ticks, für alles, was nicht nur ein Weg ist. */
    private void keepGoing(Member member, Order order) {
        Mob mob = member.mob;
        int now = Stage.now();
        switch (order) {
            case DANCE, CHEER -> {
                if (now >= member.nextAct && mob.isOnGround()) {
                    member.nextAct = now + 20 + Creatures.random(20);
                    mob.setVelocity(mob.getVelocity().setY(0.32));
                }
            }
            case PLAY -> {
                if (now < member.nextAct) {
                    return;
                }
                member.nextAct = now + 80 + Creatures.random(60);
                Formation.Offset offset = Formation.circle(Creatures.random(12), 12, 8, 0);
                member.spot = Stage.ground(center, center.getX() + offset.x(), center.getZ() + offset.z(), 4);
                playmate(mob).ifPresent(friend -> {
                    mob.lookAt(friend);
                    VillageLife.lob(stage, mob, friend.getEyeLocation(), false);
                });
            }
            case STEAL -> steal(member);
            case DEFEND -> defend(member);
            case LEAVE -> {
                if (Director.flatDistance(mob.getLocation(), center) > SPAWN_DISTANCE
                    || member.leavingSince > 0 && now - member.leavingSince > LEAVE_TICKS) {
                    dismiss(member);
                }
            }
            case FIGHT -> {
                // Der Hauptmann macht seiner Bande Mut
                Member captain = captain();
                if (captain != null && now % 40 < Director.INTERVAL
                    && captain.mob.getLocation().distance(mob.getLocation()) < 12) {
                    mob.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, 0, true, false));
                }
            }
            default -> { }
        }
    }

    private Optional<LivingEntity> playmate(Mob child) {
        List<LivingEntity> friends = new ArrayList<>(stage.playersNear(center, 14));
        living(Role.CHILD).map(member -> member.mob).filter(other -> other != child).forEach(friends::add);
        return friends.isEmpty() ? Optional.empty()
            : Optional.of(friends.get(Creatures.random(friends.size())));
    }

    /** Fester Platz im Kreis. Ist dort kein Boden, ein Stück weiter innen. */
    private Location place(Member member, double radius, double turn) {
        boolean dance = run.phase().order(member.role) == Order.DANCE;
        int count = ringSize(member.role, dance);
        int index = dance ? new ArrayList<>(members.values()).indexOf(member) : member.index;
        for (double distance = radius; distance > 1.5; distance -= 1) {
            Formation.Offset offset = Formation.circle(index, count, distance, turn);
            Location spot = Stage.ground(center, center.getX() + offset.x(), center.getZ() + offset.z(), 2);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    private Location centerEye() {
        return center.clone().add(0, 1.5, 0);
    }

    /** Zur Mitte, es sei denn, jemand hat sich danebenbenommen: Dem kehren alle den Rücken zu. */
    private Location face(Member member) {
        for (UUID id : shunned.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && stage.present(player) && player.getWorld() == center.getWorld()
                && player.getLocation().distance(center) < 32) {
                Location eye = member.mob.getEyeLocation();
                return eye.clone().add(eye.toVector().subtract(player.getEyeLocation().toVector()).setY(0));
            }
        }
        return centerEye();
    }

    private void leave(Member member) {
        if (member.leavingSince > 0 && director.busy(member.mob)) {
            return;
        }
        if (member.leavingSince == 0) {
            member.leavingSince = Stage.now();
        }
        member.applied = Order.LEAVE;
        member.mob.setTarget(null);
        if (loot() != null) {
            loot().drop(member.mob);
        }
        director.assign(member.mob, new Director.Duty(() -> exit(member), 2, 1.25, null));
    }

    /** Punkt hinter dem Rand, von der Mitte aus gesehen in der Richtung, in der die Figur schon steht. */
    private Location exit(Member member) {
        return CookieThiefGoal.away(member.mob.getLocation(), center, 10);
    }

    private void dismiss(Member member) {
        members.remove(member.mob.getUniqueId());
        director.release(member.mob);
        creatures.vanish(member.mob);
    }

    // --------------------------------------------------------------------- Raub

    private void steal(Member member) {
        Loot loot = loot();
        Mob mob = member.mob;
        if (loot == null) {
            return;
        }
        if (loot.carries(mob)) {
            if (Director.flatDistance(mob.getLocation(), center) > ESCAPE_DISTANCE) {
                loot.lose(mob);
                boolean gifts = parts.containsKey(Feature.TREASURE);
                hint(gifts ? "Noch " + (loot.remaining() == 1 ? "1 Geschenk" : loot.remaining() + " Geschenke")
                    + (listener == null ? " an der Glocke!" : " am Tisch!") : "Nicht schon wieder die Deko!", 5);
                Stage.sound(mob.getLocation(), Sound.ENTITY_PILLAGER_CELEBRATE, 0.6f, 1.2f);
                dismiss(member);
            } else if (!director.busy(mob)) {
                // Mit Päckchen im Arm deutlich langsamer, damit man sie einholt
                director.assign(mob, new Director.Duty(() -> exit(member), 1, 0.8, null));
            }
            return;
        }
        Location target = loot.nearestFree(mob.getLocation());
        if (target == null) {
            // Nichts mehr zu holen: bei der Deko gehen sie heim, sonst helfen sie beim Stören
            director.release(mob);
            if (!parts.containsKey(Feature.TREASURE)) {
                leave(member);
            } else if (loot.remaining() > 0) {
                member.role = Role.HARASSER;
            }
            return;
        }
        if (Director.flatDistance(target, mob.getLocation()) < 2) {
            if (loot.take(mob)) {
                director.release(mob);
            }
        } else if (!director.busy(mob)) {
            director.assign(mob, new Director.Duty(() -> loot.nearestFree(mob.getLocation()), 1.8, 1.15, null));
        }
    }

    /** Sind alle Träger gefallen, schickt der Hauptmann nach einer Weile einen Störer. */
    private void reinforceCarriers() {
        if (Stage.now() < reinforceAt || captain() == null || living(Role.CARRIER).findAny().isPresent()
            || loot() == null || loot().nearestFree(center) == null) {
            return;
        }
        living(Role.HARASSER).filter(member -> member.leavingSince == 0).findFirst().ifPresent(member -> {
            member.role = Role.CARRIER;
            member.applied = null;
            reinforceAt = Stage.now() + 20 * 20;
            bubbles.announce(captain().mob, layer, Kind.CAPTAIN.title(), "Links herum! Das andere Links!");
        });
    }

    /** Verteilt die Angreifer: vorrangig auf den, der zuletzt einen Träger getroffen hat, höchstens drei auf einen. */
    private void aim(Collection<Player> players) {
        List<Player> targets = players.stream().filter(stage::vulnerable).toList();
        List<Tactics.Distance<Member, Player>> distances = new ArrayList<>();
        for (Member member : members.values()) {
            if (member.mob.isValid() && member.leavingSince == 0 && run.phase().order(member.role) == Order.FIGHT
                && member.hesitatesUntil <= Stage.now()) {
                for (Player player : targets) {
                    double blocks = player.getLocation().distance(member.mob.getLocation());
                    // Weiter reicht der eigene Kampfeswille nicht, dann rücken sie erst einmal zur Glocke vor
                    if (blocks <= SIGHT) {
                        distances.add(new Tactics.Distance<>(member, player, blocks));
                    }
                }
            }
        }
        Map<Member, Player> assigned = Tactics.assign(distances, priority, MAX_ATTACKERS);
        for (Member member : members.values()) {
            if (member.leavingSince > 0 || run.phase().order(member.role) != Order.FIGHT || !member.mob.isValid()
                || member.hesitatesUntil > Stage.now()) {
                continue;
            }
            Player player = assigned.get(member);
            // Wer keinen Spieler abbekommt, ärgert das Dorf oder rückt zur Glocke vor
            LivingEntity target = player != null ? player : bystander(member);
            if (target != member.mob.getTarget()) {
                member.mob.setTarget(target);
            }
            if (target != null) {
                director.release(member.mob);
            } else if (!director.busy(member.mob)) {
                director.assign(member.mob, new Director.Duty(this::center, 6, 1, this::centerEye));
            }
        }
    }

    private Villager bystander(Member member) {
        if (member.role != Role.HARASSER) {
            return null;
        }
        return Stage.villagers(member.mob.getLocation(), 14).stream()
            .filter(villager -> !snowedIn.covered(villager) && member.mob.hasLineOfSight(villager))
            .min(Comparator.comparingDouble(
                villager -> villager.getLocation().distanceSquared(member.mob.getLocation()))).orElse(null);
    }

    /** Golems stehen zwischen Glocke und Angreifern und lassen sich nicht weglocken. */
    private void defend(Member member) {
        Mob golem = member.mob;
        Mob foe = members.values().stream().filter(other -> other.role.foe() && other.mob.isValid() && other.leavingSince == 0)
            .map(other -> other.mob).min(Comparator.comparingDouble(
                other -> other.getLocation().distanceSquared(center))).orElse(null);
        boolean far = Director.flatDistance(golem.getLocation(), center) > LEASH;
        if (foe != null && !far && Director.flatDistance(foe.getLocation(), center) < LEASH - 4) {
            if (golem.getTarget() != foe) {
                golem.setTarget(foe);
                Stage.sound(golem.getLocation(), Sound.ENTITY_IRON_GOLEM_STEP, 0.6f, 0.6f);
            }
            director.release(golem);
            return;
        }
        golem.setTarget(null);
        if (!director.busy(golem)) {
            director.assign(golem, new Director.Duty(() -> post(member), 2, 1, this::centerEye));
        }
    }

    private Location post(Member member) {
        Formation.Offset offset = Formation.circle(0, 1, 5, side(member.index));
        Location spot = Stage.ground(center, center.getX() + offset.x(), center.getZ() + offset.z(), 3);
        return spot != null ? spot : center;
    }

    // ------------------------------------------------------------- Rückmeldungen

    /** Ein Spieler läutet die Glocke. true, wenn das Ereignis darauf gewartet hat. */
    boolean ring() {
        if (run.phase().goal() != Phase.Goal.ANSWER) {
            return false;
        }
        answered = true;
        return true;
    }

    void cheerUp(double amount) {
        cheer = Math.min(100, cheer + amount);
    }

    void giftReturned(Player player) {
        hint(player.getName() + " hat ein Päckchen zurückgebracht!", 4);
    }

    boolean click(Entity entity, Player player) {
        return List.copyOf(parts.values()).stream().anyMatch(part -> part.click(entity, player));
    }

    void jump(Player player) {
        if (parts.get(Feature.MUSIC) instanceof Moments.Music dance) {
            dance.jump(player);
        }
    }

    void dropped(Player player, Item item) {
        if (parts.get(Feature.SWAP) instanceof SwapCircle swap) {
            swap.offer(player, item);
        }
    }

    boolean reserved(Item item) {
        return parts.get(Feature.SWAP) instanceof SwapCircle swap && swap.contains(item);
    }

    void hit(Entity victim, Player player) {
        Member member = members.get(victim.getUniqueId());
        if (member == null) {
            return;
        }
        if (member.role == Role.CARRIER) {
            priority = player;
        } else if (plan.peaceful() && member.mob instanceof Villager) {
            shunned.put(player.getUniqueId(), Stage.now() + SHUN_TICKS);
        }
    }

    void died(LivingEntity entity) {
        Member member = members.remove(entity.getUniqueId());
        if (member == null) {
            return;
        }
        if (entity.getLastDamageCause() != null && entity.getLastDamageCause().getCause() == DamageCause.KILL) {
            spoiled = true;
            return;
        }
        Loot loot = loot();
        if (loot != null && loot.carries(member.mob)) {
            loot.drop(member.mob);
            hint("Geschenk fallen gelassen! Rechtsklick bringt es zurück.", 5);
            Member captain = captain();
            if (captain != null) {
                bubbles.announce(captain.mob, layer, Kind.CAPTAIN.title(), Line.CAPTAIN_DROPPED);
            }
        }
        if (member.role == Role.CAPTAIN) {
            captainFell();
        }
    }

    private void captainFell() {
        hint("Griesgram ist besiegt, die Bande zögert!", 4);
        for (Member member : List.copyOf(members.values())) {
            if (!member.role.foe() || !member.mob.isValid()) {
                continue;
            }
            if (member.role == Role.CARRIER && loot() != null && !loot().carries(member.mob)) {
                bubbles.announce(member.mob, layer, null, Line.GANG_RETREAT);
                leave(member);
            } else {
                member.hesitatesUntil = Stage.now() + HESITATE_TICKS;
                member.applied = null;
                member.mob.setTarget(null);
                director.assign(member.mob, new Director.Duty(() -> null, 0, 1, null), HESITATE_TICKS, () -> { });
                Stage.particles(member.mob.getEyeLocation().add(0, 0.4, 0), Particle.SPLASH, 8, 0.2);
            }
        }
    }

    // -------------------------------------------------------------------- Ende

    void abandon() {
        if (!closed) {
            run.abandon();
            finish();
        }
    }

    private void finish() {
        Collection<Player> players = present();
        int gifts = loot() == null ? 0 : loot().remaining();
        switch (run.result()) {
            case SUCCESS -> {
                if (plan.peaceful()) {
                    rewardFestival(players);
                } else {
                    rewardDefence(players, gifts);
                }
            }
            case FAILURE -> {
                chat("Hauptmann Griesgram: Vielen Dank für Ihre Mitarbeit!");
                if (!probe) {
                    players.forEach(player -> Presents.give(player, Presents.socks()));
                }
            }
            case DECLINED -> chat((loot() != null && loot().complete() ? "Die Bande zieht ohne Deko ab."
                : "Die Bande zieht mit der Deko ab.") + " Den Geschenken geht es gut.");
            case ABANDONED -> { }
        }
        report = new RaidReport(switch (run.result()) {
            case SUCCESS -> RaidReport.Outcome.WON;
            case FAILURE -> RaidReport.Outcome.LOST;
            case DECLINED, ABANDONED -> RaidReport.Outcome.ABORTED;
        }, probe, gifts, giftsAtStart, participants());
        close(run.result() != Result.ABANDONED);
    }

    /** Ordentlich zu Ende gegangen und keine Probe: Das Dorf braucht danach eine Pause. */
    boolean counts() {
        return !probe && listener == null && run.result() != null && run.result() != Result.ABANDONED;
    }

    /** Meldet das Ergebnis einmal. Erst rufen, wenn der Platz frei ist: Der Empfänger darf gleich etwas Neues starten. */
    void deliver() {
        if (listener != null && report != null) {
            RaidReport result = report;
            report = null;
            listener.accept(result);
        }
    }

    /** Zu lange war niemand da. Das sagen wir auch denen, die gerade tot oder weit weg sind. */
    private void farewell() {
        Component message = layer.line("Zu lange war niemand mehr da. " + plan.title() + " endet ohne Wertung.");
        attendance.keySet().stream().map(Bukkit::getPlayer).filter(Objects::nonNull)
            .forEach(player -> player.sendMessage(message));
    }

    private Set<UUID> participants() {
        Set<UUID> result = new HashSet<>();
        present().forEach(player -> result.add(player.getUniqueId()));
        attendance.forEach((id, seconds) -> {
            if (seconds >= PARTICIPATION_SECONDS) {
                result.add(id);
            }
        });
        return Set.copyOf(result);
    }

    /** War schon dabei, auch wenn er gerade tot oder etwas weiter weg ist. */
    boolean takesPart(Player player) {
        return attendance.containsKey(player.getUniqueId()) && player.getWorld() == center.getWorld()
            && player.getLocation().distance(center) <= GONE_DISTANCE;
    }

    private void rewardFestival(Collection<Player> players) {
        boolean bonus = cheer >= BONUS;
        chat("Schön war's. Wer räumt auf?" + (bonus ? " Die Stimmung war großartig!" : ""));
        if (probe) {
            return;
        }
        for (Player player : players) {
            Presents.give(player, new ItemStack(Material.COOKIE, 6), Presents.gift());
            if (bonus) {
                Presents.give(player, new ItemStack(Material.EMERALD, 3));
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, 10 * 60 * 20, 0));
            }
        }
    }

    private void rewardDefence(Collection<Player> players, int gifts) {
        chat("Hauptmann Griesgram: Das kommt in den Bericht. In den kurzen.");
        chat("Geschafft! Gerettete Geschenke: " + gifts);
        living(Role.HOST).findFirst().ifPresent(host -> bubbles.announce(host.mob, layer, null, Line.THANKS));
        if (probe) {
            return;
        }
        for (Player player : players) {
            if (listener == null) {
                for (int i = 0; i < gifts; i++) {
                    Presents.give(player, Presents.gift());
                }
                Presents.give(player, new ItemStack(Material.EMERALD, 5));
            }
            improveReputation(player);
        }
    }

    private void improveReputation(Player player) {
        for (Member member : members.values()) {
            if (member.mob instanceof Villager villager) {
                var reputation = villager.getReputation(player.getUniqueId());
                // Mehr merkt sich ein Dorfbewohner auch sonst nicht, sonst würde der Handel nach jedem Raub billiger
                reputation.setReputation(ReputationType.MINOR_POSITIVE, 25);
                villager.setReputation(player.getUniqueId(), reputation);
            }
        }
    }

    private void chat(String text) {
        Component message = layer.line(text);
        present().forEach(player -> player.sendMessage(message));
    }

    /** Alles zurücknehmen. finished: ordentlich zu Ende gebracht, sonst abgebrochen. */
    private void close(boolean finished) {
        closed = true;
        parts.values().forEach(part -> part.stop(finished));
        parts.clear();
        watchers.forEach(player -> player.hideBossBar(bar));
        watchers.clear();
        for (Member member : members.values()) {
            director.release(member.mob);
            if (!member.borrowed) {
                creatures.vanish(member.mob);
            } else if (member.mob instanceof IronGolem) {
                member.mob.setTarget(null);
            }
            if (member.mob instanceof Villager) {
                snowedIn.free(member.mob);
            }
        }
        members.clear();
    }
}
